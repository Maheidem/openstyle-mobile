package com.openstyle.mobile.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.openstyle.mobile.asr.AsrEngineManager
import com.openstyle.mobile.asr.ChunkedTranscriber
import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.data.db.TranscriptionRepository
import com.openstyle.mobile.data.db.TranscriptionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class LivePartialDraft(
    val chunkIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class PartialUtteranceSnapshot(
    val chunkIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val pcmFloat: FloatArray,
)

data class LiveRecordingState(
    val transcriptionId: String? = null,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isStopping: Boolean = false,
    val elapsedMs: Long = 0L,
    val waveformBars: List<Float> = List(WAVEFORM_BAR_COUNT) { 0.08f },
    val isProcessingUtterance: Boolean = false,
    val isUpdatingPartial: Boolean = false,
    val pendingUtterances: Int = 0,
    val partialDraft: LivePartialDraft? = null,
    val activeModelLabel: String = "",
    val language: String = "auto",
    val errorMessage: String? = null,
) {
    companion object {
        const val WAVEFORM_BAR_COUNT = 36
    }
}

data class UtteranceSlice(
    val chunkIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val pcmFloat: FloatArray,
)

data class LiveFinishResult(
    val transcriptionId: String,
    val completedOk: Boolean,
    val title: String,
    val durationMs: Long,
)

/**
 * Pure-Kotlin online utterance detector v2 used by [LiveRecorder].
 * - Sliding 3 s window + 20th-percentile ambient noise floor initialized from actual mic frames
 *   (fixes the -55 dB floor trap on real phone microphones with -36..-40 dBFS room noise).
 * - 280 ms pre-roll circular buffer so initial syllables are never clipped.
 * - Closes natural pauses after 520 ms silence (if voiced >= 450 ms).
 * - Continuous speech ("matraca") between 8 s and 12 s: closes opportunistically on a >= 120 ms
 *   micro-breath dip, or retroactively splits at the quietest 60 ms micro-breath in [8 s .. 12 s]
 *   at 12 s with zero-loss carry-over into the next utterance.
 * - Emits periodic speculative partial snapshots (~1.8 s first draft, then every ~2.8 s) via
 *   [pollPartialSnapshot].
 */
class OnlineUtteranceDetector(
    private val sampleRate: Int = 16_000,
    private val frameMs: Int = 20,
    private val preRollMs: Int = 280,
    private val noiseWindowMs: Int = 3_000,
    private val openMarginDb: Double = 9.0,
    private val closeMarginDb: Double = 5.5,
    private val minSpeechMs: Int = 450,
    private val silenceHangoverMs: Int = 520,
    private val softSplitStartMs: Int = 8_000,
    private val hardSplitMaxMs: Int = 12_000,
    private val microBreathHoldMs: Int = 120,
    private val microBreathWindowMs: Int = 60,
    private val partialFirstDelayMs: Int = 1_800,
    private val partialIntervalMs: Int = 2_800,
) {
    private val frameSamples = (sampleRate * frameMs) / 1000
    private val preRollFrames = max(1, preRollMs / frameMs)
    private val noiseWindowFrames = max(5, noiseWindowMs / frameMs)

    private val preRollQueue = ArrayDeque<Pair<ShortArray, Double>>(preRollFrames + 1)
    private var preRollStartSample = 0L

    private val ambientWindow = ArrayDeque<Double>(noiseWindowFrames + 1)
    private val allRecentWindow = ArrayDeque<Double>(noiseWindowFrames + 1)
    private var hasSeenFrame = false
    private var smoothedRmsDb = -55.0
    private var noiseFloorDb = -55.0

    private var inSpeech = false
    private var voicedMs = 0
    private var trailingSilenceMs = 0
    private var microBreathDipMs = 0
    private var utteranceStartMs = 0L
    private var utteranceSamples = ArrayList<Short>(sampleRate * 8)
    private var utteranceFrameDb = ArrayList<Double>(640)
    private var utteranceFrameEndSample = ArrayList<Int>(640)
    private var lastPartialSnapshotDurationMs = 0L
    private var nextChunkIndex = 0
    private var totalSamplesSeen = 0L

    val currentNoiseFloorDb: Double
        get() = noiseFloorDb

    fun pushFrame(samples: ShortArray, count: Int = samples.size): UtteranceSlice? {
        if (count <= 0) return null
        val frameCopy = if (count == samples.size) samples.copyOf() else samples.copyOfRange(0, count)
        val rmsDb = computeRmsDb(frameCopy)
        val frameStartSample = totalSamplesSeen
        totalSamplesSeen += count

        if (!hasSeenFrame) {
            if (rmsDb <= -75.0) {
                // Skip digital-zero mic warmup frames so they don't poison the noise floor at -68 dBFS
                return null
            }
            hasSeenFrame = true
            smoothedRmsDb = rmsDb
            // Initialize immediately from real mic floor, capped at -32 dBFS so immediate speech on
            // frame 0 (-22..-10 dBFS) still opens right away while -38 dBFS room noise stays closed.
            noiseFloorDb = rmsDb.coerceIn(-68.0, -32.0)
        } else {
            smoothedRmsDb = 0.7 * smoothedRmsDb + 0.3 * rmsDb
        }

        if (rmsDb > -75.0) {
            allRecentWindow.addLast(smoothedRmsDb)
            while (allRecentWindow.size > noiseWindowFrames) {
                allRecentWindow.removeFirst()
            }
        }

        val openThresh = max(-52.0, noiseFloorDb + openMarginDb)

        if (!inSpeech) {
            if (rmsDb >= openThresh) {
                inSpeech = true
                voicedMs = frameMs
                trailingSilenceMs = 0
                microBreathDipMs = 0
                lastPartialSnapshotDurationMs = 0L
                utteranceSamples.clear()
                utteranceFrameDb.clear()
                utteranceFrameEndSample.clear()

                utteranceStartMs = if (preRollQueue.isNotEmpty()) {
                    (preRollStartSample * 1000L) / sampleRate
                } else {
                    (frameStartSample * 1000L) / sampleRate
                }
                for ((preSamples, preDb) in preRollQueue) {
                    appendFrameToUtterance(preSamples, preDb)
                }
                preRollQueue.clear()
                appendFrameToUtterance(frameCopy, rmsDb)
            } else {
                if (rmsDb > -75.0) {
                    ambientWindow.addLast(smoothedRmsDb)
                    while (ambientWindow.size > noiseWindowFrames) {
                        ambientWindow.removeFirst()
                    }
                    if (ambientWindow.size >= 3) {
                        noiseFloorDb = percentile(ambientWindow, 0.20).coerceIn(-68.0, -30.0)
                    } else {
                        noiseFloorDb = smoothedRmsDb.coerceIn(-68.0, -32.0)
                    }
                }

                if (preRollQueue.isEmpty()) {
                    preRollStartSample = frameStartSample
                }
                preRollQueue.addLast(frameCopy to rmsDb)
                while (preRollQueue.size > preRollFrames) {
                    val (dropped, _) = preRollQueue.removeFirst()
                    preRollStartSample += dropped.size
                }
            }
            return null
        }

        // Safety valve while gate is open: allow floor to calibrate downward immediately on
        // quieter pauses, and gently track upward (capped at -32 dBFS) if mic AGC/room noise rises.
        if (allRecentWindow.size >= 25) {
            val recentLow = percentile(allRecentWindow, 0.20).coerceIn(-68.0, -32.0)
            noiseFloorDb = if (recentLow < noiseFloorDb) {
                recentLow
            } else {
                (noiseFloorDb * 0.92 + recentLow * 0.08).coerceIn(-68.0, -32.0)
            }
        }

        val closeThresh = max(-55.0, noiseFloorDb + closeMarginDb)
        val microBreathThresh = max(-52.0, noiseFloorDb + closeMarginDb + 2.0)

        appendFrameToUtterance(frameCopy, rmsDb)
        if (rmsDb >= closeThresh) {
            voicedMs += frameMs
            trailingSilenceMs = 0
        } else {
            trailingSilenceMs += frameMs
        }
        if (rmsDb < microBreathThresh) {
            microBreathDipMs += frameMs
        } else {
            microBreathDipMs = 0
        }

        val currentDurationMs = (utteranceSamples.size.toLong() * 1000L) / sampleRate

        // 1. Natural pause close (520 ms)
        if (trailingSilenceMs >= silenceHangoverMs) {
            return emitFullUtterance(forceEmit = false)
        }

        // 2. Opportunistic micro-breath close between 8 s and 12 s
        if (currentDurationMs >= softSplitStartMs && microBreathDipMs >= microBreathHoldMs) {
            return emitFullUtterance(forceEmit = true)
        }

        // 3. Retroactive split at quietest 60 ms micro-breath in [8 s .. 12 s] with carry-over
        if (currentDurationMs >= hardSplitMaxMs) {
            return splitAtQuietestMicroBreath(closeThresh)
        }

        return null
    }

    /**
     * Returns a speculative partial snapshot of the currently open utterance every ~2.8 s
     * (first draft at ~1.8 s), or null if no partial update is due.
     */
    fun pollPartialSnapshot(): PartialUtteranceSnapshot? {
        if (!inSpeech) return null
        if (voicedMs < minSpeechMs) return null
        if (trailingSilenceMs >= (silenceHangoverMs - 100).coerceAtLeast(0)) return null

        val sampleCount = utteranceSamples.size
        if (sampleCount < frameSamples * 4) return null
        val currentDurationMs = (sampleCount.toLong() * 1000L) / sampleRate

        val due = if (lastPartialSnapshotDurationMs == 0L) {
            currentDurationMs >= partialFirstDelayMs
        } else {
            (currentDurationMs - lastPartialSnapshotDurationMs) >= partialIntervalMs
        }
        if (!due) return null

        lastPartialSnapshotDurationMs = currentDurationMs
        val pcmFloat = FloatArray(sampleCount) { idx -> utteranceSamples[idx] / 32768f }
        return PartialUtteranceSnapshot(
            chunkIndex = nextChunkIndex,
            startMs = utteranceStartMs,
            endMs = utteranceStartMs + currentDurationMs,
            pcmFloat = pcmFloat,
        )
    }

    fun flushRemaining(): UtteranceSlice? {
        preRollQueue.clear()
        if (!inSpeech) return null
        return emitFullUtterance(forceEmit = false)
    }

    private fun emitFullUtterance(forceEmit: Boolean): UtteranceSlice? {
        val hadEnoughVoice = voicedMs >= minSpeechMs || forceEmit
        val sampleCount = utteranceSamples.size
        val startMs = utteranceStartMs
        val endMs = startMs + (sampleCount.toLong() * 1000L) / sampleRate

        inSpeech = false
        voicedMs = 0
        trailingSilenceMs = 0
        microBreathDipMs = 0
        lastPartialSnapshotDurationMs = 0L

        if (!hadEnoughVoice || sampleCount < frameSamples * 4) {
            utteranceSamples.clear()
            utteranceFrameDb.clear()
            utteranceFrameEndSample.clear()
            return null
        }

        val pcmFloat = FloatArray(sampleCount) { idx -> utteranceSamples[idx] / 32768f }
        utteranceSamples.clear()
        utteranceFrameDb.clear()
        utteranceFrameEndSample.clear()
        return UtteranceSlice(
            chunkIndex = nextChunkIndex++,
            startMs = startMs,
            endMs = endMs,
            pcmFloat = pcmFloat,
        )
    }

    private fun splitAtQuietestMicroBreath(closeThresh: Double): UtteranceSlice? {
        val totalSamples = utteranceSamples.size
        val totalFrames = utteranceFrameDb.size
        if (totalSamples < frameSamples * 4 || totalFrames == 0) {
            return emitFullUtterance(forceEmit = true)
        }

        val wFrames = max(1, microBreathWindowMs / frameMs)
        var minStart = 0
        while (minStart < totalFrames) {
            val frameEndMs = (utteranceFrameEndSample[minStart].toLong() * 1000L) / sampleRate
            if (frameEndMs >= softSplitStartMs) break
            minStart++
        }
        val maxStart = (totalFrames - wFrames).coerceAtLeast(minStart)
        if (minStart >= totalFrames || maxStart < minStart) {
            return emitFullUtterance(forceEmit = true)
        }

        // Scan newest-to-oldest so flat audio cuts cleanly near 12 s while any genuine
        // micro-breath dip in [8 s .. 12 s] wins, breaking ties toward the later breath.
        var bestStart = maxStart
        var bestAvgDb = Double.POSITIVE_INFINITY
        for (f in maxStart downTo minStart) {
            var sum = 0.0
            for (k in 0 until wFrames) {
                sum += utteranceFrameDb[f + k]
            }
            val avg = sum / wFrames
            if (avg < bestAvgDb - 0.05) {
                bestAvgDb = avg
                bestStart = f
            }
        }

        val cutFrameIdx = (bestStart + wFrames / 2).coerceIn(0, totalFrames - 1)
        val cutSampleCount = utteranceFrameEndSample[cutFrameIdx].coerceIn(frameSamples * 4, totalSamples)
        if (cutSampleCount >= totalSamples) {
            return emitFullUtterance(forceEmit = true)
        }

        val sliceStartMs = utteranceStartMs
        val sliceEndMs = sliceStartMs + (cutSampleCount.toLong() * 1000L) / sampleRate
        val pcmFloat = FloatArray(cutSampleCount) { idx -> utteranceSamples[idx] / 32768f }
        val emitted = UtteranceSlice(
            chunkIndex = nextChunkIndex++,
            startMs = sliceStartMs,
            endMs = sliceEndMs,
            pcmFloat = pcmFloat,
        )

        // Carry over [cutSampleCount .. totalSamples) seamlessly into the next open utterance
        val carrySampleCount = totalSamples - cutSampleCount
        val nextSamples = ArrayList<Short>(max(sampleRate * 8, carrySampleCount))
        for (i in cutSampleCount until totalSamples) {
            nextSamples.add(utteranceSamples[i])
        }
        val nextFrameDb = ArrayList<Double>(max(64, totalFrames - cutFrameIdx))
        val nextFrameEnd = ArrayList<Int>(max(64, totalFrames - cutFrameIdx))
        var nextVoiced = 0
        for (f in (cutFrameIdx + 1) until totalFrames) {
            val db = utteranceFrameDb[f]
            nextFrameDb.add(db)
            nextFrameEnd.add(utteranceFrameEndSample[f] - cutSampleCount)
            if (db >= closeThresh) nextVoiced += frameMs
        }

        utteranceSamples = nextSamples
        utteranceFrameDb = nextFrameDb
        utteranceFrameEndSample = nextFrameEnd
        utteranceStartMs = sliceEndMs
        inSpeech = utteranceSamples.isNotEmpty()
        voicedMs = nextVoiced
        trailingSilenceMs = 0
        microBreathDipMs = 0
        lastPartialSnapshotDurationMs = 0L

        return emitted
    }

    private fun appendFrameToUtterance(src: ShortArray, rmsDb: Double) {
        utteranceSamples.ensureCapacity(utteranceSamples.size + src.size)
        for (s in src) utteranceSamples.add(s)
        utteranceFrameDb.add(rmsDb)
        utteranceFrameEndSample.add(utteranceSamples.size)
    }

    private fun percentile(values: ArrayDeque<Double>, fraction: Double): Double {
        if (values.isEmpty()) return -55.0
        val sorted = values.toDoubleArray()
        sorted.sort()
        val idx = ((sorted.size - 1) * fraction).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }

    companion object {
        fun computeRmsDb(samples: ShortArray): Double {
            if (samples.isEmpty()) return -100.0
            var sumSq = 0.0
            for (s in samples) {
                val v = s / 32768.0
                sumSq += v * v
            }
            val rms = sqrt(sumSq / samples.size)
            return if (rms > 0.0) max(-100.0, 20.0 * log10(rms)) else -100.0
        }

        fun rmsDbToBarHeight(rmsDb: Double): Float {
            // Map [-58 dBFS .. -10 dBFS] -> [0.08f .. 1.0f]
            val norm = ((rmsDb + 58.0) / 48.0).coerceIn(0.0, 1.0)
            return (0.08 + norm * 0.92).toFloat()
        }
    }
}

class LiveRecorder(
    private val scope: CoroutineScope,
    private val asrEngineManager: AsrEngineManager,
    private val repository: TranscriptionRepository,
    private val audioInputRouter: AudioInputRouter? = null,
) {
    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private val sessionActive = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)
    private var sessionJob: Job? = null

    fun isActive(): Boolean = sessionActive.get()

    fun start(
        transcriptionId: String,
        outputWavFile: File,
        modelFile: File,
        modelLabel: String,
        vadFile: File?,
        language: String,
        cleanStyle: Boolean,
        threads: Int,
        keepAudioFiles: Boolean,
        preferredAudioInput: String = AudioInputPreference.AUTO,
        onNotificationUpdate: (String) -> Unit,
        onFinished: (LiveFinishResult) -> Unit,
    ) {
        if (!sessionActive.compareAndSet(false, true)) return
        paused.set(false)
        stopRequested.set(false)

        _state.value = LiveRecordingState(
            transcriptionId = transcriptionId,
            isRecording = true,
            isPaused = false,
            isStopping = false,
            elapsedMs = 0L,
            waveformBars = List(LiveRecordingState.WAVEFORM_BAR_COUNT) { 0.08f },
            activeModelLabel = modelLabel,
            language = language,
        )

        sessionJob = scope.launch(Dispatchers.IO) {
            val finalChannel = Channel<UtteranceSlice>(Channel.UNLIMITED)
            val partialChannel = Channel<PartialUtteranceSnapshot>(Channel.CONFLATED)
            val workSignal = Channel<Unit>(Channel.CONFLATED)
            val finalsClosed = AtomicBoolean(false)
            val highestClosedChunkIndex = AtomicInteger(-1)

            var wavWriter: WavWriter? = null
            var audioRecord: AudioRecord? = null
            var audioRouteHandle: AudioInputRouter.AudioRouteHandle? = null
            var totalAsrWallMs = 0L
            var completedOk = false
            var finalTitle = ""
            var finalDurationForCallback = 0L

            fun enqueueFinal(slice: UtteranceSlice) {
                highestClosedChunkIndex.accumulateAndGet(slice.chunkIndex) { prev, next -> max(prev, next) }
                _state.update { it.copy(pendingUtterances = it.pendingUtterances + 1) }
                finalChannel.trySend(slice)
                workSignal.trySend(Unit)
            }

            val consumerJob = launch(Dispatchers.IO) {
                asrEngineManager.withActiveJob { engine ->
                    val (_, loadMs) = engine.ensureAsrLoaded(modelFile, threads)
                    asrEngineManager.markModelLoaded(modelFile, threads, loadMs)
                    val vadReady = if (vadFile != null && vadFile.exists()) {
                        runCatching {
                            engine.ensureVadLoaded(vadFile, nThreads = 1)
                            true
                        }.getOrDefault(false)
                    } else {
                        false
                    }

                    val langHint = language.takeIf { it.isNotBlank() && it != "auto" }

                    while (true) {
                        // 1. Strict priority: drain ALL closed final utterances before any partial
                        var processedFinal = false
                        while (true) {
                            val slice = finalChannel.tryReceive().getOrNull() ?: break
                            processedFinal = true
                            _state.update {
                                it.copy(
                                    isProcessingUtterance = true,
                                    isUpdatingPartial = false,
                                    pendingUtterances = (it.pendingUtterances - 1).coerceAtLeast(0),
                                )
                            }
                            try {
                                val hasSpeech = if (vadReady) {
                                    engine.runVad(slice.pcmFloat).isNotEmpty()
                                } else {
                                    true
                                }
                                if (hasSpeech) {
                                    val t0 = System.nanoTime()
                                    val res = engine.transcribe(
                                        pcm = slice.pcmFloat,
                                        language = langHint,
                                        cleanStyle = cleanStyle,
                                        wordTimestamps = true,
                                    )
                                    totalAsrWallMs += (System.nanoTime() - t0) / 1_000_000L
                                    val cleaned = ChunkedTranscriber.collapseLoopRepeats(res.text.trim())
                                    if (cleaned.isNotEmpty()) {
                                        val globalWords = res.words.mapNotNull { w ->
                                            val txt = w.text.trim()
                                            if (txt.isEmpty()) {
                                                null
                                            } else {
                                                val absStart = (slice.startMs + w.t0Ms).coerceIn(slice.startMs, slice.endMs)
                                                val absEnd = (slice.startMs + w.t1Ms).coerceIn(absStart, slice.endMs)
                                                WordTimestamp(absStart, absEnd, txt)
                                            }
                                        }
                                        repository.appendSegment(
                                            transcriptionId = transcriptionId,
                                            chunkIndex = slice.chunkIndex,
                                            startMs = slice.startMs,
                                            endMs = slice.endMs,
                                            text = cleaned,
                                            words = globalWords,
                                        )
                                    }
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Throwable) {
                                // Keep live session alive even if a single utterance fails
                            } finally {
                                _state.update { st ->
                                    st.copy(
                                        isProcessingUtterance = false,
                                        partialDraft = st.partialDraft?.takeIf { it.chunkIndex > slice.chunkIndex },
                                    )
                                }
                            }
                        }

                        if (finalsClosed.get()) {
                            // Double check nothing arrived right before close
                            if (finalChannel.tryReceive().getOrNull() == null) break
                        }

                        // 2. Only when final queue is empty and not stopping, process latest conflated partial
                        if (!processedFinal && !stopRequested.get() && !finalsClosed.get()) {
                            val snap = partialChannel.tryReceive().getOrNull()
                            if (snap != null && snap.chunkIndex > highestClosedChunkIndex.get()) {
                                _state.update { it.copy(isUpdatingPartial = true) }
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
                                        if (cleaned.isNotEmpty() && snap.chunkIndex > highestClosedChunkIndex.get()) {
                                            _state.update { st ->
                                                st.copy(
                                                    partialDraft = LivePartialDraft(
                                                        chunkIndex = snap.chunkIndex,
                                                        startMs = snap.startMs,
                                                        endMs = snap.endMs,
                                                        text = cleaned,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Throwable) {
                                    // Non-fatal speculative partial failure
                                } finally {
                                    _state.update { it.copy(isUpdatingPartial = false) }
                                }
                                continue
                            }
                        } else if (processedFinal) {
                            continue
                        }

                        if (finalsClosed.get()) break
                        val sig = workSignal.receiveCatching()
                        if (sig.isClosed && finalsClosed.get()) {
                            // Drain any last final before exiting
                            if (finalChannel.tryReceive().getOrNull() == null) break
                        }
                    }
                }
            }

            try {
                audioRecord = createAudioRecord()
                wavWriter = WavWriter(outputWavFile, sampleRate = SAMPLE_RATE, channels = 1, bitsPerSample = 16)
                val detector = OnlineUtteranceDetector(sampleRate = SAMPLE_RATE, frameMs = FRAME_MS)

                val rec = audioRecord
                audioRouteHandle = audioInputRouter?.applyRoute(rec, preferredAudioInput)
                rec.startRecording()

                val frameBuf = ShortArray(FRAME_SAMPLES)
                var framesSincePatch = 0
                var framesSinceUi = 0
                var lastNotifSec = -1L

                while (isActive && !stopRequested.get()) {
                    if (paused.get()) {
                        detector.flushRemaining()?.let { slice ->
                            enqueueFinal(slice)
                        }
                        delay(60)
                        continue
                    }

                    val read = rec.read(frameBuf, 0, FRAME_SAMPLES)
                    if (read <= 0) {
                        delay(10)
                        continue
                    }

                    wavWriter.writeSamples(frameBuf, read)
                    framesSincePatch++
                    if (framesSincePatch >= PATCH_EVERY_FRAMES) {
                        framesSincePatch = 0
                        wavWriter.patchHeaderSizes()
                        val cur = repository.getById(transcriptionId)
                        if (cur != null) {
                            repository.update(cur.copy(durationMs = wavWriter.durationMs))
                        }
                    }

                    val rmsDb = OnlineUtteranceDetector.computeRmsDb(
                        if (read == FRAME_SAMPLES) frameBuf else frameBuf.copyOf(read),
                    )
                    framesSinceUi++
                    if (framesSinceUi >= 2) {
                        framesSinceUi = 0
                        val bar = OnlineUtteranceDetector.rmsDbToBarHeight(rmsDb)
                        val elapsed = wavWriter.durationMs
                        _state.update { st ->
                            val nextBars = (st.waveformBars.drop(1) + bar)
                            st.copy(elapsedMs = elapsed, waveformBars = nextBars)
                        }
                        val sec = elapsed / 1000L
                        if (sec != lastNotifSec && !stopRequested.get() && !paused.get()) {
                            lastNotifSec = sec
                            val mm = sec / 60
                            val ss = sec % 60
                            onNotificationUpdate(String.format(Locale.US, "%02d:%02d · Transcrição local ativa", mm, ss))
                        }
                    }

                    val closedSlice = detector.pushFrame(frameBuf, read)
                    if (closedSlice != null) {
                        enqueueFinal(closedSlice)
                    } else if (!paused.get() && !stopRequested.get()) {
                        detector.pollPartialSnapshot()?.let { snap ->
                            partialChannel.trySend(snap)
                            workSignal.trySend(Unit)
                        }
                    }
                }

                // Stopping: stop mic, flush trailing speech, close WAV, drain final ASR queue
                _state.update { it.copy(isPaused = false, isStopping = true) }
                onNotificationUpdate("Transcrevendo último trecho...")
                runCatching { rec.stop() }
                detector.flushRemaining()?.let { slice ->
                    enqueueFinal(slice)
                }
                finalsClosed.set(true)
                finalChannel.close()
                partialChannel.close()
                workSignal.trySend(Unit)
                workSignal.close()

                val finalDurationMs = wavWriter.durationMs
                wavWriter.close()
                wavWriter = null

                consumerJob.join()

                val currentEntity = repository.getById(transcriptionId)
                if (currentEntity != null) {
                    val finalAudioPath = if (keepAudioFiles) {
                        outputWavFile.absolutePath
                    } else {
                        runCatching { outputWavFile.delete() }
                        null
                    }
                    val rtf = if (finalDurationMs > 0L && totalAsrWallMs > 0L) {
                        totalAsrWallMs.toDouble() / finalDurationMs.toDouble()
                    } else {
                        null
                    }
                    repository.update(
                        currentEntity.copy(
                            status = TranscriptionStatus.DONE,
                            audioPath = finalAudioPath,
                            durationMs = finalDurationMs,
                            rtf = rtf,
                            errorMessage = null,
                        ),
                    )
                    completedOk = true
                    finalTitle = currentEntity.title
                    finalDurationForCallback = finalDurationMs
                }
            } catch (t: Throwable) {
                finalsClosed.set(true)
                finalChannel.close()
                partialChannel.close()
                workSignal.close()
                runCatching { consumerJob.cancel() }
                runCatching { wavWriter?.close() }
                val cur = repository.getById(transcriptionId)
                if (cur != null) {
                    repository.update(
                        cur.copy(
                            status = TranscriptionStatus.FAILED,
                            errorMessage = t.message ?: "Erro na gravação ao vivo",
                        ),
                    )
                }
                _state.update { it.copy(errorMessage = t.message) }
            } finally {
                runCatching { audioRouteHandle?.close() }
                runCatching { audioRecord?.release() }
                runCatching { wavWriter?.close() }
                _state.value = LiveRecordingState()
                sessionActive.set(false)
                val result = LiveFinishResult(
                    transcriptionId = transcriptionId,
                    completedOk = completedOk,
                    title = finalTitle,
                    durationMs = finalDurationForCallback,
                )
                withContext(Dispatchers.Main) {
                    onFinished(result)
                }
            }
        }
    }

    fun pause(): Boolean {
        if (!sessionActive.get() || stopRequested.get()) return false
        if (!paused.compareAndSet(false, true)) return false
        _state.update { if (it.isRecording && !it.isStopping) it.copy(isPaused = true) else it }
        return true
    }

    fun resume(): Boolean {
        if (!sessionActive.get() || stopRequested.get()) return false
        if (!paused.compareAndSet(true, false)) return false
        _state.update { if (it.isRecording && !it.isStopping) it.copy(isPaused = false) else it }
        return true
    }

    fun stop(): Boolean {
        if (!sessionActive.get()) return false
        if (!stopRequested.compareAndSet(false, true)) return false
        paused.set(false)
        _state.update { if (it.isRecording) it.copy(isPaused = false, isStopping = true) else it }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(FRAME_SAMPLES * 4)
        val bufferBytes = max(minBuf * 2, SAMPLE_RATE * 2) // >= 1 second ring buffer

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
            throw IllegalStateException("Não foi possível inicializar o microfone (AudioRecord).")
        }
        return fallback
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FRAME_MS = 20
        private const val FRAME_SAMPLES = (SAMPLE_RATE * FRAME_MS) / 1000 // 320
        private const val PATCH_EVERY_FRAMES = 250 // 5 seconds
    }
}
