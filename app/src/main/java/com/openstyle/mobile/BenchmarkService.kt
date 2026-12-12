package com.openstyle.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.openstyle.mobile.asr.TranscribeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class BenchmarkLiveState(
    val isRunning: Boolean = false,
    val statusText: String = "Ready",
    val errorText: String? = null,
    val lastResult: BenchmarkRunResult? = null,
)

object EngineHolder {
    val engine: TranscribeEngine = TranscribeEngine()
}

class BenchmarkService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val notification = buildNotification("Preparing benchmark...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val modelName = intent?.getStringExtra(EXTRA_MODEL)?.takeIf { it.isNotBlank() }
        val audioName = intent?.getStringExtra(EXTRA_AUDIO)?.takeIf { it.isNotBlank() }
        if (modelName == null || audioName == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (_state.value.isRunning) {
            Log.w(TAG, "Ignoring concurrent benchmark request while running")
            return START_NOT_STICKY
        }

        val refreshed = BenchmarkRunner.discoverAssets(this)
        val modelFile = refreshed.asrModels.firstOrNull { it.name == modelName }
            ?: File(refreshed.modelsDir, modelName)
        val audioFile = refreshed.audioFiles.firstOrNull { it.name == audioName }
            ?: File(refreshed.audioDir, audioName)
        val language = intent.getStringExtra(EXTRA_LANG) ?: "pt"
        val clean = (intent.getStringExtra(EXTRA_STYLE) ?: "clean") != "verbatim"
        val threads = intent.getIntExtra(EXTRA_THREADS, 4)
        val timestamps = intent.getBooleanExtra(EXTRA_TIMESTAMPS, true)
        val vad = intent.getBooleanExtra(EXTRA_VAD, true)
        val outName = intent.getStringExtra(EXTRA_OUT)

        if (!modelFile.exists() || !audioFile.exists()) {
            val msg = "Missing bench asset: modelExists=${modelFile.exists()} (${modelFile.absolutePath}) audioExists=${audioFile.exists()} (${audioFile.absolutePath})"
            Log.e(TAG, "OPENSTYLE_BENCH_ERROR: $msg")
            _state.value = _state.value.copy(isRunning = false, statusText = msg, errorText = msg)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        _state.value = _state.value.copy(
            isRunning = true,
            errorText = null,
            statusText = "Starting ${modelFile.name}...",
        )

        serviceScope.launch {
            try {
                val result = BenchmarkRunner.runBenchmark(
                    context = applicationContext,
                    engine = EngineHolder.engine,
                    modelFile = modelFile,
                    vadFile = refreshed.vadModel,
                    audioFile = audioFile,
                    language = language,
                    cleanStyle = clean,
                    wordTimestamps = timestamps,
                    vadGateEnabled = vad,
                    threads = threads,
                    outFileName = outName,
                    onProgress = { msg ->
                        _state.value = _state.value.copy(statusText = msg)
                        updateNotification(msg)
                    },
                )
                _state.value = _state.value.copy(
                    isRunning = false,
                    lastResult = result,
                    statusText = "Done (${result.jsonReportFile.name})",
                )
            } catch (t: Throwable) {
                Log.e(TAG, "OPENSTYLE_BENCH_ERROR: ${t.message}", t)
                _state.value = _state.value.copy(
                    isRunning = false,
                    errorText = t.stackTraceToString(),
                    statusText = "Failed: ${t.message}",
                )
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Transcription Benchmark",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Openstyle Mobile")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        private const val TAG = "OpenstyleBench"
        private const val CHANNEL_ID = "openstyle_benchmark"
        private const val NOTIFICATION_ID = 1001

        const val EXTRA_MODEL = "bench_model"
        const val EXTRA_AUDIO = "bench_audio"
        const val EXTRA_LANG = "bench_lang"
        const val EXTRA_STYLE = "bench_style"
        const val EXTRA_THREADS = "bench_threads"
        const val EXTRA_TIMESTAMPS = "bench_timestamps"
        const val EXTRA_VAD = "bench_vad"
        const val EXTRA_OUT = "bench_out"

        private val _state = MutableStateFlow(BenchmarkLiveState())
        val state: StateFlow<BenchmarkLiveState> = _state.asStateFlow()

        fun start(
            context: Context,
            modelName: String,
            audioName: String,
            language: String,
            cleanStyle: Boolean,
            threads: Int,
            wordTimestamps: Boolean,
            vadGate: Boolean,
            outFileName: String? = null,
        ) {
            val intent = Intent(context, BenchmarkService::class.java).apply {
                putExtra(EXTRA_MODEL, modelName)
                putExtra(EXTRA_AUDIO, audioName)
                putExtra(EXTRA_LANG, language)
                putExtra(EXTRA_STYLE, if (cleanStyle) "clean" else "verbatim")
                putExtra(EXTRA_THREADS, threads)
                putExtra(EXTRA_TIMESTAMPS, wordTimestamps)
                putExtra(EXTRA_VAD, vadGate)
                if (!outFileName.isNullOrBlank()) {
                    putExtra(EXTRA_OUT, outFileName)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun setStatus(text: String) {
            _state.value = _state.value.copy(statusText = text)
        }
    }
}
