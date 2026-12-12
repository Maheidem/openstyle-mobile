package com.openstyle.mobile.asr

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class SegmenterOptions(
    val frameMs: Int = 20,
    val noiseFloorWindowMs: Int = 10_000,
    val minNoiseFloorDb: Double = -70.0,
    val openThresholdDb: Double = 9.0,
    val closeThresholdDb: Double = 6.0,
    val minSpeechMs: Int = 250,
    val hangoverMs: Int = 700,
    val padBeforeMs: Int = 300,
    val padAfterMs: Int = 400,
    val coalesceGapMs: Long = 2_000L,
    val maxSegmentMs: Long = 30_000L,
)

data class MergeTowardOptions(
    val targetMs: Long = 22_500L,
    val maxGapMs: Long = 4_000L,
    val maxSegmentMs: Long = 30_000L,
)

/**
 * Port of Openstyle desktop's meeting audio segmenter (`segmenter.ts` + `vad.ts`):
 * 1. Adaptive noise-floor energy gate with hysteresis.
 * 2. Pad, coalesce short pauses (< 2 s), and recursively force-split > 30 s at quietest middle frame.
 * 3. Greedily merge adjacent utterances toward ~22.5 s (WhisperX-style context sweet spot, <= 30 s cap).
 * 4. Annotate per-segment `voicedMs` evidence (+6 dB above channel noise floor; < 60 ms skipped).
 * 5. Attach clipped Silero VAD speech spans for the dual skip-or-send gate (Council r227).
 */
object AudioSegmenter {
    private const val NO_FLOOR_LEVEL_DB = -90.0
    const val SILENCE_GATE_DB = 6.0
    const val MIN_VOICED_MS = 60L

    internal data class GateResult(
        val openings: List<Pair<Int, Int>>,
        val channelFloorDb: Double,
    )

    internal fun gateFrames(rmsDb: DoubleArray, opts: SegmenterOptions = SegmenterOptions()): GateResult {
        if (rmsDb.isEmpty()) return GateResult(emptyList(), opts.minNoiseFloorDb)

        val hangoverFrames = max(1, ((opts.hangoverMs.toDouble() / opts.frameMs)).roundToLong().toInt())
        val minSpeechFrames = max(1, ((opts.minSpeechMs.toDouble() / opts.frameMs)).roundToLong().toInt())
        val windowFrames = max(1, ((opts.noiseFloorWindowMs.toDouble() / opts.frameMs)).roundToLong().toInt())

        val raw = mutableListOf<Pair<Int, Int>>()
        var open = false
        var start = 0
        var lastLoud = 0

        var acc = rmsDb[0]
        val dequeVal = ArrayDeque<Double>()
        val dequePos = ArrayDeque<Int>()
        var pos = 0
        var floor = max(opts.minNoiseFloorDb, acc)
        val closedLevels = mutableListOf<Double>()

        for (i in rmsDb.indices) {
            acc = 0.7 * acc + 0.3 * rmsDb[i]
            if (!open) {
                closedLevels.add(acc)
                while (dequeVal.isNotEmpty() && dequeVal.last() >= acc) {
                    dequeVal.removeLast()
                    dequePos.removeLast()
                }
                dequeVal.addLast(acc)
                dequePos.addLast(pos)
                pos++
                while (dequePos.isNotEmpty() && dequePos.first() <= pos - windowFrames) {
                    dequeVal.removeFirst()
                    dequePos.removeFirst()
                }
                floor = max(opts.minNoiseFloorDb, dequeVal.first())
            }

            val loud = rmsDb[i] > floor + opts.openThresholdDb
            val quiet = rmsDb[i] < floor + opts.closeThresholdDb
            if (!open) {
                if (loud) {
                    open = true
                    start = i
                    lastLoud = i
                }
            } else {
                if (!quiet) {
                    lastLoud = i
                } else if (i - lastLoud >= hangoverFrames) {
                    raw.add(start to (lastLoud + 1))
                    open = false
                }
            }
        }
        if (open) {
            raw.add(start to rmsDb.size)
        }

        val live = closedLevels.filter { it > NO_FLOOR_LEVEL_DB }.sorted()
        val channelFloor = if (live.isNotEmpty()) {
            live[live.size / 2]
        } else {
            floor
        }

        return GateResult(
            openings = raw.filter { (s, e) -> e - s >= minSpeechFrames },
            channelFloorDb = max(opts.minNoiseFloorDb, channelFloor),
        )
    }

    fun mergeWithGap(segments: List<AudioSegment>, gapMs: Long): List<AudioSegment> {
        val out = mutableListOf<AudioSegment>()
        for (seg in segments) {
            val last = out.lastOrNull()
            if (last != null && seg.startMs - last.endMs <= gapMs) {
                out[out.lastIndex] = last.copy(endMs = max(last.endMs, seg.endMs))
            } else {
                out.add(seg)
            }
        }
        return out
    }

    fun forceSplit(
        segments: List<AudioSegment>,
        rmsDb: DoubleArray,
        opts: SegmenterOptions = SegmenterOptions(),
    ): List<AudioSegment> {
        val out = mutableListOf<AudioSegment>()
        val stack = ArrayDeque(segments.reversed())
        while (stack.isNotEmpty()) {
            val seg = stack.removeLast()
            if (seg.endMs - seg.startMs <= opts.maxSegmentMs) {
                out.add(seg)
                continue
            }
            val startFrame = floor(seg.startMs.toDouble() / opts.frameMs).toInt().coerceIn(0, rmsDb.size)
            val endFrame = ceil(seg.endMs.toDouble() / opts.frameMs).toInt().coerceIn(startFrame, rmsDb.size)
            val span = endFrame - startFrame
            val lo = startFrame + floor(span * 0.25).toInt()
            val hi = startFrame + ceil(span * 0.75).toInt()

            var minIdx = lo
            for (i in lo until hi) {
                if (rmsDb[i] < rmsDb[minIdx]) minIdx = i
            }
            val splitMs = ((minIdx + 0.5) * opts.frameMs).roundToLong()
            if (splitMs <= seg.startMs || splitMs >= seg.endMs) {
                val mid = (seg.startMs + seg.endMs) / 2L
                stack.addLast(AudioSegment(startMs = mid, endMs = seg.endMs))
                stack.addLast(AudioSegment(startMs = seg.startMs, endMs = mid))
            } else {
                stack.addLast(AudioSegment(startMs = splitMs, endMs = seg.endMs))
                stack.addLast(AudioSegment(startMs = seg.startMs, endMs = splitMs))
            }
        }
        return out
    }

    fun mergeSegmentsToward(
        segments: List<AudioSegment>,
        opts: MergeTowardOptions = MergeTowardOptions(),
    ): List<AudioSegment> {
        if (segments.isEmpty()) return emptyList()
        val out = mutableListOf(segments.first())
        for (i in 1 until segments.size) {
            val last = out.last()
            val next = segments[i]
            val gap = next.startMs - last.endMs
            val merged = next.endMs - last.startMs
            if (gap <= opts.maxGapMs &&
                merged <= opts.maxSegmentMs &&
                last.durationMs < opts.targetMs
            ) {
                out[out.lastIndex] = last.copy(endMs = next.endMs)
            } else {
                out.add(next)
            }
        }
        return out
    }

    fun chunkVoicedMs(
        rmsDb: DoubleArray,
        frameMs: Int,
        startMs: Long,
        endMs: Long,
        floorDb: Double,
        gateDb: Double = SILENCE_GATE_DB,
    ): Long {
        if (rmsDb.isEmpty()) return 0L
        val first = max(0, floor(startMs.toDouble() / frameMs).toInt())
        val last = min(rmsDb.size, ceil(endMs.toDouble() / frameMs).toInt())
        val gate = floorDb + gateDb
        var voiced = 0L
        for (f in first until last) {
            if (rmsDb[f] > gate) voiced += frameMs
        }
        return voiced
    }

    fun annotateSpeechEvidence(
        rmsDb: DoubleArray,
        segments: List<AudioSegment>,
        floorDb: Double,
        opts: SegmenterOptions = SegmenterOptions(),
    ): List<AudioSegment> = segments.map { seg ->
        seg.copy(
            voicedMs = chunkVoicedMs(
                rmsDb = rmsDb,
                frameMs = opts.frameMs,
                startMs = seg.startMs,
                endMs = seg.endMs,
                floorDb = floorDb,
            ),
        )
    }

    fun attachSpeechSpans(
        segments: List<AudioSegment>,
        spans: List<SpeechSpan>?,
    ): List<AudioSegment> {
        if (spans == null) return segments
        return segments.map { seg ->
            val overlapping = spans
                .filter { it.endMs > seg.startMs && it.startMs < seg.endMs }
                .map {
                    SpeechSpan(
                        startMs = max(it.startMs, seg.startMs),
                        endMs = min(it.endMs, seg.endMs),
                    )
                }
            seg.copy(speechSpans = overlapping)
        }
    }

    fun segmentFromRmsDb(
        rmsDb: DoubleArray,
        totalDurationMs: Long,
        opts: SegmenterOptions = SegmenterOptions(),
        mergeOpts: MergeTowardOptions = MergeTowardOptions(maxSegmentMs = opts.maxSegmentMs),
    ): List<AudioSegment> {
        if (rmsDb.isEmpty() || totalDurationMs <= 0L) return emptyList()
        val gate = gateFrames(rmsDb, opts)
        if (gate.openings.isEmpty()) return emptyList()

        val initial = gate.openings.map { (s, e) ->
            AudioSegment(
                startMs = max(0L, (s.toLong() * opts.frameMs) - opts.padBeforeMs),
                endMs = min(totalDurationMs, (e.toLong() * opts.frameMs) + opts.padAfterMs),
            )
        }
        val paddedMerged = mergeWithGap(initial, 0L)
        val coalesced = mergeWithGap(paddedMerged, opts.coalesceGapMs)
        val split = forceSplit(coalesced, rmsDb, opts)
        val mergedToward = mergeSegmentsToward(split, mergeOpts)
        return annotateSpeechEvidence(rmsDb, mergedToward, gate.channelFloorDb, opts)
    }

    /**
     * Fallback segmentation built from Silero VAD spans when the adaptive energy gate
     * finds zero openings (for example, a short studio clip with no initial quiet floor).
     */
    fun segmentsFromVadFallback(
        spans: List<SpeechSpan>,
        rmsDb: DoubleArray,
        totalDurationMs: Long,
        opts: SegmenterOptions = SegmenterOptions(),
        mergeOpts: MergeTowardOptions = MergeTowardOptions(maxSegmentMs = opts.maxSegmentMs),
    ): List<AudioSegment> {
        if (spans.isEmpty()) return emptyList()
        val padded = spans.map { s ->
            AudioSegment(
                startMs = max(0L, s.startMs - opts.padBeforeMs),
                endMs = min(totalDurationMs, s.endMs + opts.padAfterMs),
            )
        }
        val merged = mergeWithGap(padded, opts.coalesceGapMs)
        val split = forceSplit(merged, rmsDb, opts)
        val combined = mergeSegmentsToward(split, mergeOpts)
        val floorDb = gateFrames(rmsDb, opts).channelFloorDb
        return attachSpeechSpans(
            annotateSpeechEvidence(rmsDb, combined, floorDb, opts),
            spans,
        )
    }
}
