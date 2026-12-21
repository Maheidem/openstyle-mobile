package com.openstyle.mobile.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.openstyle.mobile.MainActivity
import com.openstyle.mobile.OpenstyleApp
import com.openstyle.mobile.R
import com.openstyle.mobile.asr.ChunkStatus
import com.openstyle.mobile.asr.ChunkedTranscriber
import com.openstyle.mobile.asr.SpeakerDiarizationAssigner
import com.openstyle.mobile.asr.WavReader
import com.openstyle.mobile.audio.AudioDecoder
import com.openstyle.mobile.data.db.TranscriptionStatus
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.model.ModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class TranscriptionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobQueue = Channel<FileWorkItem>(Channel.UNLIMITED)
    private val activeJobMap = ConcurrentHashMap<String, Job>()
    private val activeDownloadWatchers = ConcurrentHashMap<String, Job>()
    private var queueConsumerStarted = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeFileJobCount = 0
    private var isForegroundActive = false

    private sealed interface FileWorkItem {
        val transcriptionId: String

        data class ImportAudio(
            override val transcriptionId: String,
            val rawInputPath: String,
        ) : FileWorkItem

        data class Retranscribe(
            override val transcriptionId: String,
            val modelId: String,
            val language: String,
            val cleanStyle: Boolean,
        ) : FileWorkItem

        data class Diarize(
            override val transcriptionId: String,
        ) : FileWorkItem
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val app = application as OpenstyleApp
        val action = intent?.action

        when (action) {
            ACTION_START_LIVE -> {
                val id = intent.getStringExtra(EXTRA_TRANSCRIPTION_ID) ?: return START_NOT_STICKY
                val hasMicPerm = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMicPerm) {
                    Log.e(TAG, "RECORD_AUDIO permission missing for live recording")
                    stopSelfIfIdle()
                    return START_NOT_STICKY
                }
                startForegroundWithType(
                    notification = buildNotification(
                        title = "Gravando ao vivo",
                        text = "Preparando microfone e modelo local...",
                        transcriptionId = id,
                        isLive = true,
                    ),
                    includeMicrophone = true,
                )
                acquireWakeLock()
                launchLiveRecording(app, id)
            }

            ACTION_PAUSE_LIVE -> {
                if (app.container.liveRecorder.pause()) {
                    val liveId = app.container.liveRecorder.state.value.transcriptionId
                    updateNotification(
                        title = "Gravação pausada",
                        text = "Toque para retomar ou finalizar",
                        transcriptionId = liveId,
                        isLive = true,
                        isPaused = true,
                        isStopping = false,
                    )
                } else if (!app.container.liveRecorder.isActive()) {
                    stopSelfIfIdle()
                }
            }

            ACTION_RESUME_LIVE -> {
                if (app.container.liveRecorder.resume()) {
                    val liveId = app.container.liveRecorder.state.value.transcriptionId
                    updateNotification(
                        title = "Gravando ao vivo",
                        text = "Retomando captura...",
                        transcriptionId = liveId,
                        isLive = true,
                        isPaused = false,
                        isStopping = false,
                    )
                } else if (!app.container.liveRecorder.isActive()) {
                    stopSelfIfIdle()
                }
            }

            ACTION_STOP_LIVE -> {
                val liveId = app.container.liveRecorder.state.value.transcriptionId
                if (app.container.liveRecorder.stop()) {
                    updateNotification(
                        title = "Finalizando gravação",
                        text = "Transcrevendo último trecho...",
                        transcriptionId = liveId,
                        isLive = true,
                        isPaused = false,
                        isStopping = true,
                    )
                } else if (!app.container.liveRecorder.isActive()) {
                    stopSelfIfIdle()
                }
            }

            ACTION_CANCEL_JOB -> {
                val id = intent.getStringExtra(EXTRA_TRANSCRIPTION_ID)
                if (id != null) {
                    activeJobMap.remove(id)?.cancel()
                    serviceScope.launch(Dispatchers.IO) {
                        val cur = app.container.repository.getById(id)
                        if (cur != null && TranscriptionStatus.isInProgress(cur.status)) {
                            app.container.repository.update(
                                cur.copy(
                                    status = TranscriptionStatus.CANCELLED,
                                    errorMessage = "Cancelado pelo usuário",
                                ),
                            )
                        }
                    }
                }
                stopSelfIfIdle()
            }

            ACTION_IMPORT_AUDIO -> {
                val id = intent.getStringExtra(EXTRA_TRANSCRIPTION_ID) ?: return START_NOT_STICKY
                val rawPath = intent.getStringExtra(EXTRA_RAW_INPUT_PATH) ?: return START_NOT_STICKY
                startForegroundWithType(
                    notification = buildNotification(
                        title = "Openstyle Mobile",
                        text = "Preparando transcrição local...",
                        transcriptionId = id,
                        isLive = false,
                    ),
                    includeMicrophone = app.container.liveRecorder.isActive(),
                )
                acquireWakeLock()
                ensureQueueConsumer(app)
                activeFileJobCount++
                jobQueue.trySend(FileWorkItem.ImportAudio(id, rawPath))
            }

            ACTION_RETRANSCRIBE -> {
                val id = intent.getStringExtra(EXTRA_TRANSCRIPTION_ID) ?: return START_NOT_STICKY
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID) ?: return START_NOT_STICKY
                val language = intent.getStringExtra(EXTRA_LANGUAGE) ?: "auto"
                val cleanStyle = intent.getBooleanExtra(EXTRA_CLEAN_STYLE, true)
                startForegroundWithType(
                    notification = buildNotification(
                        title = "Openstyle Mobile",
                        text = "Preparando retranscrição...",
                        transcriptionId = id,
                        isLive = false,
                    ),
                    includeMicrophone = app.container.liveRecorder.isActive(),
                )
                acquireWakeLock()
                ensureQueueConsumer(app)
                activeFileJobCount++
                jobQueue.trySend(FileWorkItem.Retranscribe(id, modelId, language, cleanStyle))
            }

            ACTION_DIARIZE -> {
                val id = intent.getStringExtra(EXTRA_TRANSCRIPTION_ID) ?: return START_NOT_STICKY
                startForegroundWithType(
                    notification = buildNotification(
                        title = "Identificando falantes",
                        text = "Preparando Nemotron-3 Diarization...",
                        transcriptionId = id,
                        isLive = false,
                    ),
                    includeMicrophone = app.container.liveRecorder.isActive(),
                )
                acquireWakeLock()
                ensureQueueConsumer(app)
                activeFileJobCount++
                jobQueue.trySend(FileWorkItem.Diarize(id))
            }

            ACTION_DOWNLOAD_MODEL -> {
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID) ?: return START_NOT_STICKY
                val spec = ModelCatalog.findById(modelId) ?: return START_NOT_STICKY
                if (!app.container.liveRecorder.isActive() && activeFileJobCount == 0) {
                    startForegroundWithType(
                        notification = buildDownloadNotification(
                            spec = spec,
                            downloadedBytes = 0L,
                            totalBytes = spec.expectedSizeBytes,
                            verifying = false,
                        ),
                        includeMicrophone = false,
                    )
                } else if (!isForegroundActive) {
                    startForegroundWithType(
                        notification = buildDownloadNotification(
                            spec = spec,
                            downloadedBytes = 0L,
                            totalBytes = spec.expectedSizeBytes,
                            verifying = false,
                        ),
                        includeMicrophone = app.container.liveRecorder.isActive(),
                    )
                }
                acquireWakeLock()
                launchModelDownloadWatcher(app, spec)
            }

            ACTION_CANCEL_DOWNLOAD -> {
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID)
                if (modelId != null) {
                    app.container.modelDownloader.cancelDownload(modelId)
                    activeDownloadWatchers.remove(modelId)?.cancel()
                }
                stopSelfIfIdle()
            }
        }

        return START_NOT_STICKY
    }

    private fun ensureQueueConsumer(app: OpenstyleApp) {
        if (queueConsumerStarted) return
        queueConsumerStarted = true
        serviceScope.launch(Dispatchers.IO) {
            for (item in jobQueue) {
                val job = launch(Dispatchers.IO) {
                    try {
                        when (item) {
                            is FileWorkItem.ImportAudio -> processImportJob(app, item)
                            is FileWorkItem.Retranscribe -> processRetranscribeJob(app, item)
                            is FileWorkItem.Diarize -> processDiarizeJob(app, item)
                        }
                    } catch (_: CancellationException) {
                        Log.i(TAG, "Job ${item.transcriptionId} cancelled")
                        if (item is FileWorkItem.Diarize) {
                            _diarizationStatus.value = DiarizationJobStatus.Idle
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "Job ${item.transcriptionId} failed: ${t.message}", t)
                        if (item is FileWorkItem.Diarize) {
                            _diarizationStatus.value = DiarizationJobStatus.Failed(
                                transcriptionId = item.transcriptionId,
                                message = t.message ?: "Erro ao identificar falantes",
                            )
                        } else {
                            val cur = app.container.repository.getById(item.transcriptionId)
                            if (cur != null && cur.status != TranscriptionStatus.CANCELLED) {
                                app.container.repository.update(
                                    cur.copy(
                                        status = TranscriptionStatus.FAILED,
                                        errorMessage = t.message ?: "Erro ao transcrever áudio",
                                    ),
                                )
                            }
                        }
                    } finally {
                        activeJobMap.remove(item.transcriptionId)
                    }
                }
                activeJobMap[item.transcriptionId] = job
                job.join()
                activeFileJobCount = (activeFileJobCount - 1).coerceAtLeast(0)
                stopSelfIfIdle()
            }
        }
    }

    private suspend fun processImportJob(app: OpenstyleApp, item: FileWorkItem.ImportAudio) {
        val repo = app.container.repository
        val entity = repo.getById(item.transcriptionId) ?: return
        val rawFile = File(item.rawInputPath)
        val audioDir = app.container.audioDir.apply { mkdirs() }
        val destWav = File(audioDir, "${item.transcriptionId}.wav")

        val settings = app.container.preferences.settingsFlow.first()
        val modelSpec = resolveModelForJob(app, settings.activeModelId)
            ?: throw IllegalStateException("Nenhum modelo ASR instalado. Baixe o Cohere Transcribe 2.0 na aba Modelos.")
        val modelFile = app.container.modelDownloader.fileFor(modelSpec)

        repo.update(
            entity.copy(
                status = TranscriptionStatus.DECODING,
                modelId = modelSpec.id,
                modelLabel = modelSpec.shortLabel,
                language = settings.language,
                cleanStyle = settings.cleanStyle,
                errorMessage = null,
            ),
        )
        updateNotification("Decodificando áudio", entity.title, item.transcriptionId, isLive = false)

        val durationMs = AudioDecoder.decodeToWav16kMono(rawFile, destWav)
        if (rawFile.absolutePath.startsWith(cacheDir.absolutePath)) {
            runCatching { rawFile.delete() }
        }

        val afterDecode = repo.getById(item.transcriptionId) ?: return
        repo.update(
            afterDecode.copy(
                status = TranscriptionStatus.TRANSCRIBING,
                audioPath = destWav.absolutePath,
                durationMs = durationMs,
            ),
        )

        runChunkedTranscription(
            app = app,
            transcriptionId = item.transcriptionId,
            wavFile = destWav,
            modelFile = modelFile,
            language = settings.language,
            cleanStyle = settings.cleanStyle,
            threads = settings.threads,
            keepAudioFiles = settings.keepAudioFiles,
        )
    }

    private suspend fun processRetranscribeJob(app: OpenstyleApp, item: FileWorkItem.Retranscribe) {
        val repo = app.container.repository
        val entity = repo.getById(item.transcriptionId) ?: return
        val wavPath = entity.audioPath ?: throw IllegalStateException("Áudio original não está mais disponível no aparelho.")
        val wavFile = File(wavPath)
        if (!wavFile.exists()) throw IllegalStateException("Arquivo de áudio não encontrado para retranscrição.")

        val spec = ModelCatalog.findById(item.modelId)
            ?: throw IllegalStateException("Modelo desconhecido: ${item.modelId}")
        if (!app.container.modelDownloader.isInstalled(spec.id)) {
            throw IllegalStateException("Modelo ${spec.shortLabel} não está instalado.")
        }
        val modelFile = app.container.modelDownloader.fileFor(spec)
        val settings = app.container.preferences.settingsFlow.first()

        repo.clearSegmentsForRetranscribe(
            id = item.transcriptionId,
            modelId = spec.id,
            modelLabel = spec.shortLabel,
            language = item.language,
            cleanStyle = item.cleanStyle,
        )
        val fresh = repo.getById(item.transcriptionId) ?: return
        repo.update(fresh.copy(status = TranscriptionStatus.TRANSCRIBING))

        runChunkedTranscription(
            app = app,
            transcriptionId = item.transcriptionId,
            wavFile = wavFile,
            modelFile = modelFile,
            language = item.language,
            cleanStyle = item.cleanStyle,
            threads = settings.threads,
            keepAudioFiles = true,
        )
    }

    private suspend fun runChunkedTranscription(
        app: OpenstyleApp,
        transcriptionId: String,
        wavFile: File,
        modelFile: File,
        language: String,
        cleanStyle: Boolean,
        threads: Int,
        keepAudioFiles: Boolean,
    ) {
        val repo = app.container.repository
        val vadFile = app.container.modelDownloader.ensureVadInstalled()

        val summary = app.container.asrEngineManager.withActiveJob { engine ->
            ChunkedTranscriber.transcribeWav(
                engine = engine,
                modelFile = modelFile,
                vadFile = vadFile,
                audioFile = wavFile,
                language = language,
                cleanStyle = cleanStyle,
                wordTimestamps = true,
                vadGateEnabled = vadFile != null && vadFile.exists(),
                threads = threads,
                onProgress = { msg ->
                    updateNotification("Transcrevendo localmente", msg, transcriptionId, isLive = false)
                },
                onSegmentsPlanned = { totalSegments, durationMs ->
                    val cur = repo.getById(transcriptionId)
                    if (cur != null) {
                        repo.update(cur.copy(totalChunks = totalSegments, durationMs = durationMs))
                    }
                },
                onChunkCompleted = { chunk, completedCount, totalCount, _ ->
                    if (chunk.status == ChunkStatus.OK && chunk.text.isNotBlank()) {
                        repo.appendSegment(
                            transcriptionId = transcriptionId,
                            chunkIndex = chunk.index,
                            startMs = chunk.startMs,
                            endMs = chunk.endMs,
                            text = chunk.text,
                            words = chunk.words,
                            completedChunks = completedCount,
                            totalChunks = totalCount,
                        )
                    } else {
                        val cur = repo.getById(transcriptionId)
                        if (cur != null) {
                            repo.update(cur.copy(completedChunks = completedCount, totalChunks = totalCount))
                        }
                    }
                },
            ).also { res ->
                app.container.asrEngineManager.markModelLoaded(modelFile, threads, res.modelLoadWallMs)
            }
        }

        val current = repo.getById(transcriptionId) ?: return
        if (current.status == TranscriptionStatus.CANCELLED) return

        val finalAudioPath = if (keepAudioFiles) {
            wavFile.absolutePath
        } else {
            runCatching { wavFile.delete() }
            null
        }
        val finalText = current.fullText.ifBlank { summary.fullText }
        repo.update(
            current.copy(
                status = TranscriptionStatus.DONE,
                audioPath = finalAudioPath,
                durationMs = summary.audioDurationMs,
                fullText = finalText,
                completedChunks = summary.totalSegments,
                totalChunks = summary.totalSegments,
                rtf = summary.rtf,
                errorMessage = null,
            ),
        )
        Log.i(
            TAG,
            "OPENSTYLE_TX_DONE id=$transcriptionId durMs=${summary.audioDurationMs} rtf=${String.format("%.3f", summary.rtf)} words=${summary.words.size}",
        )
        notifyTranscriptionCompleted(
            transcriptionId = transcriptionId,
            title = current.title,
            durationMs = summary.audioDurationMs,
        )
    }

    private fun launchLiveRecording(app: OpenstyleApp, transcriptionId: String) {
        serviceScope.launch(Dispatchers.IO) {
            val settings = app.container.preferences.settingsFlow.first()
            val modelSpec = resolveModelForJob(app, settings.activeModelId)
            if (modelSpec == null) {
                val cur = app.container.repository.getById(transcriptionId)
                if (cur != null) {
                    app.container.repository.update(
                        cur.copy(
                            status = TranscriptionStatus.FAILED,
                            errorMessage = "Nenhum modelo ASR instalado. Baixe o Cohere Transcribe 2.0 na aba Modelos.",
                        ),
                    )
                }
                stopSelfIfIdle()
                return@launch
            }
            val modelFile = app.container.modelDownloader.fileFor(modelSpec)
            val vadFile = app.container.modelDownloader.ensureVadInstalled()
            val wavFile = File(app.container.audioDir.apply { mkdirs() }, "$transcriptionId.wav")

            val cur = app.container.repository.getById(transcriptionId)
            if (cur != null) {
                app.container.repository.update(
                    cur.copy(
                        status = TranscriptionStatus.RECORDING,
                        audioPath = wavFile.absolutePath,
                        modelId = modelSpec.id,
                        modelLabel = modelSpec.shortLabel,
                        language = settings.language,
                        cleanStyle = settings.cleanStyle,
                    ),
                )
            }

            app.container.liveRecorder.start(
                transcriptionId = transcriptionId,
                outputWavFile = wavFile,
                modelFile = modelFile,
                modelLabel = modelSpec.shortLabel,
                vadFile = vadFile,
                language = settings.language,
                cleanStyle = settings.cleanStyle,
                threads = settings.threads,
                keepAudioFiles = settings.keepAudioFiles,
                preferredAudioInput = settings.preferredAudioInput,
                onNotificationUpdate = { text ->
                    serviceScope.launch(Dispatchers.Main.immediate) {
                        if (!isForegroundActive || !app.container.liveRecorder.isActive()) return@launch
                        val st = app.container.liveRecorder.state.value
                        val title = when {
                            st.isStopping -> "Finalizando gravação"
                            st.isPaused -> "Gravação pausada"
                            else -> "Gravando ao vivo"
                        }
                        updateNotification(
                            title = title,
                            text = text,
                            transcriptionId = transcriptionId,
                            isLive = true,
                            isPaused = st.isPaused,
                            isStopping = st.isStopping,
                        )
                    }
                },
                onFinished = { result ->
                    handleLiveFinished(result)
                },
            )
        }
    }

    internal fun handleLiveFinished(result: com.openstyle.mobile.audio.LiveFinishResult) {
        val app = application as OpenstyleApp
        stopSelfIfIdle()
        if (result.completedOk && !app.container.isAppInForeground) {
            notifyTranscriptionCompleted(
                transcriptionId = result.transcriptionId,
                title = result.title.ifBlank { "Gravação ao vivo" },
                durationMs = result.durationMs,
                isLiveRecording = true,
            )
        }
    }

    private fun resolveModelForJob(app: OpenstyleApp, preferredId: String) =
        ModelCatalog.findById(preferredId)?.takeIf { !it.isHelper && app.container.modelDownloader.isInstalled(it.id) }
            ?: app.container.modelDownloader.installedAsrModels().firstOrNull()

    private fun startForegroundWithType(notification: Notification, includeMicrophone: Boolean) {
        isForegroundActive = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (includeMicrophone) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun launchModelDownloadWatcher(app: OpenstyleApp, spec: ModelSpec) {
        if (activeDownloadWatchers[spec.id]?.isActive == true) return
        val downloadJob = app.container.modelDownloader.startDownload(spec.id)
        if (downloadJob == null) {
            stopSelfIfIdle()
            return
        }
        val watcher = serviceScope.launch(Dispatchers.Main.immediate) {
            val progressJob = launch {
                var lastNotifMs = 0L
                app.container.modelDownloader.states.collect { states ->
                    val st = states[spec.id] ?: return@collect
                    if (!isForegroundActive || app.container.liveRecorder.isActive() || activeFileJobCount > 0) {
                        return@collect
                    }
                    val now = System.currentTimeMillis()
                    when (st) {
                        is ModelInstallState.Downloading -> {
                            if (now - lastNotifMs >= 750L) {
                                lastNotifMs = now
                                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                                nm.notify(
                                    NOTIFICATION_ID,
                                    buildDownloadNotification(
                                        spec = spec,
                                        downloadedBytes = st.downloadedBytes,
                                        totalBytes = st.totalBytes,
                                        verifying = false,
                                    ),
                                )
                            }
                        }
                        is ModelInstallState.Verifying -> {
                            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            nm.notify(
                                NOTIFICATION_ID,
                                buildDownloadNotification(
                                    spec = spec,
                                    downloadedBytes = spec.expectedSizeBytes,
                                    totalBytes = spec.expectedSizeBytes,
                                    verifying = true,
                                ),
                            )
                        }
                        else -> Unit
                    }
                }
            }
            try {
                downloadJob.join()
                val finalState = app.container.modelDownloader.states.value[spec.id]
                if (finalState is ModelInstallState.Installed && !spec.isHelper) {
                    notifyModelDownloadCompleted(spec)
                }
            } finally {
                progressJob.cancel()
                activeDownloadWatchers.remove(spec.id)
                stopSelfIfIdle()
            }
        }
        activeDownloadWatchers[spec.id] = watcher
    }

    private fun stopSelfIfIdle() {
        val app = application as OpenstyleApp
        val hasDownloads = activeDownloadWatchers.isNotEmpty() || app.container.modelDownloader.hasActiveDownloads()
        if (activeFileJobCount == 0 && !hasDownloads && !app.container.liveRecorder.isActive()) {
            isForegroundActive = false
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
            stopSelf()
        } else if (activeFileJobCount > 0 && !app.container.liveRecorder.isActive() && isForegroundActive) {
            startForegroundWithType(
                notification = buildNotification(
                    title = "Openstyle Mobile",
                    text = "Transcrevendo áudio em segundo plano...",
                    transcriptionId = null,
                    isLive = false,
                ),
                includeMicrophone = false,
            )
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Openstyle:TranscriptionWakeLock").apply {
            setReferenceCounted(false)
            acquire(60L * 60L * 1000L) // 1 hour safety cap
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Transcrição e Gravação Local",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    internal fun buildNotification(
        title: String,
        text: String,
        transcriptionId: String?,
        isLive: Boolean,
        isPaused: Boolean = false,
        isStopping: Boolean = false,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (transcriptionId != null) {
                putExtra(
                    MainActivity.EXTRA_ROUTE,
                    if (isLive) "record/$transcriptionId" else "detail/$transcriptionId",
                )
            }
        }
        val contentPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_openstyle)
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setSilent(true)

        if (isLive && isStopping) {
            builder.setProgress(0, 0, true)
        } else if (isLive) {
            val toggleAction = if (isPaused) ACTION_RESUME_LIVE else ACTION_PAUSE_LIVE
            val toggleLabel = if (isPaused) "Retomar" else "Pausar"
            val toggleReqCode = if (isPaused) 3 else 4
            val toggleIntent = Intent(this, TranscriptionService::class.java).apply { action = toggleAction }
            val togglePi = PendingIntent.getService(
                this,
                toggleReqCode,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, toggleLabel, togglePi)

            val stopIntent = Intent(this, TranscriptionService::class.java).apply { action = ACTION_STOP_LIVE }
            val stopPi = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Finalizar", stopPi)
        } else if (transcriptionId != null) {
            val cancelIntent = Intent(this, TranscriptionService::class.java).apply {
                action = ACTION_CANCEL_JOB
                putExtra(EXTRA_TRANSCRIPTION_ID, transcriptionId)
            }
            val cancelPi = PendingIntent.getService(
                this,
                2,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Cancelar", cancelPi)
        }
        return builder.build()
    }

    private fun updateNotification(
        title: String,
        text: String,
        transcriptionId: String?,
        isLive: Boolean,
        isPaused: Boolean = false,
        isStopping: Boolean = false,
    ) {
        serviceScope.launch(Dispatchers.Main.immediate) {
            if (!isForegroundActive) return@launch
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(
                NOTIFICATION_ID,
                buildNotification(title, text, transcriptionId, isLive, isPaused, isStopping),
            )
        }
    }

    private fun notifyTranscriptionCompleted(
        transcriptionId: String,
        title: String,
        durationMs: Long,
        isLiveRecording: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, "detail/$transcriptionId")
        }
        val contentPi = PendingIntent.getActivity(
            this,
            transcriptionId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
        val durLabel = if (totalSec >= 3600L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", totalSec / 3600L, (totalSec % 3600L) / 60L, totalSec % 60L)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
        }
        val contentTitle = if (isLiveRecording) "Gravação salva" else "Transcrição concluída"
        val contentText = if (isLiveRecording) "$title · $durLabel · Toque para abrir" else "$title · $durLabel"
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_stat_openstyle)
            .setContentIntent(contentPi)
            .setOngoing(false)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val doneId = completionNotificationId(transcriptionId)
        nm.notify(doneId, notif)
    }

    private fun buildDownloadNotification(
        spec: ModelSpec,
        downloadedBytes: Long,
        totalBytes: Long,
        verifying: Boolean,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, "models")
        }
        val contentPi = PendingIntent.getActivity(
            this,
            5,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = Intent(this, TranscriptionService::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
            putExtra(EXTRA_MODEL_ID, spec.id)
        }
        val cancelPi = PendingIntent.getService(
            this,
            6,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pct = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val title = if (verifying) {
            "Verificando ${spec.title}"
        } else {
            "Baixando ${spec.title} · $pct%"
        }
        val text = if (verifying) {
            "Validando integridade SHA-256..."
        } else if (totalBytes > 0L) {
            "${ModelCatalog.formatBytes(downloadedBytes)} / ${ModelCatalog.formatBytes(totalBytes)} · Continua com a tela desligada"
        } else {
            "Preparando download local..."
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_openstyle)
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Cancelar", cancelPi)

        if (verifying || totalBytes <= 0L) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(100, pct, false)
        }
        return builder.build()
    }

    private fun notifyModelDownloadCompleted(spec: ModelSpec) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, "models")
        }
        val contentPi = PendingIntent.getActivity(
            this,
            spec.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Modelo pronto para uso")
            .setContentText("${spec.title} instalado (100% offline)")
            .setSmallIcon(R.drawable.ic_stat_openstyle)
            .setContentIntent(contentPi)
            .setOngoing(false)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(completionNotificationId("model_${spec.id}"), notif)
    }

    private suspend fun processDiarizeJob(app: OpenstyleApp, item: FileWorkItem.Diarize) {
        val repo = app.container.repository
        val entity = repo.getById(item.transcriptionId)
            ?: throw IllegalStateException("Transcrição não encontrada.")
        val audioPath = entity.audioPath
            ?: throw IllegalStateException("O arquivo de áudio desta gravação não está mais disponível.")
        val wavFile = File(audioPath)
        if (!wavFile.exists() || wavFile.length() < 44L) {
            throw IllegalStateException("Arquivo de áudio indisponível para diarização.")
        }
        val segments = repo.getSegmentsOnce(item.transcriptionId)
        if (segments.isEmpty()) {
            throw IllegalStateException("Esta gravação não possui trechos transcritos.")
        }

        val diarSpec = ModelCatalog.nemotronDiarizer
        if (!app.container.modelDownloader.isInstalled(diarSpec.id)) {
            throw IllegalStateException("Modelo Nemotron-3 Diarization não instalado.")
        }
        val diarFile = app.container.modelDownloader.fileFor(diarSpec)
        val settings = app.container.preferences.settingsFlow.first()

        _diarizationStatus.value = DiarizationJobStatus.Running(
            transcriptionId = item.transcriptionId,
            stageText = "Lendo áudio salvo...",
        )
        updateNotification(
            title = "Identificando falantes",
            text = "Lendo áudio de ${entity.title}...",
            transcriptionId = item.transcriptionId,
            isLive = false,
        )

        val wavInfo = WavReader.parseHeader(wavFile)
        val pcm = WavReader.readSliceAsFloat(wavFile, wavInfo, 0L, wavInfo.durationMs)
        if (pcm.size <= 160) {
            throw IllegalStateException("Áudio curto demais para identificar falantes.")
        }

        _diarizationStatus.value = DiarizationJobStatus.Running(
            transcriptionId = item.transcriptionId,
            stageText = "Analisando vozes com Nemotron-3...",
        )
        updateNotification(
            title = "Identificando falantes",
            text = "Rodando Nemotron-3 Diarization localmente...",
            transcriptionId = item.transcriptionId,
            isLive = false,
        )

        val turns = app.container.asrEngineManager.withActiveJob { engine ->
            engine.ensureDiarizerLoaded(diarFile, nThreads = settings.threads)
            try {
                engine.runDiarizer(pcm)
            } finally {
                engine.unloadDiarizer()
            }
        }

        val assigned = SpeakerDiarizationAssigner.assign(segments, turns)
        repo.applyDiarization(item.transcriptionId, assigned.segments)
        _diarizationStatus.value = DiarizationJobStatus.Completed(
            transcriptionId = item.transcriptionId,
            speakerCount = assigned.speakerCount,
        )
        Log.i(
            TAG,
            "Diarization completed for ${item.transcriptionId}: turns=${turns.size}, speakers=${assigned.speakerCount}, segments=${assigned.segments.size}",
        )
    }

    override fun onDestroy() {
        isForegroundActive = false
        releaseWakeLock()
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    sealed interface DiarizationJobStatus {
        data object Idle : DiarizationJobStatus
        data class Running(val transcriptionId: String, val stageText: String) : DiarizationJobStatus
        data class Completed(val transcriptionId: String, val speakerCount: Int) : DiarizationJobStatus
        data class Failed(val transcriptionId: String, val message: String) : DiarizationJobStatus
    }

    companion object {
        private const val TAG = "OpenstyleTxService"
        private const val CHANNEL_ID = "openstyle_transcription"
        internal const val NOTIFICATION_ID = 2001
        internal const val NOTIFICATION_DONE_BASE_ID = 3000

        private val _diarizationStatus = MutableStateFlow<DiarizationJobStatus>(DiarizationJobStatus.Idle)
        val diarizationStatus: StateFlow<DiarizationJobStatus> = _diarizationStatus.asStateFlow()

        fun clearDiarizationStatus() {
            if (_diarizationStatus.value !is DiarizationJobStatus.Running) {
                _diarizationStatus.value = DiarizationJobStatus.Idle
            }
        }

        internal fun completionNotificationId(transcriptionId: String): Int =
            NOTIFICATION_DONE_BASE_ID + (transcriptionId.hashCode() and 0x7FFF)

        private const val ACTION_IMPORT_AUDIO = "com.openstyle.mobile.action.IMPORT_AUDIO"
        private const val ACTION_RETRANSCRIBE = "com.openstyle.mobile.action.RETRANSCRIBE"
        private const val ACTION_DIARIZE = "com.openstyle.mobile.action.DIARIZE"
        private const val ACTION_START_LIVE = "com.openstyle.mobile.action.START_LIVE"
        private const val ACTION_PAUSE_LIVE = "com.openstyle.mobile.action.PAUSE_LIVE"
        private const val ACTION_RESUME_LIVE = "com.openstyle.mobile.action.RESUME_LIVE"
        private const val ACTION_STOP_LIVE = "com.openstyle.mobile.action.STOP_LIVE"
        private const val ACTION_CANCEL_JOB = "com.openstyle.mobile.action.CANCEL_JOB"
        private const val ACTION_DOWNLOAD_MODEL = "com.openstyle.mobile.action.DOWNLOAD_MODEL"
        private const val ACTION_CANCEL_DOWNLOAD = "com.openstyle.mobile.action.CANCEL_DOWNLOAD"

        private const val EXTRA_TRANSCRIPTION_ID = "extra_transcription_id"
        private const val EXTRA_RAW_INPUT_PATH = "extra_raw_input_path"
        private const val EXTRA_MODEL_ID = "extra_model_id"
        private const val EXTRA_LANGUAGE = "extra_language"
        private const val EXTRA_CLEAN_STYLE = "extra_clean_style"

        fun enqueueImportJob(context: Context, transcriptionId: String, rawInputPath: String) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_IMPORT_AUDIO
                putExtra(EXTRA_TRANSCRIPTION_ID, transcriptionId)
                putExtra(EXTRA_RAW_INPUT_PATH, rawInputPath)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun enqueueRetranscribeJob(
            context: Context,
            transcriptionId: String,
            modelId: String,
            language: String,
            cleanStyle: Boolean,
        ) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_RETRANSCRIBE
                putExtra(EXTRA_TRANSCRIPTION_ID, transcriptionId)
                putExtra(EXTRA_MODEL_ID, modelId)
                putExtra(EXTRA_LANGUAGE, language)
                putExtra(EXTRA_CLEAN_STYLE, cleanStyle)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun enqueueDiarizeJob(
            context: Context,
            transcriptionId: String,
        ) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_DIARIZE
                putExtra(EXTRA_TRANSCRIPTION_ID, transcriptionId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startLiveRecording(context: Context, transcriptionId: String) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_START_LIVE
                putExtra(EXTRA_TRANSCRIPTION_ID, transcriptionId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseLiveRecording(context: Context) {
            val intent = Intent(context, TranscriptionService::class.java).apply { action = ACTION_PAUSE_LIVE }
            context.startService(intent)
        }

        fun resumeLiveRecording(context: Context) {
            val intent = Intent(context, TranscriptionService::class.java).apply { action = ACTION_RESUME_LIVE }
            context.startService(intent)
        }

        fun stopLiveRecording(context: Context) {
            val intent = Intent(context, TranscriptionService::class.java).apply { action = ACTION_STOP_LIVE }
            context.startService(intent)
        }

        fun cancelJob(context: Context, transcriptionId: String) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_CANCEL_JOB
                putExtra(EXTRA_TRANSCRIPTION_ID, transcriptionId)
            }
            context.startService(intent)
        }

        fun startModelDownload(context: Context, modelId: String) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_DOWNLOAD_MODEL
                putExtra(EXTRA_MODEL_ID, modelId)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w(TAG, "Falling back to direct model download (FGS unavailable): ${err.message}")
                (context.applicationContext as? OpenstyleApp)?.container?.modelDownloader?.startDownload(modelId)
            }
        }

        fun cancelModelDownload(context: Context, modelId: String) {
            val intent = Intent(context, TranscriptionService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
                putExtra(EXTRA_MODEL_ID, modelId)
            }
            runCatching {
                context.startService(intent)
            }.onFailure {
                (context.applicationContext as? OpenstyleApp)?.container?.modelDownloader?.cancelDownload(modelId)
            }
        }
    }
}
