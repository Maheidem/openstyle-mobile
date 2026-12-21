package com.openstyle.mobile.asr

import android.content.ComponentCallbacks2
import com.openstyle.mobile.model.ModelCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class EngineRuntimeState(
    val loadedModelId: String? = null,
    val loadedModelPath: String? = null,
    val loadedThreads: Int = 0,
    val activeJobs: Int = 0,
    val lastLoadMs: Long = 0L,
    val isBusy: Boolean = false,
)

/**
 * Application-scoped coordinator wrapping [TranscribeEngine].
 * Enforces single-model residency, 5-minute idle auto-unload, and onTrimMemory release.
 */
class AsrEngineManager(
    private val scope: CoroutineScope,
    private val idleTimeoutMs: Long = DEFAULT_IDLE_TIMEOUT_MS,
) {
    private val engine = TranscribeEngine()
    private val stateMutex = Mutex()
    private var idleUnloadJob: Job? = null

    private val _runtimeState = MutableStateFlow(EngineRuntimeState())
    val runtimeState: StateFlow<EngineRuntimeState> = _runtimeState.asStateFlow()

    fun libraryVersion(): String = try {
        engine.libraryVersion()
    } catch (t: Throwable) {
        "unavailable (${t.message})"
    }

    suspend fun <T> withActiveJob(block: suspend (TranscribeEngine) -> T): T {
        stateMutex.withLock {
            idleUnloadJob?.cancel()
            idleUnloadJob = null
            val cur = _runtimeState.value
            _runtimeState.value = cur.copy(activeJobs = cur.activeJobs + 1, isBusy = true)
        }
        return try {
            block(engine)
        } finally {
            stateMutex.withLock {
                val cur = _runtimeState.value
                val nextJobs = (cur.activeJobs - 1).coerceAtLeast(0)
                _runtimeState.value = cur.copy(activeJobs = nextJobs, isBusy = nextJobs > 0)
                if (nextJobs == 0) {
                    scheduleIdleUnloadLocked()
                }
            }
        }
    }

    suspend fun markModelLoaded(modelFile: File, threads: Int, loadMs: Long) {
        val spec = ModelCatalog.findByFileName(modelFile.name)
        stateMutex.withLock {
            _runtimeState.value = _runtimeState.value.copy(
                loadedModelId = spec?.id,
                loadedModelPath = modelFile.absolutePath,
                loadedThreads = threads,
                lastLoadMs = if (loadMs > 0L) loadMs else _runtimeState.value.lastLoadMs,
            )
        }
    }

    suspend fun unloadIfIdle(): Boolean {
        val canUnload = stateMutex.withLock {
            _runtimeState.value.activeJobs == 0
        }
        if (!canUnload) return false
        engine.unloadAsr()
        engine.unloadVad()
        engine.unloadDiarizer()
        stateMutex.withLock {
            if (_runtimeState.value.activeJobs == 0) {
                idleUnloadJob?.cancel()
                idleUnloadJob = null
                _runtimeState.value = _runtimeState.value.copy(
                    loadedModelId = null,
                    loadedModelPath = null,
                    loadedThreads = 0,
                )
            }
        }
        return true
    }

    suspend fun unloadIfMatches(file: File) {
        val matches = stateMutex.withLock {
            _runtimeState.value.loadedModelPath == file.absolutePath && _runtimeState.value.activeJobs == 0
        }
        if (matches) {
            unloadIfIdle()
        }
    }

    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            scope.launch(Dispatchers.IO) {
                unloadIfIdle()
            }
        }
    }

    private fun scheduleIdleUnloadLocked() {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch(Dispatchers.IO) {
            delay(idleTimeoutMs)
            unloadIfIdle()
        }
    }

    companion object {
        private const val DEFAULT_IDLE_TIMEOUT_MS = 5L * 60L * 1000L
    }
}
