package com.openstyle.mobile.ui.components

import kotlin.math.abs

/**
 * Result of checking whether a vertical pointer coordinate lies inside the top or bottom
 * auto-scroll edge zone of the transcript viewport.
 *
 * @property direction `-1` near top edge (scroll up), `+1` near bottom edge (scroll down), `0` interior.
 * @property depth Normalized proximity into the edge zone in `0f..1f` (`1f` = flush at viewport edge).
 */
data class EdgeZoneReading(
    val direction: Int,
    val depth: Float,
)

/**
 * Pure geometry snapshot of a visible transcript segment row inside the `LazyColumn` viewport.
 */
data class VisibleSegmentSlot(
    val segmentIndex: Int,
    val topPx: Float,
    val heightPx: Float,
    val startMs: Long,
    val endMs: Long,
)

/**
 * Resolved scrub destination mapped from a viewport Y coordinate.
 */
data class ScrubTarget(
    val segmentIndex: Int,
    val timeMs: Long,
)

/**
 * Live state for vertical waveform scrubbing and progressive edge auto-scroll.
 */
data class WaveformScrubState(
    val isScrubbing: Boolean = false,
    val targetMs: Long = 0L,
    val edgeDirection: Int = 0,
    val speedMultiplier: Int = 1,
)

/**
 * GPU-friendly scale & alpha visual state for an iOS-style magnifier ruler effect
 * on each transcript paragraph while scrubbing the vertical waveform.
 */
data class TextFocusVisual(
    val scale: Float,
    val alpha: Float,
) {
    companion object {
        val RESTING = TextFocusVisual(scale = 1f, alpha = 1f)
    }
}

/**
 * Pure, deterministic physics and coordinate-mapping helpers for vertical waveform scrubbing
 * and progressive edge auto-scroll (`1× → 2× → 4×`).
 */
object WaveformScrubPhysics {
    const val TIER_2X_HOLD_MS: Long = 650L
    const val TIER_4X_HOLD_MS: Long = 1_500L
    const val BASE_EDGE_SCROLL_DP_PER_SEC: Float = 320f
    const val EDGE_ZONE_MAX_DP: Float = 76f
    const val EDGE_ZONE_VIEWPORT_FRACTION: Float = 0.16f

    /**
     * Classifies [pointerY] relative to a viewport of height [viewportHeightPx] with
     * top and bottom edge zones of thickness [edgeZonePx].
     */
    fun computeEdgeZone(
        pointerY: Float,
        viewportHeightPx: Float,
        edgeZonePx: Float,
    ): EdgeZoneReading {
        if (viewportHeightPx <= 0f || edgeZonePx <= 0f) return EdgeZoneReading(0, 0f)
        val effectiveZone = edgeZonePx.coerceAtMost(viewportHeightPx / 2f)
        if (effectiveZone <= 0f) return EdgeZoneReading(0, 0f)

        val clampedY = pointerY.coerceIn(0f, viewportHeightPx)
        return when {
            clampedY <= effectiveZone -> {
                val depth = ((effectiveZone - clampedY) / effectiveZone).coerceIn(0f, 1f)
                EdgeZoneReading(direction = -1, depth = depth)
            }
            clampedY >= viewportHeightPx - effectiveZone -> {
                val depth = ((clampedY - (viewportHeightPx - effectiveZone)) / effectiveZone).coerceIn(0f, 1f)
                EdgeZoneReading(direction = 1, depth = depth)
            }
            else -> EdgeZoneReading(direction = 0, depth = 0f)
        }
    }

    /**
     * Progressive edge auto-scroll acceleration factor (`1× → 2× → 4×`) based on continuous
     * dwell time [holdDurationMs] inside the active edge zone.
     */
    fun accelerationMultiplier(
        holdDurationMs: Long,
        edgeDirection: Int,
    ): Int {
        if (edgeDirection == 0) return 1
        val safeHold = holdDurationMs.coerceAtLeast(0L)
        return when {
            safeHold >= TIER_4X_HOLD_MS -> 4
            safeHold >= TIER_2X_HOLD_MS -> 2
            else -> 1
        }
    }

    /**
     * Computes vertical `LazyColumn` scroll distance in pixels for one frame of [dtMs] milliseconds.
     */
    fun scrollDeltaPx(
        edgeDirection: Int,
        multiplier: Int,
        edgeDepth: Float,
        dtMs: Long,
        basePxPerSec: Float,
    ): Float {
        if (edgeDirection == 0 || dtMs <= 0L || basePxPerSec <= 0f) return 0f
        val safeMultiplier = multiplier.coerceAtLeast(1)
        val depthScale = 0.45f + 0.55f * edgeDepth.coerceIn(0f, 1f)
        return edgeDirection * basePxPerSec * safeMultiplier * depthScale * (dtMs / 1000f)
    }

    /**
     * Maps a viewport-relative [pointerY] onto the currently visible segment slots so the
     * playhead needle tracks the user's finger 1:1 without drift.
     */
    fun resolveTargetForViewportY(
        pointerY: Float,
        visibleSlots: List<VisibleSegmentSlot>,
        minMs: Long,
        maxMs: Long,
    ): ScrubTarget? {
        if (visibleSlots.isEmpty()) return null
        val safeMax = maxMs.coerceAtLeast(minMs)

        // 1. Direct hit inside a visible segment row
        for (slot in visibleSlots) {
            val bottomPx = slot.topPx + slot.heightPx
            if (pointerY >= slot.topPx && pointerY <= bottomPx) {
                val mapped = proportionalTimeMsForY(
                    yPx = pointerY - slot.topPx,
                    heightPx = slot.heightPx,
                    segmentStartMs = slot.startMs,
                    segmentEndMs = slot.endMs,
                ).coerceIn(minMs, safeMax)
                return ScrubTarget(slot.segmentIndex, mapped)
            }
        }

        // 2. Above the first visible segment
        val first = visibleSlots.first()
        if (pointerY < first.topPx) {
            return ScrubTarget(first.segmentIndex, first.startMs.coerceIn(minMs, safeMax))
        }

        // 3. Below the last visible segment
        val last = visibleSlots.last()
        if (pointerY > last.topPx + last.heightPx) {
            return ScrubTarget(last.segmentIndex, last.endMs.coerceIn(minMs, safeMax))
        }

        // 4. Small spacing gap between visible rows -> snap to closest boundary
        var bestSlot = first
        var bestDist = Float.MAX_VALUE
        for (slot in visibleSlots) {
            val center = slot.topPx + slot.heightPx / 2f
            val dist = abs(pointerY - center)
            if (dist < bestDist) {
                bestDist = dist
                bestSlot = slot
            }
        }
        val mapped = proportionalTimeMsForY(
            yPx = pointerY - bestSlot.topPx,
            heightPx = bestSlot.heightPx,
            segmentStartMs = bestSlot.startMs,
            segmentEndMs = bestSlot.endMs,
        ).coerceIn(minMs, safeMax)
        return ScrubTarget(bestSlot.segmentIndex, mapped)
    }

    /**
     * Formats the compact player-bar scrub readout shown below the slider while dragging
     * along the vertical waveform (never overlapping transcript text).
     */
    fun formatScrubReadout(
        timeMs: Long,
        speedMultiplier: Int,
    ): String {
        val ts = formatDurationMs(timeMs.coerceAtLeast(0L))
        val safeMult = speedMultiplier.coerceAtLeast(1)
        return "$ts · ${safeMult}×"
    }

    /**
     * Computes target GPU scale & alpha for a transcript row during active waveform scrubbing
     * (Apple Music Lyrics / iOS magnifier ruler depth effect with zero layout reflow):
     * - At rest (`!isScrubbing`): `(1.00f, 1.00f)`.
     * - Active focused segment: `(1.03f, 1.00f)`.
     * - Non-active segments: smoothstep falloff by vertical [distanceFromFocusPx] from the
     *   scrub pointer toward `(0.92f, 0.38f)`.
     */
    fun computeTextFocusVisual(
        isScrubbing: Boolean,
        isSegmentActive: Boolean,
        distanceFromFocusPx: Float,
        falloffRadiusPx: Float,
    ): TextFocusVisual {
        if (!isScrubbing) return TextFocusVisual.RESTING
        if (isSegmentActive) return TextFocusVisual(scale = 1.03f, alpha = 1f)
        val safeRadius = falloffRadiusPx.coerceAtLeast(1f)
        val norm = (distanceFromFocusPx.coerceAtLeast(0f) / safeRadius).coerceIn(0f, 1f)
        val smooth = norm * norm * (3f - 2f * norm)
        val scale = 0.975f + (0.92f - 0.975f) * smooth
        val alpha = 0.68f + (0.38f - 0.68f) * smooth
        return TextFocusVisual(scale = scale, alpha = alpha)
    }
}
