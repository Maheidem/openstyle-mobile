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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class LiveRecordingState(
    val transcriptionId: String? = null,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isStopping: Boolean = false,
    val elapsedMs: Long = 0L,
    val waveformBars: List<Float> = List(WAVEFORM_BAR_COUNT) { 0.08f },
    val isProcessingUtterance: Boolean = false,
    val pendingUtterances: Int = 0,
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

/**
 * Pure-Kotlin online utterance detector used by [LiveRecorder].
 * - Adaptive exponential noise floor (frozen while speech gate is open).
 * - 300 ms pre-roll circular buffer so initial syllables are never clipped.
 * - Opens on floor + 9 dB; closes after 700 ms silence below floor + 6 dB (if voiced >= 250 ms),
 *   or force-flushes at 22 s max duration to keep Cohere 2.0 well within its 30 s / 512-token sweet spot.
 */
class OnlineUtteranceDetector(
    private val sampleRate: Int = 16_000,
    private val frameMs: Int = 20,
    private val preRollMs: Int = 300,
    private val openMarginDb: Double = 9.0,
    private val closeMarginDb: Double = 6.0,
    private val minVoicedMs: Int = 250,
    private val silenceHangoverMs: Int = 700,
    private val maxUtteranceMs: Int = 22_000,
) {
    private val frameSamples = (sampleRate * frameMs) / 1000
    private val preRollFrames = max(1, preRollMs / frameMs)

    private val preRollQueue = ArrayDeque<ShortArray>(preRollFrames + 1)
    private var preRollStartSample = 0L

    private var noiseFloorDb = -55.0
    private var inSpeech = false
    private var voicedMs = 0
    private var trailingSilenceMs = 0
    private var utteranceStartMs = 0L
    private var utteranceSamples = ArrayList<Short>(sampleRate * 8)
    private var nextChunkIndex = 0
    private var totalSamplesSeen = 0L

    fun pushFrame(samples: ShortArray, count: Int = samples.size): UtteranceSlice? {
        if (count <= 0) return null
        val frameCopy = if (count == samples.size) samples.copyOf() else samples.copyOfRange(0, count)
        val rmsDb = computeRmsDb(frameCopy)
        val frameStartSample = totalSamplesSeen
        totalSamplesSeen += count

        val openThresh = max(-52.0, noiseFloorDb + openMarginDb)
        val closeThresh = max(-55.0, noiseFloorDb + closeMarginDb)

        if (!inSpeech) {
            if (rmsDb >= openThresh) {
                inSpeech = true
                voicedMs = frameMs
                trailingSilenceMs = 0
                utteranceSamples.clear()
                utteranceStartMs = if (preRollQueue.isNotEmpty()) {
                    (preRollStartSample * 1000L) / sampleRate
                } else {
                    (frameStartSample * 1000L) / sampleRate
                }
                for (pre in preRollQueue) {
                    appendShorts(utteranceSamples, pre)
                }
                preRollQueue.clear()
                appendShorts(utteranceSamples, frameCopy)
            } else {
                // Adapt noise floor slowly toward ambient level while gate is closed
                val alpha = if (rmsDb < noiseFloorDb) 0.12 else 0.03
                noiseFloorDb = (noiseFloorDb * (1.0 - alpha) + rmsDb * alpha).coerceIn(-80.0, -28.0)

                if (preRollQueue.isEmpty()) {
                    preRollStartSample = frameStartSample
                }
                preRollQueue.addLast(frameCopy)
                while (preRollQueue.size > preRollFrames) {
                    val dropped = preRollQueue.removeFirst()
                    preRollStartSample += dropped.size
                }
            }
            return null
        }

        // Currently inside an open speech utterance
        appendShorts(utteranceSamples, frameCopy)
        if (rmsDb >= closeThresh) {
            voicedMs += frameMs
            trailingSilenceMs = 0
        } else {
            trailingSilenceMs += frameMs
        }

        val currentDurationMs = (utteranceSamples.size.toLong() * 1000L) / sampleRate
        val shouldCloseBySilence = trailingSilenceMs >= silenceHangoverMs
        val shouldCloseByCeiling = currentDurationMs >= maxUtteranceMs

        if (shouldCloseBySilence || shouldCloseByCeiling) {
            return emitCurrentUtterance(forceEmit = shouldCloseByCeiling)
        }
        return null
    }

    fun flushRemaining(): UtteranceSlice? {
        preRollQueue.clear()
        if (!inSpeech) return null
        return emitCurrentUtterance(forceEmit = false)
    }

    private fun emitCurrentUtterance(forceEmit: Boolean): UtteranceSlice? {
        val hadEnoughVoice = voicedMs >= minVoicedMs || forceEmit
        val sampleCount = utteranceSamples.size
        val startMs = utteranceStartMs
        val endMs = startMs + (sampleCount.toLong() * 1000L) / sampleRate

        inSpeech = false
        voicedMs = 0
        trailingSilenceMs = 0

        if (!hadEnoughVoice || sampleCount < frameSamples * 4) {
            utteranceSamples.clear()
            return null
        }

        val pcmFloat = FloatArray(sampleCount) { idx -> utteranceSamples[idx] / 32768f }
        utteranceSamples.clear()
        val slice = UtteranceSlice(
            chunkIndex = nextChunkIndex++,
            startMs = startMs,
            endMs = endMs,
            pcmFloat = pcmFloat,
        )
        return slice
    }

    private fun appendShorts(dst: ArrayList<Short>, src: ShortArray) {
        dst.ensureCapacity(dst.size + src.size)
        for (s in src) dst.add(s)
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
) {
    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private val paused = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)
    private var sessionJob: Job? = null

    fun isActive(): Boolean = sessionJob?.isActive == true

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
        onNotificationUpdate: (String) -> Unit,
        onFinished: (String) -> Unit,
    ) {
        if (sessionJob?.isActive == true) return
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
            val utteranceChannel = Channel<UtteranceSlice>(Channel.UNLIMITED)
            var wavWriter: WavWriter? = null
            var audioRecord: AudioRecord? = null
            var totalAsrWallMs = 0L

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

                    for (slice in utteranceChannel) {
                        _state.update {
                            it.copy(
                                isProcessingUtterance = true,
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
                                    language = language.takeIf { it.isNotBlank() && it != "auto" },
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
                            _state.update { it.copy(isProcessingUtterance = false) }
                        }
                    }
                }
            }

            try {
                audioRecord = createAudioRecord()
                wavWriter = WavWriter(outputWavFile, sampleRate = SAMPLE_RATE, channels = 1, bitsPerSample = 16)
                val detector = OnlineUtteranceDetector(sampleRate = SAMPLE_RATE, frameMs = FRAME_MS)

                val rec = audioRecord
                rec.startRecording()

                val frameBuf = ShortArray(FRAME_SAMPLES)
                var framesSincePatch = 0
                var framesSinceUi = 0
                var lastNotifSec = -1L

                while (isActive && !stopRequested.get()) {
                    if (paused.get()) {
                        detector.flushRemaining()?.let { slice ->
                            _state.update { it.copy(pendingUtterances = it.pendingUtterances + 1) }
                            utteranceChannel.trySend(slice)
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
                        if (sec != lastNotifSec) {
                            lastNotifSec = sec
                            val mm = sec / 60
                            val ss = sec % 60
                            onNotificationUpdate(String.format("Gravando ao vivo · %02d:%02d", mm, ss))
                        }
                    }

                    detector.pushFrame(frameBuf, read)?.let { slice ->
                        _state.update { it.copy(pendingUtterances = it.pendingUtterances + 1) }
                        utteranceChannel.trySend(slice)
                    }
                }

                // Stopping: stop mic, flush trailing speech, close WAV, drain ASR queue
                _state.update { it.copy(isStopping = true) }
                onNotificationUpdate("Finalizando último trecho...")
                runCatching { rec.stop() }
                detector.flushRemaining()?.let { slice ->
                    _state.update { it.copy(pendingUtterances = it.pendingUtterances + 1) }
                    utteranceChannel.trySend(slice)
                }
                utteranceChannel.close()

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
                }
            } catch (t: Throwable) {
                utteranceChannel.close()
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
                runCatching { audioRecord?.release() }
                runCatching { wavWriter?.close() }
                _state.value = LiveRecordingState()
                withContext(Dispatchers.Main) {
                    onFinished(transcriptionId)
                }
            }
        }
    }

    fun pause() {
        paused.set(true)
        _state.update { it.copy(isPaused = true) }
    }

    fun resume() {
        paused.set(false)
        _state.update { it.copy(isPaused = false) }
    }

    fun stop() {
        stopRequested.set(true)
        paused.set(false)
        _state.update { it.copy(isPaused = false, isStopping = true) }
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
