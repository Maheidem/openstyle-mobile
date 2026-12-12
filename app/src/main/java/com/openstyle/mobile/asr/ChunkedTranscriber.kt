package com.openstyle.mobile.asr

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.math.min

/**
 * End-to-end streaming audio transcription pipeline implementing Openstyle desktop's
 * chunking and pre-ASR filtering lessons:
 * - Never feed > 30 s or full 60-min audio in one pass (avoids Cohere 512-token cap & repetition loops).
 * - Energy-gate + merge toward ~22.5 s so the model has phrase context.
 * - Silero VAD acts purely as a skip-or-send gate (Council r227): send FULL [startMs, endMs) audio
 *   when speech spans exist, never scissor-cut raw Silero spans.
 * - Offset word timestamps back to the global recording timeline.
 */
object ChunkedTranscriber {
    private const val VAD_WINDOW_MS = 300_000L // 5 min per Silero VAD slice (~19 MB float max)
    private const val LOOP_MAX_UNIT_WORDS = 3
    private const val LOOP_MAX_REPEATS = 8

    suspend fun transcribeWav(
        engine: TranscribeEngine,
        modelFile: File,
        vadFile: File?,
        audioFile: File,
        language: String,
        cleanStyle: Boolean,
        wordTimestamps: Boolean,
        vadGateEnabled: Boolean,
        threads: Int,
        onProgress: ((String) -> Unit)? = null,
        onSegmentsPlanned: (suspend (totalSegments: Int, durationMs: Long) -> Unit)? = null,
        onChunkCompleted: (suspend (chunk: ChunkTranscript, completedChunks: Int, totalChunks: Int, accumulatedText: String) -> Unit)? = null,
    ): TranscriptionSummary {
        val totalStartNs = System.nanoTime()
        currentCoroutineContext().ensureActive()

        onProgress?.invoke("Carregando ${modelFile.name}...")
        val (modelInfo, loadWallMs) = engine.ensureAsrLoaded(modelFile, threads)
        currentCoroutineContext().ensureActive()

        onProgress?.invoke("Analisando áudio...")
        val segStartNs = System.nanoTime()
        val wavInfo = WavReader.parseHeader(audioFile)
        val durationMs = wavInfo.durationMs
        val rmsDb = WavReader.computeFrameRmsDb(audioFile, wavInfo)

        var segments = AudioSegmenter.segmentFromRmsDb(rmsDb, durationMs)

        val vadSpans = if (vadGateEnabled && vadFile != null && vadFile.exists()) {
            onProgress?.invoke("Executando Silero VAD v6.2...")
            engine.ensureVadLoaded(vadFile, nThreads = 1)
            detectSpeechSpansWindowed(engine, audioFile, wavInfo)
        } else {
            null
        }

        if (segments.isEmpty() && !vadSpans.isNullOrEmpty()) {
            // Short clipped audio without an initial silence window can keep the adaptive
            // noise floor high; fall back to Silero VAD spans merged under the same 30 s cap.
            segments = AudioSegmenter.segmentsFromVadFallback(vadSpans, rmsDb, durationMs)
        } else if (vadSpans != null) {
            segments = AudioSegmenter.attachSpeechSpans(segments, vadSpans)
        }
        val segmentationWallMs = (System.nanoTime() - segStartNs) / 1_000_000L
        onSegmentsPlanned?.invoke(segments.size, durationMs)

        val txStartNs = System.nanoTime()
        val chunkResults = ArrayList<ChunkTranscript>(segments.size)
        val allWords = ArrayList<WordTimestamp>()
        val joinedTexts = ArrayList<String>()

        var vadSkipped = 0
        var silenceSkipped = 0
        var emptyOutputs = 0
        var transcribedCount = 0

        for ((idx, seg) in segments.withIndex()) {
            currentCoroutineContext().ensureActive()
            val spans = seg.speechSpans
            if (spans != null && spans.isEmpty()) {
                vadSkipped++
                val skippedChunk = ChunkTranscript(
                    index = idx,
                    startMs = seg.startMs,
                    endMs = seg.endMs,
                    status = ChunkStatus.EMPTY,
                    text = "",
                    words = emptyList(),
                    skippedReason = "vad_no_speech",
                )
                chunkResults.add(skippedChunk)
                onChunkCompleted?.invoke(skippedChunk, idx + 1, segments.size, joinedTexts.joinToString("\n\n"))
                continue
            }

            if (seg.voicedMs != null && seg.voicedMs < AudioSegmenter.MIN_VOICED_MS) {
                silenceSkipped++
                val skippedChunk = ChunkTranscript(
                    index = idx,
                    startMs = seg.startMs,
                    endMs = seg.endMs,
                    status = ChunkStatus.EMPTY,
                    text = "",
                    words = emptyList(),
                    skippedReason = "low_voiced_ms(${seg.voicedMs})",
                )
                chunkResults.add(skippedChunk)
                onChunkCompleted?.invoke(skippedChunk, idx + 1, segments.size, joinedTexts.joinToString("\n\n"))
                continue
            }

            onProgress?.invoke("Transcrevendo trecho ${idx + 1} de ${segments.size}...")
            val pcm = WavReader.readSliceAsFloat(audioFile, wavInfo, seg.startMs, seg.endMs)
            if (pcm.size < 320) {
                chunkResults.add(
                    ChunkTranscript(
                        index = idx,
                        startMs = seg.startMs,
                        endMs = seg.endMs,
                        status = ChunkStatus.EMPTY,
                        text = "",
                        words = emptyList(),
                        skippedReason = "too_short_samples(${pcm.size})",
                    ),
                )
                continue
            }

            val chunkT0 = System.nanoTime()
            val res = engine.transcribe(
                pcm = pcm,
                language = language.takeIf { it.isNotBlank() && it != "auto" },
                cleanStyle = cleanStyle,
                wordTimestamps = wordTimestamps,
            )
            val chunkWallMs = (System.nanoTime() - chunkT0) / 1_000_000L
            transcribedCount++

            val cleanedText = collapseLoopRepeats(res.text.trim())
            if (cleanedText.isEmpty()) {
                emptyOutputs++
                chunkResults.add(
                    ChunkTranscript(
                        index = idx,
                        startMs = seg.startMs,
                        endMs = seg.endMs,
                        status = ChunkStatus.EMPTY,
                        text = "",
                        words = emptyList(),
                        melMs = res.melMs,
                        encodeMs = res.encodeMs,
                        decodeMs = res.decodeMs,
                        wallMs = chunkWallMs,
                        truncated = res.truncated,
                        skippedReason = "empty_asr_output",
                    ),
                )
                continue
            }

            val globalWords = res.words.mapNotNull { w ->
                val wordText = w.text.trim()
                if (wordText.isEmpty()) {
                    null
                } else {
                    val absStart = (seg.startMs + w.t0Ms).coerceIn(seg.startMs, seg.endMs)
                    val absEnd = (seg.startMs + w.t1Ms).coerceIn(absStart, seg.endMs)
                    WordTimestamp(absStart, absEnd, wordText)
                }
            }
            allWords.addAll(globalWords)
            joinedTexts.add(cleanedText)

            val okChunk = ChunkTranscript(
                index = idx,
                startMs = seg.startMs,
                endMs = seg.endMs,
                status = ChunkStatus.OK,
                text = cleanedText,
                words = globalWords,
                melMs = res.melMs,
                encodeMs = res.encodeMs,
                decodeMs = res.decodeMs,
                wallMs = chunkWallMs,
                truncated = res.truncated,
            )
            chunkResults.add(okChunk)
            onChunkCompleted?.invoke(okChunk, idx + 1, segments.size, joinedTexts.joinToString("\n\n"))
        }

        val transcriptionWallMs = (System.nanoTime() - txStartNs) / 1_000_000L
        val totalWallMs = (System.nanoTime() - totalStartNs) / 1_000_000L
        val rtf = if (durationMs > 0L) transcriptionWallMs.toDouble() / durationMs.toDouble() else 0.0

        return TranscriptionSummary(
            modelFileName = modelFile.name,
            modelInfo = modelInfo,
            audioFileName = audioFile.name,
            audioDurationMs = durationMs,
            language = language,
            cleanStyle = cleanStyle,
            wordTimestampsEnabled = wordTimestamps,
            vadGateEnabled = vadGateEnabled && vadFile != null && vadFile.exists(),
            threads = threads,
            modelLoadWallMs = loadWallMs,
            segmentationWallMs = segmentationWallMs,
            transcriptionWallMs = transcriptionWallMs,
            totalWallMs = totalWallMs,
            rtf = rtf,
            totalSegments = segments.size,
            transcribedSegments = transcribedCount,
            vadSkippedSegments = vadSkipped,
            silenceSkippedSegments = silenceSkipped,
            emptyOutputSegments = emptyOutputs,
            chunks = chunkResults,
            fullText = joinedTexts.joinToString(" "),
            words = allWords,
        )
    }

    private suspend fun detectSpeechSpansWindowed(
        engine: TranscribeEngine,
        audioFile: File,
        wavInfo: WavInfo,
    ): List<SpeechSpan> {
        val totalMs = wavInfo.durationMs
        if (totalMs <= 0L) return emptyList()
        val spans = mutableListOf<SpeechSpan>()
        var offsetMs = 0L
        while (offsetMs < totalMs) {
            currentCoroutineContext().ensureActive()
            val endMs = min(totalMs, offsetMs + VAD_WINDOW_MS)
            val slice = WavReader.readSliceAsFloat(audioFile, wavInfo, offsetMs, endMs)
            if (slice.isNotEmpty()) {
                val winSpans = engine.runVad(slice)
                for (s in winSpans) {
                    spans.add(
                        SpeechSpan(
                            startMs = offsetMs + s.startMs,
                            endMs = min(endMs, offsetMs + s.endMs),
                        ),
                    )
                }
            }
            offsetMs = endMs
        }
        return spans
    }

    /**
     * Port of Openstyle desktop's decoder-loop guard (`merge.ts`):
     * collapses any 1..3-word unit repeated > 8 consecutive times down to 1 copy.
     */
    internal fun collapseLoopRepeats(text: String): String {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size <= LOOP_MAX_REPEATS) return text

        val normalized = words.map { w -> w.lowercase().trim { !it.isLetterOrDigit() } }
        val out = ArrayList<String>(words.size)
        var i = 0
        while (i < words.size) {
            var collapsed = false
            for (unitLen in 1..LOOP_MAX_UNIT_WORDS) {
                if (i + unitLen * (LOOP_MAX_REPEATS + 1) > words.size) continue
                var count = 1
                while (i + (count + 1) * unitLen <= words.size) {
                    var match = true
                    for (k in 0 until unitLen) {
                        if (normalized[i + k] != normalized[i + count * unitLen + k] ||
                            normalized[i + k].isEmpty()
                        ) {
                            match = false
                            break
                        }
                    }
                    if (!match) break
                    count++
                }
                if (count > LOOP_MAX_REPEATS) {
                    for (k in 0 until unitLen) {
                        out.add(words[i + k])
                    }
                    i += count * unitLen
                    collapsed = true
                    break
                }
            }
            if (!collapsed) {
                out.add(words[i])
                i++
            }
        }
        return out.joinToString(" ")
    }
}
