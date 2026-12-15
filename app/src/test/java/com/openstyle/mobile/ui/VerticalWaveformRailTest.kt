package com.openstyle.mobile.ui

import com.openstyle.mobile.ui.components.progressFractionForPosition
import com.openstyle.mobile.ui.components.proportionalTimeMsForY
import com.openstyle.mobile.ui.components.resampleForBarCount
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalWaveformRailTest {

    @Test
    fun resampleForBarCountReturnsEmptyForEmptyPeaksOrNonPositiveCount() {
        assertEquals(0, resampleForBarCount(FloatArray(0), 10).size)
        assertEquals(0, resampleForBarCount(floatArrayOf(0.5f, 0.8f), 0).size)
        assertEquals(0, resampleForBarCount(floatArrayOf(0.5f, 0.8f), -4).size)
    }

    @Test
    fun resampleForBarCountSingleBarPreservesMaxPeak() {
        val resampled = resampleForBarCount(floatArrayOf(0.1f, 0.92f, 0.35f), 1)
        assertEquals(1, resampled.size)
        assertEquals(0.92f, resampled[0], 1e-5f)
    }

    @Test
    fun resampleForBarCountExactCountClampsAndPreservesValues() {
        val input = floatArrayOf(-0.2f, 0.25f, 0.75f, 1.4f)
        val resampled = resampleForBarCount(input, 4)
        assertArrayEquals(floatArrayOf(0f, 0.25f, 0.75f, 1f), resampled, 1e-5f)
    }

    @Test
    fun resampleForBarCountDownsamplingProducesConstantCountAndPreservesPeaks() {
        // 12 buckets compressed into 3 bars -> each bucket of 4 preserves its max peak
        val peaks = floatArrayOf(
            0.05f, 0.80f, 0.10f, 0.12f,
            0.02f, 0.04f, 0.95f, 0.01f,
            0.15f, 0.20f, 0.30f, 0.60f,
        )
        val resampled = resampleForBarCount(peaks, 3)
        assertEquals(3, resampled.size)
        assertArrayEquals(floatArrayOf(0.80f, 0.95f, 0.60f), resampled, 1e-5f)
    }

    @Test
    fun resampleForBarCountUpsamplingInterpolatesSmoothlyAndPreservesEndpoints() {
        val peaks = floatArrayOf(0.2f, 1.0f)
        val resampled = resampleForBarCount(peaks, 5)
        assertEquals(5, resampled.size)
        assertArrayEquals(floatArrayOf(0.2f, 0.4f, 0.6f, 0.8f, 1.0f), resampled, 1e-5f)
    }

    @Test
    fun resampleForBarCountSinglePeakUpsamplesUniformly() {
        val resampled = resampleForBarCount(floatArrayOf(0.65f), 4)
        assertEquals(4, resampled.size)
        assertArrayEquals(floatArrayOf(0.65f, 0.65f, 0.65f, 0.65f), resampled, 1e-5f)
    }

    @Test
    fun resampleForBarCountConstantBarCountForShortAndLongRecordings() {
        val shortSegmentPeaks = FloatArray(4) { 0.4f }
        val longSegmentPeaks = FloatArray(120) { if (it % 10 == 0) 0.9f else 0.1f }

        val shortBars = resampleForBarCount(shortSegmentPeaks, 18)
        val longBars = resampleForBarCount(longSegmentPeaks, 18)

        assertEquals(18, shortBars.size)
        assertEquals(18, longBars.size)
        assertTrue(longBars.any { it >= 0.89f })
    }

    @Test
    fun proportionalTimeMsForYMapsLinearlyAndClampsBounds() {
        val start = 10_000L
        val end = 30_000L
        val height = 200f

        assertEquals(10_000L, proportionalTimeMsForY(0f, height, start, end))
        assertEquals(15_000L, proportionalTimeMsForY(50f, height, start, end))
        assertEquals(20_000L, proportionalTimeMsForY(100f, height, start, end))
        assertEquals(30_000L, proportionalTimeMsForY(200f, height, start, end))

        // Out-of-bounds Y clamps safely within [start, end]
        assertEquals(10_000L, proportionalTimeMsForY(-40f, height, start, end))
        assertEquals(30_000L, proportionalTimeMsForY(350f, height, start, end))

        // Degenerate height or duration falls back to segmentStartMs
        assertEquals(10_000L, proportionalTimeMsForY(50f, 0f, start, end))
        assertEquals(10_000L, proportionalTimeMsForY(50f, height, start, start))
    }

    @Test
    fun progressFractionForPositionMapsAndClampsProperly() {
        assertEquals(0f, progressFractionForPosition(5_000L, 10_000L, 20_000L), 1e-5f)
        assertEquals(0f, progressFractionForPosition(10_000L, 10_000L, 20_000L), 1e-5f)
        assertEquals(0.25f, progressFractionForPosition(12_500L, 10_000L, 20_000L), 1e-5f)
        assertEquals(0.5f, progressFractionForPosition(15_000L, 10_000L, 20_000L), 1e-5f)
        assertEquals(1f, progressFractionForPosition(20_000L, 10_000L, 20_000L), 1e-5f)
        assertEquals(1f, progressFractionForPosition(25_000L, 10_000L, 20_000L), 1e-5f)
        assertEquals(0f, progressFractionForPosition(15_000L, 10_000L, 10_000L), 1e-5f)
    }
}
