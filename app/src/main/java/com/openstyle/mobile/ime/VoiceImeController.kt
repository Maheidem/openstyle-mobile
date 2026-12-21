package com.openstyle.mobile.ime

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.openstyle.mobile.asr.AsrEngineManager
import com.openstyle.mobile.asr.ChunkedTranscriber
import com.openstyle.mobile.audio.AudioInputPreference
import com.openstyle.mobile.audio.AudioInputRouter
import com.openstyle.mobile.audio.LiveRecorder
import com.openstyle.mobile.audio.OnlineUtteranceDetector
import com.openstyle.mobile.audio.PartialUtteranceSnapshot
import com.openstyle.mobile.audio.UtteranceSlice
import com.openstyle.mobile.model.ModelCatalog
import com.openstyle.mobile.model.ModelDownloader
import com.openstyle.mobile.model.ModelInstallState
import com.openstyle.mobile.model.ModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

enum class VoiceImePhase {
    IDLE,
    LOADING_MODEL,
    LISTENING,
    PROCESSING,
    SETUP_NO_MODEL,
    SETUP_NO_MIC_PERMISSION,
    MIC_BUSY_LIVE_RECORDING,
}

data class VoiceImeUiState(
    val phase: VoiceImePhase = VoiceImePhase.IDLE,
    val elapsedMs: Long = 0L,
    val waveformBars: List<Float> = List(WAVEFORM_BAR_COUNT) { 0.10f },
    val statusHint: String = "INSERINDO DIRETO NO CAMPO",
    val activeModelShortLabel: String = "NANO",
    val languageCode: String = "auto",
    val canUndo: Boolean = false,
    val errorMessage: String? = null,
) {
    val isListening: Boolean
        get() = phase == VoiceImePhase.LISTENING

    val isActiveSession: Boolean
        get() = phase == VoiceImePhase.LOADING_MODEL ||
            phase == VoiceImePhase.LISTENING ||
            phase == VoiceImePhase.PROCESSING

    companion object {
        const val WAVEFORM_BAR_COUNT = 32
    }
}

/**
 * Ephemeral offline voice dictation controller dedicated to [OpenstyleVoiceImeService].
 *
 * Reuses [AsrEngineManager], [OnlineUtteranceDetector], Silero VAD v6.2, and loop guard from
 * the main Openstyle ASR pipeline, while skipping WAV persistence, Room DB writes, and word
 * timestamps (`wordTimestamps = false`) for lowest latency and zero Library clutter.
 */
class VoiceImeController(
    private val scope: CoroutineScope,
    private val asrEngineManager: AsrEngineManager,
    private val modelDownloader: ModelDownloader,
    private val liveRecorder: LiveRecorder,
    private val audioInputRouter: AudioInputRouter? = null,
) {
    private val _state = MutableStateFlow(VoiceImeUiState())
    val state: StateFlow<VoiceImeUiState> = _state.asStateFlow()

    private val sessionActive = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)
    private var sessionJob: Job? = null

    fun refreshReadiness(
        hasMicPermission: Boolean,
        preferredAppModelId: String,
        voiceImeModelId: String = "",
        languageCode: String,
        canUndo: Boolean,
    ): ModelSpec? {
        val resolvedModel = resolveVoiceImeModel(
            states = modelDownloader.states.value,
            voiceImeModelId = voiceImeModelId,
            preferredAppModelId = preferredAppModelId,
        )
        val liveBusy = liveRecorder.state.value.isRecording
        val nextPhase = when {
            sessionActive.get() -> _state.value.phase
            liveBusy -> VoiceImePhase.MIC_BUSY_LIVE_RECORDING
            !hasMicPermission -> VoiceImePhase.SETUP_NO_MIC_PERMISSION
            resolvedModel == null -> VoiceImePhase.SETUP_NO_MODEL
            else -> VoiceImePhase.IDLE
        }
        _state.update { st ->
            st.copy(
                phase = nextPhase,
                activeModelShortLabel = compactModelLabel(resolvedModel),
                languageCode = languageCode,
                canUndo = canUndo,
                errorMessage = if (nextPhase == VoiceImePhase.IDLE) null else st.errorMessage,
            )
        }
        return resolvedModel
    }

    fun updateLanguageDisplay(languageCode: String) {
        _state.update { it.copy(languageCode = languageCode) }
    }

    fun updateCanUndo(canUndo: Boolean) {
        _state.update { it.copy(canUndo = canUndo) }
    }

    /**
     * Starts an ephemeral voice dictation session. Emits speculative partials via [onPartialText]
     * and finalized punctuated segments via [onCommitText], both delivered on the Main dispatcher.
     */
    fun startDictation(
        hasMicPermission: Boolean,
        preferredAppModelId: String,
        voiceImeModelId: String = "",
        language: String,
        cleanStyle: Boolean,
        threads: Int,
        preferredAudioInput: String = AudioInputPreference.AUTO,
        onPartialText: (String) -> Unit,
        onCommitText: (String) -> Unit,
        onSessionEnded: (committedAny: Boolean) -> Unit,
    ): Boolean {
        val modelSpec = refreshReadiness(
            hasMicPermission = hasMicPermission,
            preferredAppModelId = preferredAppModelId,
            voiceImeModelId = voiceImeModelId,
            languageCode = language,
            canUndo = _state.value.canUndo,
        )
        if (!hasMicPermission || modelSpec == null || liveRecorder.state.value.isRecording) {
            return false
        }
        if (!sessionActive.compareAndSet(false, true)) return false
        stopRequested.set(false)

        val modelFile = modelDownloader.fileFor(modelSpec)
        val vadFile = modelDownloader.fileFor(ModelCatalog.sileroVad)
        val hasVad = modelDownloader.isInstalled(ModelCatalog.ID_SILERO_VAD)

        _state.update {
            it.copy(
                phase = VoiceImePhase.LOADING_MODEL,
                elapsedMs = 0L,
                waveformBars = List(VoiceImeUiState.WAVEFORM_BAR_COUNT) { 0.10f },
                statusHint = "CARREGANDO ${compactModelLabel(modelSpec)}...",
                activeModelShortLabel = compactModelLabel(modelSpec),
                languageCode = language,
                errorMessage = null,
            )
        }

        sessionJob = scope.launch(Dispatchers.IO) {
            var audioRecord: AudioRecord? = null
            var audioRouteHandle: AudioInputRouter.AudioRouteHandle? = null
            var committedAny = false
            val finalChannel = Channel<UtteranceSlice>(Channel.UNLIMITED)
            val partialChannel = Channel<PartialUtteranceSnapshot>(Channel.CONFLATED)
            val workSignal = Channel<Unit>(Channel.CONFLATED)
            val finalsClosed = AtomicBoolean(false)
            val highestClosedChunkIndex = AtomicInteger(-1)

            fun enqueueFinal(slice: UtteranceSlice) {
                highestClosedChunkIndex.updateAndGet { prev -> max(prev, slice.chunkIndex) }
                finalChannel.trySend(slice)
                workSignal.trySend(Unit)
            }

            try {
                // Ensure model is loaded BEFORE starting AudioRecord so cold-start doesn't overflow ring buffer
                val (vadReady) = asrEngineManager.withActiveJob { engine ->
                    val (_, loadMs) = engine.ensureAsrLoaded(modelFile, threads)
                    asrEngineManager.markModelLoaded(modelFile, threads, loadMs)
                    val vadLoaded = if (hasVad && vadFile.exists()) {
                        runCatching {
                            engine.ensureVadLoaded(vadFile, nThreads = 1)
                            true
                        }.getOrDefault(false)
                    } else {
                        false
                    }
                    Pair(vadLoaded, loadMs)
                }

                if (stopRequested.get() || !isActive) {
                    return@launch
                }

                val langHint = language.takeIf { it.isNotBlank() && it != "auto" }

                val consumerJob = launch(Dispatchers.Default) {
                    asrEngineManager.withActiveJob { engine ->
                        while (true) {
                            var processedFinal = false
                            while (true) {
                                val slice = finalChannel.tryReceive().getOrNull() ?: break
                                processedFinal = true
                                _state.update {
                                    it.copy(
                                        statusHint = if (stopRequested.get()) "FINALIZANDO..." else "FECHANDO FRASE...",
                                    )
                                }
                                try {
                                    val hasSpeech = if (vadReady) {
                                        engine.runVad(slice.pcmFloat).isNotEmpty()
                                    } else {
                                        true
                                    }
                                    if (hasSpeech) {
                                        val res = engine.transcribe(
                                            pcm = slice.pcmFloat,
                                            language = langHint,
                                            cleanStyle = cleanStyle,
                                            wordTimestamps = false,
                                        )
                                        val cleaned = ChunkedTranscriber.collapseLoopRepeats(res.text.trim())
                                        if (cleaned.isNotEmpty()) {
                                            committedAny = true
                                            withContext(Dispatchers.Main) {
                                                onCommitText(cleaned)
                                            }
                                        }
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                    // Keep dictation resilient if one utterance fails
                                } finally {
                                    if (!stopRequested.get()) {
                                        _state.update { it.copy(statusHint = "INSERINDO DIRETO NO CAMPO") }
                                    }
                                }
                            }

                            if (finalsClosed.get() && finalChannel.tryReceive().getOrNull() == null) {
                                break
                            }

                            if (!processedFinal && !stopRequested.get() && !finalsClosed.get()) {
                                val snap = partialChannel.tryReceive().getOrNull()
                                if (snap != null && snap.chunkIndex > highestClosedChunkIndex.get()) {
                                    try {
                                        val hasSpeech = if (vadReady) {
                                            engine.runVad(snap.pcmFloat).isNotEmpty()
                                        } else {
                                            true
                                        }
                                        if (hasSpeech && snap.chunkIndex > highestClosedChunkIndex.get()) {
                                            val res = engine.transcribe(
                                                pcm = snap.pcmFloat,
                                                language = langHint,
                                                cleanStyle = cleanStyle,
                                                wordTimestamps = false,
                                            )
                                            val cleaned = ChunkedTranscriber.collapseLoopRepeats(res.text.trim())
                                            if (cleaned.isNotEmpty() && snap.chunkIndex > highestClosedChunkIndex.get() && !stopRequested.get()) {
                                                withContext(Dispatchers.Main) {
                                                    onPartialText(cleaned)
                                                }
                                            }
                                        }
                                    } catch (ce: CancellationException) {
                                        throw ce
                                    } catch (_: Throwable) {
                                        // Non-fatal speculative partial failure
                                    }
                                    continue
                                }
                            } else if (processedFinal) {
                                continue
                            }

                            if (finalsClosed.get()) break
                            val sig = workSignal.receiveCatching()
                            if (sig.isClosed && finalsClosed.get() && finalChannel.tryReceive().getOrNull() == null) {
                                break
                            }
                        }
                    }
                }

                audioRecord = createAudioRecord()
                val detector = OnlineUtteranceDetector(
                    sampleRate = SAMPLE_RATE,
                    frameMs = FRAME_MS,
                    silenceHangoverMs = 650,
                    partialFirstDelayMs = 1_200,
                    partialIntervalMs = 1_500,
                )

                val rec = audioRecord!!
                audioRouteHandle = audioInputRouter?.applyRoute(rec, preferredAudioInput)
                rec.startRecording()
                _state.update {
                    it.copy(
                        phase = VoiceImePhase.LISTENING,
                        statusHint = "INSERINDO DIRETO NO CAMPO",
                    )
                }

                val frameBuf = ShortArray(FRAME_SAMPLES)
                var totalSamples = 0L
                var framesSinceUi = 0

                while (isActive && !stopRequested.get()) {
                    val read = rec.read(frameBuf, 0, FRAME_SAMPLES)
                    if (read <= 0) continue
                    totalSamples += read

                    val rmsDb = OnlineUtteranceDetector.computeRmsDb(
                        if (read == FRAME_SAMPLES) frameBuf else frameBuf.copyOf(read),
                    )
                    framesSinceUi++
                    if (framesSinceUi >= 2) {
                        framesSinceUi = 0
                        val bar = OnlineUtteranceDetector.rmsDbToBarHeight(rmsDb)
                        val elapsedMs = (totalSamples * 1000L) / SAMPLE_RATE
                        _state.update { st ->
                            st.copy(
                                elapsedMs = elapsedMs,
                                waveformBars = st.waveformBars.drop(1) + bar,
                            )
                        }
                    }

                    val closedSlice = detector.pushFrame(frameBuf, read)
                    if (closedSlice != null) {
                        enqueueFinal(closedSlice)
                    } else if (!stopRequested.get()) {
                        detector.pollPartialSnapshot()?.let { snap ->
                            partialChannel.trySend(snap)
                            workSignal.trySend(Unit)
                        }
                    }
                }

                // Stopping: close mic, flush trailing speech, drain final ASR queue
                _state.update {
                    it.copy(
                        phase = VoiceImePhase.PROCESSING,
                        statusHint = "FINALIZANDO...",
                    )
                }
                runCatching { rec.stop() }
                detector.flushRemaining()?.let { slice ->
                    enqueueFinal(slice)
                }
                finalsClosed.set(true)
                finalChannel.close()
                partialChannel.close()
                workSignal.trySend(Unit)
                workSignal.close()

                consumerJob.join()
            } catch (ce: CancellationException) {
                finalsClosed.set(true)
                finalChannel.close()
                partialChannel.close()
                workSignal.close()
                throw ce
            } catch (t: Throwable) {
                finalsClosed.set(true)
                finalChannel.close()
                partialChannel.close()
                workSignal.close()
                _state.update {
                    it.copy(
                        errorMessage = t.message ?: "Erro no ditado local",
                    )
                }
            } finally {
                runCatching { audioRouteHandle?.close() }
                runCatching { audioRecord?.release() }
                sessionActive.set(false)
                stopRequested.set(false)
                _state.update { st ->
                    val nextPhase = when {
                        liveRecorder.state.value.isRecording -> VoiceImePhase.MIC_BUSY_LIVE_RECORDING
                        else -> VoiceImePhase.IDLE
                    }
                    st.copy(
                        phase = nextPhase,
                        elapsedMs = 0L,
                        waveformBars = List(VoiceImeUiState.WAVEFORM_BAR_COUNT) { 0.10f },
                        statusHint = "INSERINDO DIRETO NO CAMPO",
                    )
                }
                withContext(Dispatchers.Main) {
                    onSessionEnded(committedAny)
                }
            }
        }
        return true
    }

    /**
     * Gracefully stops listening, flushes trailing speech, and commits the final utterance.
     */
    fun stopDictation(): Boolean {
        if (!sessionActive.get()) return false
        if (!stopRequested.compareAndSet(false, true)) return false
        _state.update {
            if (it.isActiveSession) {
                it.copy(phase = VoiceImePhase.PROCESSING, statusHint = "FINALIZANDO...")
            } else {
                it
            }
        }
        return true
    }

    /**
     * Immediately aborts dictation (e.g. when the IME window hides or user switches keyboards).
     */
    fun cancelImmediate() {
        stopRequested.set(true)
        sessionJob?.cancel()
        sessionJob = null
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(FRAME_SAMPLES * 4)
        val bufferBytes = max(minBuf * 2, SAMPLE_RATE * 2)

        val preferred = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
        )
        if (preferred.state == AudioRecord.STATE_INITIALIZED) {
            return preferred
        }
        preferred.release()

        val fallback = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
        )
        if (fallback.state != AudioRecord.STATE_INITIALIZED) {
            fallback.release()
            throw IllegalStateException("Não foi possível inicializar o microfone.")
        }
        return fallback
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FRAME_MS = 20
        private const val FRAME_SAMPLES = (SAMPLE_RATE * FRAME_MS) / 1000

        /**
         * Resolves which ASR model the Voice IME should run:
         * 1. Explicit [voiceImeModelId] chosen in Voice Keyboard settings (if installed).
         * 2. The user's active app model [preferredAppModelId] (if installed).
         * 3. Any remaining installed ASR model as a safe fallback.
         */
        fun resolveVoiceImeModel(
            states: Map<String, ModelInstallState>,
            voiceImeModelId: String = "",
            preferredAppModelId: String,
        ): ModelSpec? {
            if (voiceImeModelId.isNotBlank() && states[voiceImeModelId] is ModelInstallState.Installed) {
                return ModelCatalog.findById(voiceImeModelId)
            }
            if (states[preferredAppModelId] is ModelInstallState.Installed) {
                return ModelCatalog.findById(preferredAppModelId)
            }
            return ModelCatalog.asrModels.firstOrNull { spec ->
                states[spec.id] is ModelInstallState.Installed
            }
        }

        fun compactModelLabel(spec: ModelSpec?): String = when (spec?.id) {
            ModelCatalog.ID_COHERE_NANO_Q8_0 -> "NANO"
            ModelCatalog.ID_COHERE_Q8_0 -> "COHERE 2.0"
            ModelCatalog.ID_COHERE_Q4_K_M -> "COHERE Q4"
            ModelCatalog.ID_COHERE_Q5_K_M -> "COHERE Q5"
            null -> "SEM MODELO"
            else -> spec.shortLabel
        }

        fun nextQuickLanguage(current: String): String = when (current.lowercase(Locale.US)) {
            "pt" -> "en"
            "en" -> "auto"
            else -> "pt"
        }

        fun languageBadgeCode(code: String): String = when (code.lowercase(Locale.US)) {
            "" -> "AUTO"
            else -> code.uppercase(Locale.US)
        }
    }
}
