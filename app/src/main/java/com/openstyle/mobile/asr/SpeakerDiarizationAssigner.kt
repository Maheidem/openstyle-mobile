package com.openstyle.mobile.asr

import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.WordTimestampCodec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DiarizationAssignmentResult(
    val segments: List<TranscriptSegmentEntity>,
    val speakerIds: List<Int>,
) {
    val speakerCount: Int
        get() = speakerIds.size
}

/**
 * Pure-Kotlin post-ASR speaker attribution and segment partitioning engine.
 *
 * Strictly follows Openstyle Audio KB laws `L021` & `L022`:
 * - Never slices audio pre-ASR; assigns speakers post-ASR using Cohere 2.0's native 10 ms word
 *   timestamps overlapped against `Nemotron-3-Diarization` speaker turns.
 * - Preserves 100% of original punctuation and casing by mapping contiguous speaker word runs back
 *   onto `segment.text` character spans (never reconstructs prose from bare stripped word tokens).
 * - Preserves short responses ("Sim.", "OK.") without discarding turns (`L017`), while smoothing
 *   brief single-word mid-clause flicker artifacts.
 */
object SpeakerDiarizationAssigner {
    private const val NEAREST_TURN_MAX_GAP_MS = 800L
    private const val FLICKER_MAX_DURATION_MS = 450L
    private const val NATURAL_PAUSE_MS = 350L

    fun assign(
        segments: List<TranscriptSegmentEntity>,
        turns: List<SpeakerTurn>,
    ): DiarizationAssignmentResult {
        if (segments.isEmpty() || turns.isEmpty()) {
            return DiarizationAssignmentResult(
                segments = segments,
                speakerIds = segments.mapNotNull { it.speakerId }.distinct().sorted(),
            )
        }

        val sortedTurns = turns
            .filter { it.endMs > it.startMs && it.speakerId > 0 }
            .sortedWith(compareBy<SpeakerTurn> { it.startMs }.thenBy { it.endMs })
        if (sortedTurns.isEmpty()) {
            return DiarizationAssignmentResult(segments = segments, speakerIds = emptyList())
        }

        val output = ArrayList<TranscriptSegmentEntity>(segments.size + 4)
        var nextChunkIndex = 0

        for (seg in segments) {
            val words = WordTimestampCodec.decode(seg.wordsJson)
            if (seg.isEdited || words.size < 2) {
                val spk = dominantSpeakerForInterval(seg.startMs, seg.endMs, sortedTurns)
                output.add(
                    seg.copy(
                        id = 0L,
                        chunkIndex = nextChunkIndex++,
                        speakerId = spk,
                    ),
                )
                continue
            }

            // 1. Assign raw speaker per word
            val rawWordSpeakers = IntArray(words.size)
            var lastKnownSpeaker = 0
            for (i in words.indices) {
                val w = words[i]
                val spk = dominantSpeakerForInterval(w.t0Ms, w.t1Ms, sortedTurns)
                    ?: lastKnownSpeaker.takeIf { it > 0 }
                    ?: dominantSpeakerForInterval(seg.startMs, seg.endMs, sortedTurns)
                    ?: 0
                rawWordSpeakers[i] = spk
                if (spk > 0) lastKnownSpeaker = spk
            }

            // Backfill any leading 0s from first non-zero word
            val firstNonZero = rawWordSpeakers.firstOrNull { it > 0 } ?: 0
            if (firstNonZero == 0) {
                output.add(seg.copy(id = 0L, chunkIndex = nextChunkIndex++, speakerId = null))
                continue
            }
            for (i in rawWordSpeakers.indices) {
                if (rawWordSpeakers[i] == 0) rawWordSpeakers[i] = firstNonZero
            }

            // 2. Smooth 1-word mid-sentence flicker (A, B, A) unless punctuated or separated by pause
            val smoothed = smoothSingleWordFlicker(words, rawWordSpeakers)

            // 3. Collect contiguous runs
            val runs = buildWordRuns(smoothed)
            if (runs.size <= 1) {
                output.add(
                    seg.copy(
                        id = 0L,
                        chunkIndex = nextChunkIndex++,
                        speakerId = runs.first().speakerId,
                    ),
                )
                continue
            }

            // 4. Map runs back onto seg.text preserving 100% punctuation & casing (KB L022)
            val textSlices = sliceSegmentTextByRuns(seg.text, words, runs)
            if (textSlices == null) {
                // Alignment fallback: keep entire segment intact under its dominant speaker
                val dom = dominantSpeakerForInterval(seg.startMs, seg.endMs, sortedTurns) ?: firstNonZero
                output.add(
                    seg.copy(
                        id = 0L,
                        chunkIndex = nextChunkIndex++,
                        speakerId = dom,
                    ),
                )
                continue
            }

            for (rIdx in runs.indices) {
                val run = runs[rIdx]
                val sliceText = textSlices[rIdx].trim()
                if (sliceText.isEmpty()) continue
                val runWords = words.subList(run.startWordIdx, run.endWordIdxExclusive)
                val sliceStart = if (rIdx == 0) min(seg.startMs, runWords.first().t0Ms) else runWords.first().t0Ms
                val sliceEnd = if (rIdx == runs.lastIndex) max(seg.endMs, runWords.last().t1Ms) else runWords.last().t1Ms
                output.add(
                    seg.copy(
                        id = 0L,
                        chunkIndex = nextChunkIndex++,
                        startMs = sliceStart,
                        endMs = max(sliceStart + 10L, sliceEnd),
                        text = sliceText,
                        wordsJson = WordTimestampCodec.encode(runWords),
                        speakerId = run.speakerId,
                    ),
                )
            }
        }

        // Renumber speakers in order of appearance (1..N) for clean, gap-free UI labels
        val remap = LinkedHashMap<Int, Int>()
        var nextId = 1
        val normalized = output.map { seg ->
            val rawId = seg.speakerId
            if (rawId != null && rawId > 0) {
                val mapped = remap.getOrPut(rawId) { nextId++ }
                seg.copy(speakerId = mapped)
            } else {
                seg
            }
        }

        return DiarizationAssignmentResult(
            segments = normalized,
            speakerIds = normalized.mapNotNull { it.speakerId }.distinct().sorted(),
        )
    }

    internal fun dominantSpeakerForInterval(
        startMs: Long,
        endMs: Long,
        sortedTurns: List<SpeakerTurn>,
    ): Int? {
        val safeEnd = max(endMs, startMs + 10L)
        val overlapBySpeaker = LinkedHashMap<Int, Long>()
        for (turn in sortedTurns) {
            if (turn.endMs <= startMs) continue
            if (turn.startMs >= safeEnd) break
            val ovStart = max(startMs, turn.startMs)
            val ovEnd = min(safeEnd, turn.endMs)
            if (ovEnd > ovStart) {
                overlapBySpeaker[turn.speakerId] = (overlapBySpeaker[turn.speakerId] ?: 0L) + (ovEnd - ovStart)
            }
        }
        if (overlapBySpeaker.isNotEmpty()) {
            return overlapBySpeaker.entries.maxByOrNull { it.value }?.key
        }

        // Fallback: nearest turn to interval midpoint within NEAREST_TURN_MAX_GAP_MS
        val mid = (startMs + safeEnd) / 2L
        var bestSpeaker: Int? = null
        var bestDist = Long.MAX_VALUE
        for (turn in sortedTurns) {
            val dist = when {
                mid < turn.startMs -> turn.startMs - mid
                mid > turn.endMs -> mid - turn.endMs
                else -> 0L
            }
            if (dist < bestDist) {
                bestDist = dist
                bestSpeaker = turn.speakerId
            }
            if (turn.startMs > mid && dist > bestDist) break
        }
        return if (bestDist <= NEAREST_TURN_MAX_GAP_MS) bestSpeaker else null
    }

    private data class WordRun(
        val speakerId: Int,
        val startWordIdx: Int,
        val endWordIdxExclusive: Int,
    )

    private fun smoothSingleWordFlicker(
        words: List<WordTimestamp>,
        speakers: IntArray,
    ): IntArray {
        val out = speakers.copyOf()
        for (i in 1 until out.size - 1) {
            val prev = out[i - 1]
            val cur = out[i]
            val next = out[i + 1]
            if (cur != prev && prev == next) {
                val w = words[i]
                val prevW = words[i - 1]
                val nextW = words[i + 1]
                val dur = (w.t1Ms - w.t0Ms).coerceAtLeast(0L)
                val gapBefore = (w.t0Ms - prevW.t1Ms).coerceAtLeast(0L)
                val gapAfter = (nextW.t0Ms - w.t1Ms).coerceAtLeast(0L)
                val prevHasTerminalPunct = hasTerminalPunct(prevW.text)
                val curHasTerminalPunct = hasTerminalPunct(w.text)
                val isLikelyShortBackchannel =
                    (gapBefore >= NATURAL_PAUSE_MS || prevHasTerminalPunct) &&
                        (gapAfter >= NATURAL_PAUSE_MS || curHasTerminalPunct)
                if (dur <= FLICKER_MAX_DURATION_MS && !isLikelyShortBackchannel) {
                    out[i] = prev
                }
            }
        }
        return out
    }

    private fun hasTerminalPunct(token: String): Boolean {
        val t = token.trimEnd()
        if (t.isEmpty()) return false
        val last = t.last()
        return last == '.' || last == '?' || last == '!' || last == '…'
    }

    private fun buildWordRuns(speakers: IntArray): List<WordRun> {
        if (speakers.isEmpty()) return emptyList()
        val runs = ArrayList<WordRun>()
        var start = 0
        var cur = speakers[0]
        for (i in 1 until speakers.size) {
            if (speakers[i] != cur) {
                runs.add(WordRun(cur, start, i))
                start = i
                cur = speakers[i]
            }
        }
        runs.add(WordRun(cur, start, speakers.size))
        return runs
    }

    /**
     * Maps word-level runs onto exact character slices of [text] so every punctuation mark,
     * quote, and capitalization in [text] is preserved verbatim (`L022`).
     */
    private fun sliceSegmentTextByRuns(
        text: String,
        words: List<WordTimestamp>,
        runs: List<WordRun>,
    ): List<String>? {
        val wordCharEnds = IntArray(words.size)
        var cursor = 0
        for (i in words.indices) {
            val rawWord = words[i].text.trim()
            if (rawWord.isEmpty()) {
                wordCharEnds[i] = cursor
                continue
            }
            val found = findWordInText(text, rawWord, cursor)
                ?: findWordInText(text, stripEdgePunct(rawWord), cursor)
                ?: return null
            var endPos = found.second
            // Attach trailing punctuation (.,?!;:)"'»]) to the word that owns it
            while (endPos < text.length && isTrailingPunct(text[endPos])) {
                endPos++
            }
            wordCharEnds[i] = endPos
            cursor = endPos
        }

        val slices = ArrayList<String>(runs.size)
        var sliceStartChar = 0
        for (rIdx in runs.indices) {
            val run = runs[rIdx]
            val sliceEndChar = if (rIdx == runs.lastIndex) {
                text.length
            } else {
                wordCharEnds[run.endWordIdxExclusive - 1].coerceIn(sliceStartChar, text.length)
            }
            slices.add(text.substring(sliceStartChar, sliceEndChar).trim())
            sliceStartChar = sliceEndChar
            while (sliceStartChar < text.length && text[sliceStartChar].isWhitespace()) {
                sliceStartChar++
            }
        }
        return slices
    }

    private fun findWordInText(text: String, needle: String, startAt: Int): Pair<Int, Int>? {
        if (needle.isEmpty()) return null
        val idx = text.indexOf(needle, startIndex = startAt, ignoreCase = true)
        if (idx >= 0 && idx - startAt <= 40) {
            return idx to (idx + needle.length)
        }
        return null
    }

    private fun stripEdgePunct(token: String): String =
        token.trim { !it.isLetterOrDigit() }

    private fun isTrailingPunct(ch: Char): Boolean =
        ch == '.' || ch == ',' || ch == '?' || ch == '!' || ch == ';' || ch == ':' ||
            ch == '…' || ch == ')' || ch == ']' || ch == '"' || ch == '\'' || ch == '”' || ch == '»'
}
