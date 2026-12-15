package com.openstyle.mobile.ui

import com.openstyle.mobile.audio.WaveformEnvelope
import com.openstyle.mobile.ui.components.TextFocusVisual
import com.openstyle.mobile.ui.components.WaveformScrubPhysics
import com.openstyle.mobile.ui.components.extractMicroscopeWindow
import com.openstyle.mobile.ui.components.fisheyeWeight
import com.openstyle.mobile.ui.components.formatMicroscopeTimeMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformZoomTest {

    @Test
    fun fisheyeWeightPeaksAtFocusAndDecaysSmoothlyWithDistance() {
        val radius = 120f
        val atCenter = fisheyeWeight(barY = 200f, focusY = 200f, radiusPx = radius)
        val near = fisheyeWeight(barY = 230f, focusY = 200f, radiusPx = radius)
        val mid = fisheyeWeight(barY = 280f, focusY = 200f, radiusPx = radius)
        val far = fisheyeWeight(barY = 500f, focusY = 200f, radiusPx = radius)

        assertEquals(1f, atCenter, 1e-5f)
        assertTrue(near in 0.5f..0.99f)
        assertTrue(mid in 0.05f..near)
        assertEquals(0f, far, 1e-5f)
        assertEquals(0f, fisheyeWeight(200f, 200f, 0f), 1e-5f)
    }

    @Test
    fun extractMicroscopeWindowCentersOnTargetAndMarksOutOfBoundsAtRecordingEdges() {
        // 20-second recording at 250ms buckets (80 buckets), prominent spike at 10_000ms (bucket 40)
        val peaks = FloatArray(80) { i -> if (i == 40) 0.95f else 0.20f }
        val envelope = WaveformEnvelope(peaks = peaks, bucketMs = 250, durationMs = 20_000L)

        // Centered at 10_000ms with ±6s window -> all 49 samples in bounds [4_000ms..16_000ms]
        val centered = extractMicroscopeWindow(
            envelope = envelope,
            centerMs = 10_000L,
            totalDurationMs = 20_000L,
            halfWindowMs = 6_000L,
            barCount = 49,
        )
        assertEquals(49, centered.size)
        assertEquals(4_000L, centered.first().timeMs)
        assertEquals(10_000L, centered[24].timeMs)
        assertEquals(16_000L, centered.last().timeMs)
        assertTrue(centered.all { it.inBounds })
        assertEquals(0.95f, centered[24].amplitude, 1e-5f)

        // Centered at 2_000ms -> samples before 0ms are out of bounds with 0 amplitude
        val nearStart = extractMicroscopeWindow(
            envelope = envelope,
            centerMs = 2_000L,
            totalDurationMs = 20_000L,
            halfWindowMs = 6_000L,
            barCount = 49,
        )
        assertFalse(nearStart.first().inBounds)
        assertEquals(0f, nearStart.first().amplitude, 1e-5f)
        assertTrue(nearStart[24].inBounds)

        // Centered at 19_000ms -> samples past 20_000ms are out of bounds
        val nearEnd = extractMicroscopeWindow(
            envelope = envelope,
            centerMs = 19_000L,
            totalDurationMs = 20_000L,
            halfWindowMs = 6_000L,
            barCount = 49,
        )
        assertTrue(nearEnd[24].inBounds)
        assertFalse(nearEnd.last().inBounds)
        assertEquals(0f, nearEnd.last().amplitude, 1e-5f)
    }

    @Test
    fun formatMicroscopeTimeMsFormatsTenthsOfSecondForShortAndLongRecordings() {
        assertEquals("00:00.0", formatMicroscopeTimeMs(0L))
        assertEquals("00:11.4", formatMicroscopeTimeMs(11_450L))
        assertEquals("14:22.8", formatMicroscopeTimeMs(862_810L))
        assertEquals("1:05:03.2", formatMicroscopeTimeMs(3_903_250L))
    }

    @Test
    fun computeTextFocusVisualAppliesMagnifierRulerDepthAndRestoresAtRest() {
        // At rest -> untouched 1.0x / 1.0 alpha regardless of active flag or distance
        assertEquals(
            TextFocusVisual.RESTING,
            WaveformScrubPhysics.computeTextFocusVisual(
                isScrubbing = false,
                isSegmentActive = false,
                distanceFromFocusPx = 500f,
                falloffRadiusPx = 600f,
            ),
        )

        // Active focused segment while scrubbing -> 1.03x / 1.0 alpha
        val focused = WaveformScrubPhysics.computeTextFocusVisual(
            isScrubbing = true,
            isSegmentActive = true,
            distanceFromFocusPx = 0f,
            falloffRadiusPx = 600f,
        )
        assertEquals(1.03f, focused.scale, 1e-5f)
        assertEquals(1f, focused.alpha, 1e-5f)

        // Neighbor right near seam vs far away -> smooth progressive falloff toward 0.92x / 0.38 alpha
        val nearNeighbor = WaveformScrubPhysics.computeTextFocusVisual(
            isScrubbing = true,
            isSegmentActive = false,
            distanceFromFocusPx = 60f,
            falloffRadiusPx = 600f,
        )
        val farNeighbor = WaveformScrubPhysics.computeTextFocusVisual(
            isScrubbing = true,
            isSegmentActive = false,
            distanceFromFocusPx = 700f,
            falloffRadiusPx = 600f,
        )
        assertTrue(nearNeighbor.scale > farNeighbor.scale && nearNeighbor.scale < focused.scale)
        assertTrue(nearNeighbor.alpha > farNeighbor.alpha && nearNeighbor.alpha < focused.alpha)
        assertEquals(0.92f, farNeighbor.scale, 1e-5f)
        assertEquals(0.38f, farNeighbor.alpha, 1e-5f)
    }
}
