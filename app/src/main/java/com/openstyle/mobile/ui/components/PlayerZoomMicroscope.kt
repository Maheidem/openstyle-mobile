package com.openstyle.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openstyle.mobile.audio.WaveformEnvelope
import com.openstyle.mobile.ui.theme.JetBrainsMonoFamily
import com.openstyle.mobile.ui.theme.OpenstyleTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

const val MICROSCOPE_HALF_WINDOW_MS: Long = 6_000L
const val MICROSCOPE_DEFAULT_BAR_COUNT: Int = 49

/**
 * Single amplitude sample inside the horizontal temporal zoom microscope window.
 */
data class MicroscopeSample(
    val timeMs: Long,
    val amplitude: Float,
    val inBounds: Boolean,
)

/**
 * Extracts a fixed-count horizontal peak window covering `[centerMs - halfWindowMs, centerMs + halfWindowMs]`
 * from [envelope]. Preserves speech transients via max-pooling when a microscope bar spans multiple
 * envelope buckets, and marks samples outside `[0, totalDurationMs]` as out of bounds.
 */
fun extractMicroscopeWindow(
    envelope: WaveformEnvelope,
    centerMs: Long,
    totalDurationMs: Long,
    halfWindowMs: Long = MICROSCOPE_HALF_WINDOW_MS,
    barCount: Int = MICROSCOPE_DEFAULT_BAR_COUNT,
): List<MicroscopeSample> {
    if (barCount <= 0) return emptyList()
    val safeHalf = halfWindowMs.coerceAtLeast(500L)
    val effectiveDuration = max(totalDurationMs, envelope.durationMs).coerceAtLeast(0L)
    val windowStartMs = centerMs - safeHalf
    val windowSpanMs = safeHalf * 2L
    val stepMs = if (barCount > 1) windowSpanMs.toDouble() / (barCount - 1).toDouble() else 0.0
    val halfStepMs = (stepMs / 2.0).toLong().coerceAtLeast(1L)

    return List(barCount) { idx ->
        val sampleTimeMs = if (barCount == 1) {
            centerMs
        } else {
            windowStartMs + (idx * stepMs).toLong()
        }
        val inBounds = sampleTimeMs in 0L..effectiveDuration && effectiveDuration > 0L
        val amp = if (!inBounds || envelope.isEmpty) {
            0f
        } else {
            val sliceStart = (sampleTimeMs - halfStepMs).coerceAtLeast(0L)
            val sliceEnd = (sampleTimeMs + halfStepMs).coerceAtMost(effectiveDuration)
            val slice = envelope.sliceRange(sliceStart, sliceEnd)
            if (slice.isEmpty()) {
                envelope.peakAtMs(sampleTimeMs)
            } else {
                var peak = 0f
                for (v in slice) {
                    val clamped = v.coerceIn(0f, 1f)
                    if (clamped > peak) peak = clamped
                }
                peak
            }
        }
        MicroscopeSample(
            timeMs = sampleTimeMs,
            amplitude = amp.coerceIn(0f, 1f),
            inBounds = inBounds,
        )
    }
}

/**
 * Formats [timeMs] with tenth-of-second precision (`MM:SS.d` or `H:MM:SS.d`) for the
 * temporal zoom microscope header.
 */
fun formatMicroscopeTimeMs(timeMs: Long): String {
    val safeMs = timeMs.coerceAtLeast(0L)
    val totalTenths = safeMs / 100L
    val tenths = (totalTenths % 10L).toInt()
    val totalSeconds = totalTenths / 10L
    val seconds = (totalSeconds % 60L).toInt()
    val minutes = ((totalSeconds / 60L) % 60L).toInt()
    val hours = (totalSeconds / 3600L).toInt()
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}

/**
 * Compact ±6s high-resolution horizontal temporal zoom microscope rendered inside
 * `StickyAudioPlayerBar` while actively touching/dragging the vertical waveform rail.
 *
 * Keeps a fixed center playhead needle while real speech peaks glide past it so the user
 * can visually locate exact pauses and word onsets without overlapping any transcript text.
 */
@Composable
fun PlayerZoomMicroscope(
    envelope: WaveformEnvelope,
    centerMs: Long,
    totalDurationMs: Long,
    speedMultiplier: Int,
    modifier: Modifier = Modifier,
) {
    val colors = OpenstyleTheme.colors
    val samples = remember(envelope, centerMs, totalDurationMs) {
        extractMicroscopeWindow(
            envelope = envelope,
            centerMs = centerMs,
            totalDurationMs = totalDurationMs,
        )
    }
    val centerLabel = remember(centerMs, speedMultiplier) {
        val ts = formatMicroscopeTimeMs(centerMs)
        val safeMult = speedMultiplier.coerceAtLeast(1)
        "$ts · ${safeMult}×"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.background)
            .border(1.dp, colors.accentPassiveBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Zoom temporal de mais ou menos 6 segundos em $centerLabel"
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "-6s",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                color = colors.mutedForeground,
            )
            Text(
                text = centerLabel,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                color = colors.accentPassiveInk,
            )
            Text(
                text = "+6s",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                color = colors.mutedForeground,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            if (size.width <= 0f || size.height <= 0f || samples.isEmpty()) return@Canvas

            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val maxBarHalfH = (size.height / 2f) - 3.dp.toPx()
            val minBarHalfH = 1.5.dp.toPx()

            // Subtle baseline across full width
            drawLine(
                color = colors.border.copy(alpha = 0.55f),
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = 1.dp.toPx(),
            )

            // Subtle ±2s / ±4s vertical reference ticks
            for (tickFrac in floatArrayOf(1f / 6f, 2f / 6f, 4f / 6f, 5f / 6f)) {
                val tx = size.width * tickFrac
                drawLine(
                    color = colors.border.copy(alpha = 0.5f),
                    start = Offset(tx, 2.dp.toPx()),
                    end = Offset(tx, size.height - 2.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }

            // High-resolution horizontal waveform bars
            val count = samples.size
            val slotW = size.width / count.toFloat()
            val barW = min(slotW * 0.60f, 3.5.dp.toPx()).coerceAtLeast(1.5.dp.toPx())
            val corner = CornerRadius(barW / 2f, barW / 2f)

            for (i in 0 until count) {
                val sample = samples[i]
                if (!sample.inBounds) continue

                val xCenter = (i + 0.5f) * slotW
                val distFromCenterNorm = (abs(xCenter - centerX) / centerX).coerceIn(0f, 1f)
                val edgeFade = (1f - 0.35f * distFromCenterNorm * distFromCenterNorm).coerceIn(0.6f, 1f)

                val halfH = (minBarHalfH + (maxBarHalfH - minBarHalfH) * sample.amplitude)
                    .coerceIn(minBarHalfH, maxBarHalfH)

                val baseColor = if (sample.timeMs <= centerMs) {
                    colors.accentPassiveInk
                } else {
                    colors.accentPassiveInk.copy(alpha = 0.36f)
                }

                drawRoundRect(
                    color = baseColor.copy(alpha = baseColor.alpha * edgeFade),
                    topLeft = Offset(xCenter - barW / 2f, centerY - halfH),
                    size = Size(barW, halfH * 2f),
                    cornerRadius = corner,
                )
            }

            // Fixed crisp center playhead needle with top/bottom circular caps
            val needleStroke = 2.2.dp.toPx()
            val capRadius = 3.2.dp.toPx()
            drawLine(
                color = colors.accentPassiveInk,
                start = Offset(centerX, capRadius),
                end = Offset(centerX, size.height - capRadius),
                strokeWidth = needleStroke,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = colors.accentPassiveInk,
                radius = capRadius,
                center = Offset(centerX, capRadius),
            )
            drawCircle(
                color = colors.accentPassiveInk,
                radius = capRadius,
                center = Offset(centerX, size.height - capRadius),
            )
        }
    }
}
