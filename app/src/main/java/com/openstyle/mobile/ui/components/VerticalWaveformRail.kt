package com.openstyle.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

internal val BAR_PITCH_DP = 5.dp
internal val BAR_HEIGHT_DP = 2.5.dp
internal val MIN_BAR_WIDTH_DP = 3.dp
internal val MAX_BAR_WIDTH_DP = 24.dp
internal val PLAYHEAD_HEIGHT_DP = 2.dp
internal val PLAYHEAD_WIDTH_DP = 28.dp
internal val EDGE_HAIRLINE_UNPLAYED_DP = 1.5.dp
internal val EDGE_HAIRLINE_PLAYED_DP = 2.dp

/**
 * Resamples normalized waveform [peaks] (values in 0f..1f) into exactly [barCount] bars.
 *
 * - Downsampling (`peaks.size > barCount`): preserves prominent speech transients via per-bucket max pooling.
 * - Upsampling (`peaks.size < barCount`): linearly interpolates across adjacent peaks so bars stay smooth.
 * - Empty input or non-positive [barCount]: returns an empty [FloatArray] (triggers graceful rail fallback).
 */
fun resampleForBarCount(peaks: FloatArray, barCount: Int): FloatArray {
    if (peaks.isEmpty() || barCount <= 0) return FloatArray(0)
    if (barCount == 1) {
        var maxPeak = 0f
        for (p in peaks) {
            val clamped = p.coerceIn(0f, 1f)
            if (clamped > maxPeak) maxPeak = clamped
        }
        return floatArrayOf(maxPeak)
    }
    if (peaks.size == barCount) {
        return FloatArray(barCount) { i -> peaks[i].coerceIn(0f, 1f) }
    }
    if (peaks.size == 1) {
        val single = peaks[0].coerceIn(0f, 1f)
        return FloatArray(barCount) { single }
    }

    val out = FloatArray(barCount)
    if (peaks.size > barCount) {
        for (i in 0 until barCount) {
            val startIdx = (i * peaks.size) / barCount
            val endIdxExclusive = (((i + 1) * peaks.size) / barCount)
                .coerceAtLeast(startIdx + 1)
                .coerceAtMost(peaks.size)
            var bucketMax = 0f
            for (j in startIdx until endIdxExclusive) {
                val value = peaks[j].coerceIn(0f, 1f)
                if (value > bucketMax) bucketMax = value
            }
            out[i] = bucketMax
        }
    } else {
        val lastSrc = (peaks.size - 1).toFloat()
        val lastDst = (barCount - 1).toFloat()
        for (i in 0 until barCount) {
            val srcPos = (i / lastDst) * lastSrc
            val lo = floor(srcPos).toInt().coerceIn(0, peaks.lastIndex)
            val hi = ceil(srcPos).toInt().coerceIn(0, peaks.lastIndex)
            val frac = srcPos - lo
            val vLo = peaks[lo].coerceIn(0f, 1f)
            val vHi = peaks[hi].coerceIn(0f, 1f)
            out[i] = (vLo + (vHi - vLo) * frac).coerceIn(0f, 1f)
        }
    }
    return out
}

/**
 * Maps a vertical pointer coordinate [yPx] within a segment rail of height [heightPx]
 * to its proportional timestamp in `[segmentStartMs, segmentEndMs]`.
 */
fun proportionalTimeMsForY(
    yPx: Float,
    heightPx: Float,
    segmentStartMs: Long,
    segmentEndMs: Long,
): Long {
    val safeEnd = max(segmentStartMs, segmentEndMs)
    if (heightPx <= 0f || safeEnd <= segmentStartMs) return segmentStartMs
    val fraction = (yPx / heightPx).coerceIn(0f, 1f)
    val durationMs = safeEnd - segmentStartMs
    return (segmentStartMs + (durationMs * fraction).toLong()).coerceIn(segmentStartMs, safeEnd)
}

/**
 * Computes the playback progress fraction in `0f..1f` for [playbackPositionMs] within `[segmentStartMs, segmentEndMs]`.
 */
fun progressFractionForPosition(
    playbackPositionMs: Long,
    segmentStartMs: Long,
    segmentEndMs: Long,
): Float {
    val durationMs = segmentEndMs - segmentStartMs
    if (durationMs <= 0L) return 0f
    return ((playbackPositionMs - segmentStartMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Flush-left, one-sided, constant-scale vertical waveform rail for a single transcript segment.
 *
 * Bars grow right only from `x = 0` with a fixed vertical pitch (`BAR_PITCH_DP = 5.dp`) so visual
 * density remains constant regardless of whether the recording is 23 seconds or 2 hours long.
 * When [peaks] is empty (missing audio file or still recording), falls back to a clean thin
 * vertical edge progress hairline along `x = 0`.
 */
@Composable
fun SegmentWaveformRail(
    peaks: FloatArray,
    segmentStartMs: Long,
    segmentEndMs: Long,
    playbackPositionMs: Long,
    isPlaybackReady: Boolean,
    isSegmentActive: Boolean,
    isPastSegment: Boolean,
    modifier: Modifier = Modifier,
    railWidth: Dp = 32.dp,
    isScrubbing: Boolean = false,
) {
    val colors = OpenstyleTheme.colors
    val barPath = remember { Path() }
    val needlePath = remember { Path() }

    Canvas(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight(),
    ) {
        if (size.height <= 0f || size.width <= 0f) return@Canvas

        val unplayedHairlinePx = EDGE_HAIRLINE_UNPLAYED_DP.toPx()
        val playedHairlinePx = EDGE_HAIRLINE_PLAYED_DP.toPx()
        val progressFraction = if (isSegmentActive && isPlaybackReady) {
            progressFractionForPosition(playbackPositionMs, segmentStartMs, segmentEndMs)
        } else {
            0f
        }
        val playheadY = size.height * progressFraction

        // 1. Base vertical edge hairline along x = 0
        drawLine(
            color = colors.border,
            start = Offset(unplayedHairlinePx / 2f, 0f),
            end = Offset(unplayedHairlinePx / 2f, size.height),
            strokeWidth = unplayedHairlinePx,
            cap = StrokeCap.Butt,
        )

        // 2. Filled vertical progress hairline along x = 0
        when {
            isPastSegment -> {
                drawLine(
                    color = colors.accentPassiveInk,
                    start = Offset(playedHairlinePx / 2f, 0f),
                    end = Offset(playedHairlinePx / 2f, size.height),
                    strokeWidth = playedHairlinePx,
                    cap = StrokeCap.Butt,
                )
            }
            isSegmentActive && isPlaybackReady && playheadY > 0f -> {
                drawLine(
                    color = colors.accentPassiveInk,
                    start = Offset(playedHairlinePx / 2f, 0f),
                    end = Offset(playedHairlinePx / 2f, playheadY),
                    strokeWidth = playedHairlinePx,
                    cap = StrokeCap.Butt,
                )
            }
        }

        // 3. Constant-pitch one-sided waveform bars (gracefully omitted when peaks is empty)
        if (peaks.isNotEmpty()) {
            val barPitchPx = BAR_PITCH_DP.toPx()
            val barHeightPx = BAR_HEIGHT_DP.toPx()
            val minBarWidthPx = MIN_BAR_WIDTH_DP.toPx()
            val maxBarWidthPx = MAX_BAR_WIDTH_DP.toPx().coerceAtMost(size.width)
            val barCount = max(1, (size.height / barPitchPx).toInt())
            val sampled = resampleForBarCount(peaks, barCount)

            val totalSpanPx = barCount * barPitchPx
            val startY = ((size.height - totalSpanPx) / 2f).coerceAtLeast(0f) +
                ((barPitchPx - barHeightPx) / 2f).coerceAtLeast(0f)
            val rightRadius = CornerRadius(barHeightPx / 2f, barHeightPx / 2f)
            val durationMs = (segmentEndMs - segmentStartMs).coerceAtLeast(0L)

            val activePlayedColor = colors.accentPassiveInk
            val pastPlayedColor = colors.accentPassiveInk.copy(alpha = 0.55f)
            val activeUnplayedColor = colors.accentPassiveInk.copy(alpha = 0.35f)
            val futureColor = colors.border

            for (i in 0 until sampled.size) {
                val barTop = startY + i * barPitchPx
                if (barTop >= size.height) break
                val barBottom = (barTop + barHeightPx).coerceAtMost(size.height)
                val barCenterY = (barTop + barBottom) / 2f
                val barFrac = (barCenterY / size.height).coerceIn(0f, 1f)
                val barTimeMs = segmentStartMs + (durationMs * barFrac).toLong()

                val barColor = when {
                    isSegmentActive && isPlaybackReady && barTimeMs <= playbackPositionMs -> activePlayedColor
                    isPastSegment -> pastPlayedColor
                    isSegmentActive -> activeUnplayedColor
                    else -> futureColor
                }

                val peak = sampled[i].coerceIn(0f, 1f)
                val barWidth = (minBarWidthPx + (maxBarWidthPx - minBarWidthPx) * peak)
                    .coerceIn(minBarWidthPx, maxBarWidthPx)

                barPath.rewind()
                barPath.addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = barTop,
                        right = barWidth,
                        bottom = barBottom,
                        topLeftCornerRadius = CornerRadius.Zero,
                        bottomLeftCornerRadius = CornerRadius.Zero,
                        topRightCornerRadius = rightRadius,
                        bottomRightCornerRadius = rightRadius,
                    ),
                )
                drawPath(path = barPath, color = barColor)
            }
        }

        // 4. Crisp horizontal playhead needle at the exact vertical playback position in active segment
        if (isSegmentActive && isPlaybackReady) {
            val needleHeightPx = if (isScrubbing) 2.5.dp.toPx() else PLAYHEAD_HEIGHT_DP.toPx()
            val needleWidthPx = (if (isScrubbing) size.width else PLAYHEAD_WIDTH_DP.toPx()).coerceAtMost(size.width)
            val halfH = needleHeightPx / 2f
            val clampedCenterY = playheadY.coerceIn(halfH, (size.height - halfH).coerceAtLeast(halfH))
            val needleRadius = CornerRadius(halfH, halfH)

            needlePath.rewind()
            needlePath.addRoundRect(
                RoundRect(
                    left = 0f,
                    top = clampedCenterY - halfH,
                    right = needleWidthPx,
                    bottom = clampedCenterY + halfH,
                    topLeftCornerRadius = CornerRadius.Zero,
                    bottomLeftCornerRadius = CornerRadius.Zero,
                    topRightCornerRadius = needleRadius,
                    bottomRightCornerRadius = needleRadius,
                ),
            )
            drawPath(path = needlePath, color = colors.accentPassiveInk)
        }
    }
}
