package com.openstyle.mobile.ui

import com.openstyle.mobile.ui.components.VisibleSegmentSlot
import com.openstyle.mobile.ui.components.WaveformScrubPhysics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformScrubPhysicsTest {

    @Test
    fun computeEdgeZoneClassifiesTopInteriorAndBottomAccurately() {
        val viewportH = 1000f
        val zone = 150f

        // Flush top edge -> direction -1, depth 1.0
        val topFlush = WaveformScrubPhysics.computeEdgeZone(0f, viewportH, zone)
        assertEquals(-1, topFlush.direction)
        assertEquals(1f, topFlush.depth, 1e-5f)

        // Halfway into top edge -> direction -1, depth 0.5
        val topMid = WaveformScrubPhysics.computeEdgeZone(75f, viewportH, zone)
        assertEquals(-1, topMid.direction)
        assertEquals(0.5f, topMid.depth, 1e-5f)

        // Interior -> direction 0, depth 0
        val interior = WaveformScrubPhysics.computeEdgeZone(500f, viewportH, zone)
        assertEquals(0, interior.direction)
        assertEquals(0f, interior.depth, 1e-5f)

        // Halfway into bottom edge -> direction +1, depth 0.5
        val botMid = WaveformScrubPhysics.computeEdgeZone(925f, viewportH, zone)
        assertEquals(1, botMid.direction)
        assertEquals(0.5f, botMid.depth, 1e-5f)

        // Past bottom edge -> clamped direction +1, depth 1.0
        val botPast = WaveformScrubPhysics.computeEdgeZone(1120f, viewportH, zone)
        assertEquals(1, botPast.direction)
        assertEquals(1f, botPast.depth, 1e-5f)
    }

    @Test
    fun accelerationMultiplierStepsProgressively1x2x4xAndResetsInInterior() {
        // Interior always stays 1x regardless of hold time
        assertEquals(1, WaveformScrubPhysics.accelerationMultiplier(0L, 0))
        assertEquals(1, WaveformScrubPhysics.accelerationMultiplier(3_000L, 0))

        // Bottom edge (+1): 1x -> 2x -> 4x
        assertEquals(1, WaveformScrubPhysics.accelerationMultiplier(0L, 1))
        assertEquals(1, WaveformScrubPhysics.accelerationMultiplier(WaveformScrubPhysics.TIER_2X_HOLD_MS - 1L, 1))
        assertEquals(2, WaveformScrubPhysics.accelerationMultiplier(WaveformScrubPhysics.TIER_2X_HOLD_MS, 1))
        assertEquals(2, WaveformScrubPhysics.accelerationMultiplier(WaveformScrubPhysics.TIER_4X_HOLD_MS - 1L, 1))
        assertEquals(4, WaveformScrubPhysics.accelerationMultiplier(WaveformScrubPhysics.TIER_4X_HOLD_MS, 1))

        // Top edge (-1): 1x -> 2x -> 4x
        assertEquals(1, WaveformScrubPhysics.accelerationMultiplier(100L, -1))
        assertEquals(2, WaveformScrubPhysics.accelerationMultiplier(WaveformScrubPhysics.TIER_2X_HOLD_MS + 100L, -1))
        assertEquals(4, WaveformScrubPhysics.accelerationMultiplier(WaveformScrubPhysics.TIER_4X_HOLD_MS + 500L, -1))
    }

    @Test
    fun scrollDeltaPxScalesSignDirectionDepthAndMultiplier() {
        val base = 300f
        val dt = 100L // 0.1s

        assertEquals(0f, WaveformScrubPhysics.scrollDeltaPx(0, 2, 1f, dt, base), 1e-5f)
        assertEquals(0f, WaveformScrubPhysics.scrollDeltaPx(1, 2, 1f, 0L, base), 1e-5f)

        val d1 = WaveformScrubPhysics.scrollDeltaPx(1, 1, 1f, dt, base)
        val d2 = WaveformScrubPhysics.scrollDeltaPx(1, 2, 1f, dt, base)
        val d4 = WaveformScrubPhysics.scrollDeltaPx(1, 4, 1f, dt, base)
        assertEquals(30f, d1, 1e-4f)
        assertEquals(60f, d2, 1e-4f)
        assertEquals(120f, d4, 1e-4f)

        // Upward edge scroll is negative
        val up = WaveformScrubPhysics.scrollDeltaPx(-1, 2, 1f, dt, base)
        assertEquals(-60f, up, 1e-4f)

        // Shallower edge depth scrolls slower than full rim depth
        val shallow = WaveformScrubPhysics.scrollDeltaPx(1, 1, 0f, dt, base)
        assertTrue(shallow > 0f && shallow < d1)
    }

    @Test
    fun resolveTargetForViewportYMapsDirectlyAcrossVisibleSegmentsAndClampsEdges() {
        val slots = listOf(
            VisibleSegmentSlot(segmentIndex = 2, topPx = 100f, heightPx = 200f, startMs = 10_000L, endMs = 20_000L),
            VisibleSegmentSlot(segmentIndex = 3, topPx = 300f, heightPx = 200f, startMs = 20_000L, endMs = 40_000L),
        )

        assertNull(WaveformScrubPhysics.resolveTargetForViewportY(150f, emptyList(), 0L, 60_000L))

        // Mid-way inside slot 2 -> 15_000ms
        val hit1 = WaveformScrubPhysics.resolveTargetForViewportY(200f, slots, 0L, 60_000L)!!
        assertEquals(2, hit1.segmentIndex)
        assertEquals(15_000L, hit1.timeMs)

        // Quarter-way inside slot 3 -> 25_000ms
        val hit2 = WaveformScrubPhysics.resolveTargetForViewportY(350f, slots, 0L, 60_000L)!!
        assertEquals(3, hit2.segmentIndex)
        assertEquals(25_000L, hit2.timeMs)

        // Above first visible slot -> first startMs
        val above = WaveformScrubPhysics.resolveTargetForViewportY(20f, slots, 0L, 60_000L)!!
        assertEquals(2, above.segmentIndex)
        assertEquals(10_000L, above.timeMs)

        // Below last visible slot -> last endMs
        val below = WaveformScrubPhysics.resolveTargetForViewportY(750f, slots, 0L, 60_000L)!!
        assertEquals(3, below.segmentIndex)
        assertEquals(40_000L, below.timeMs)
    }

    @Test
    fun formatScrubReadoutIncludesTimestampAndAccelerationFactor() {
        assertEquals("00:15 · 1×", WaveformScrubPhysics.formatScrubReadout(15_000L, 1))
        assertEquals("14:22 · 2×", WaveformScrubPhysics.formatScrubReadout(862_000L, 2))
        assertEquals("54:00 · 4×", WaveformScrubPhysics.formatScrubReadout(3_240_000L, 4))
    }
}
