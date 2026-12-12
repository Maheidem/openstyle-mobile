package com.openstyle.mobile.asr

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.Closeable
import java.io.File

/**
 * Coordinates native transcribe.cpp sessions behind a Mutex so at most ONE
 * heavyweight ASR model resides in RAM at a time.
 */
class TranscribeEngine : Closeable {
    private val mutex = Mutex()

    private var asrHandle: Long = 0L
    private var loadedAsrPath: String? = null
    private var loadedAsrThreads: Int = 0
    private var cachedModelInfo: NativeModelInfo? = null

    private var vadHandle: Long = 0L
    private var loadedVadPath: String? = null

    fun libraryVersion(): String = TranscribeNative.nativeLibraryVersion()

    suspend fun ensureAsrLoaded(modelFile: File, nThreads: Int): Pair<NativeModelInfo, Long> =
        mutex.withLock {
            val path = modelFile.absolutePath
            if (asrHandle != 0L && loadedAsrPath == path && loadedAsrThreads == nThreads) {
                return@withLock cachedModelInfo!! to 0L
            }
            unloadAsrLocked()

            val t0 = System.nanoTime()
            val handle = TranscribeNative.nativeLoadAsr(path, nThreads)
            val wallLoadMs = (System.nanoTime() - t0) / 1_000_000L
            val info = TranscribeNative.parseModelInfo(TranscribeNative.nativeGetModelInfo(handle))

            asrHandle = handle
            loadedAsrPath = path
            loadedAsrThreads = nThreads
            cachedModelInfo = info
            info to wallLoadMs
        }

    suspend fun ensureVadLoaded(vadFile: File, nThreads: Int = 1) = mutex.withLock {
        val path = vadFile.absolutePath
        if (vadHandle != 0L && loadedVadPath == path) return@withLock
        unloadVadLocked()
        vadHandle = TranscribeNative.nativeLoadVad(path, nThreads)
        loadedVadPath = path
    }

    suspend fun runVad(
        pcm: FloatArray,
        threshold: Double = 0.5,
        minSpeechMs: Int = 250,
        minSilenceMs: Int = 200,
        speechPadMs: Int = 30,
    ): List<SpeechSpan> = mutex.withLock {
        val handle = vadHandle
        check(handle != 0L) { "VAD model is not loaded" }
        val raw = TranscribeNative.nativeRunVad(
            handle = handle,
            pcm = pcm,
            threshold = threshold,
            minSpeechMs = minSpeechMs,
            minSilenceMs = minSilenceMs,
            speechPadMs = speechPadMs,
        )
        val spans = ArrayList<SpeechSpan>(raw.size / 2)
        var i = 0
        while (i + 1 < raw.size) {
            val start = raw[i]
            val end = raw[i + 1]
            if (end > start) {
                spans.add(SpeechSpan(start, end))
            }
            i += 2
        }
        spans
    }

    suspend fun transcribe(
        pcm: FloatArray,
        language: String?,
        cleanStyle: Boolean,
        wordTimestamps: Boolean,
    ): NativeTranscribeResult = mutex.withLock {
        val handle = asrHandle
        check(handle != 0L) { "ASR model is not loaded" }
        TranscribeNative.nativeTranscribePcm(
            handle = handle,
            pcm = pcm,
            language = language,
            cleanStyle = cleanStyle,
            wordTimestamps = wordTimestamps,
        )
    }

    suspend fun unloadAsr() = mutex.withLock {
        unloadAsrLocked()
    }

    suspend fun unloadVad() = mutex.withLock {
        unloadVadLocked()
    }

    override fun close() {
        unloadAsrLocked()
        unloadVadLocked()
    }

    private fun unloadAsrLocked() {
        if (asrHandle != 0L) {
            TranscribeNative.nativeFreeAsr(asrHandle)
            asrHandle = 0L
        }
        loadedAsrPath = null
        loadedAsrThreads = 0
        cachedModelInfo = null
    }

    private fun unloadVadLocked() {
        if (vadHandle != 0L) {
            TranscribeNative.nativeFreeVad(vadHandle)
            vadHandle = 0L
        }
        loadedVadPath = null
    }
}
