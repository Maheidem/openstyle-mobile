package com.openstyle.mobile.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.math.roundToInt

class OnlineUtteranceDetectorTest {
    private fun frameOf(amplitude: Short): ShortArray = ShortArray(320) { amplitude }

    private fun frameAtDb(dbfs: Double): ShortArray {
        val amp = (32767.0 * 10.0.pow(dbfs / 20.0)).roundToInt().coerceIn(0, 32767).toShort()
        return frameOf(amp)
    }

    @Test
    fun opensWithPreRollAndClosesAfter520msSilence() {
        val detector = OnlineUtteranceDetector()
        val quiet = frameOf(10)
        val loud = frameOf(8000)

        // 1 second of ambient silence (50 frames)
        repeat(50) {
            assertNull(detector.pushFrame(quiet))
        }

        // 1 second of speech (50 frames)
        repeat(50) {
            assertNull(detector.pushFrame(loud))
        }

        // 520 ms silence (26 frames) should trigger utterance emission
        var emitted: UtteranceSlice? = null
        var closedOnFrame = -1
        for (i in 1..32) {
            val s = detector.pushFrame(quiet)
            if (s != null && emitted == null) {
                emitted = s
                closedOnFrame = i
            }
        }

        assertNotNull("Expected utterance to emit after 520 ms silence", emitted)
        val slice = emitted!!
        assertEquals(0, slice.chunkIndex)
        assertTrue("Expected close around 26 frames (520 ms), got $closedOnFrame", closedOnFrame in 25..28)
        // Speech began at 1000 ms, so 280 ms pre-roll means startMs ~ 720 ms
        assertTrue("Expected pre-roll before 1000 ms, got startMs=${slice.startMs}", slice.startMs in 700L..760L)
        assertTrue("Expected duration ~1800 ms, got ${slice.endMs - slice.startMs}", (slice.endMs - slice.startMs) in 1600L..2000L)
    }

    @Test
    fun ignoresMinus38dbfsRoomNoiseAndClosesOn520msNaturalPause() {
        val detector = OnlineUtteranceDetector()
        val roomPattern = listOf(-39.5, -38.0, -37.2, -38.8, -36.8).map { frameAtDb(it) }
        val speech = frameAtDb(-16.0)

        // 2 seconds of realistic phone mic room noise (~ -38 dBFS) MUST NOT open the gate
        for (i in 0 until 100) {
            assertNull("Room noise at -38 dBFS must not emit", detector.pushFrame(roomPattern[i % roomPattern.size]))
        }
        assertTrue(
            "Expected calibrated noise floor around -38 dBFS, got ${detector.currentNoiseFloorDb}",
            detector.currentNoiseFloorDb in -42.0..-35.0,
        )

        // 1.5 seconds of speech (-16 dBFS)
        repeat(75) {
            assertNull(detector.pushFrame(speech))
        }

        // Return to -38 dBFS room noise -> must close right after 520 ms (26 frames)
        var emitted: UtteranceSlice? = null
        var closeFrame = -1
        for (i in 1..35) {
            val s = detector.pushFrame(roomPattern[i % roomPattern.size])
            if (s != null && emitted == null) {
                emitted = s
                closeFrame = i
            }
        }
        assertNotNull("Expected utterance to close on return to -38 dBFS room noise", emitted)
        assertTrue("Expected close around 26 frames (520 ms), got $closeFrame", closeFrame in 25..28)
    }

    @Test
    fun adaptsWhenSpeechStartsImmediatelyAtFrameZero() {
        val detector = OnlineUtteranceDetector()
        val speech = frameAtDb(-15.0)
        val room = frameAtDb(-38.0)

        // User starts talking immediately at Frame 0 for 2.0 s (100 frames)
        repeat(100) {
            assertNull(detector.pushFrame(speech))
        }

        // First pause at -38 dBFS for 600 ms (30 frames) must close utterance 0 cleanly
        var firstSlice: UtteranceSlice? = null
        repeat(30) {
            val s = detector.pushFrame(room)
            if (s != null) firstSlice = s
        }
        assertNotNull("Expected first utterance to close on first -38 dBFS pause", firstSlice)
        assertEquals(0, firstSlice!!.chunkIndex)
        assertEquals(0L, firstSlice!!.startMs)

        // Room noise continues for 1 s without false trigger
        repeat(50) {
            assertNull(detector.pushFrame(room))
        }
        assertTrue("Floor should settle near -38 dBFS, got ${detector.currentNoiseFloorDb}", detector.currentNoiseFloorDb in -41.0..-35.0)
    }

    @Test
    fun splitsContinuousMatracaAtQuietest60msMicroBreathBetween8And12SecondsWithZeroLossCarryOver() {
        val detector = OnlineUtteranceDetector()
        val room = frameAtDb(-38.0)
        val speech = frameAtDb(-15.0)
        // Brief 80 ms dip (4 frames) at -24 dBFS: louder than closeThresh/microBreathThresh so it
        // doesn't trigger early 120 ms close, but clearly quieter than -15 dBFS speech.
        val microBreath = frameAtDb(-24.0)

        // 0.6 s ambient calibration
        repeat(30) { assertNull(detector.pushFrame(room)) }

        // 15 seconds of continuous speech (750 frames), with an 80 ms micro-breath at 9.40 s
        // Relative to utterance start (0.6 s - 0.28 s pre-roll = 0.32 s), frame 454..457 is ~9.40 s into utterance
        val slices = mutableListOf<UtteranceSlice>()
        for (f in 0 until 750) {
            val frame = if (f in 454..457) microBreath else speech
            detector.pushFrame(frame)?.let { slices.add(it) }
        }
        detector.flushRemaining()?.let { slices.add(it) }

        assertEquals("Expected 2 slices (split at micro-breath + carried-over tail)", 2, slices.size)
        val first = slices[0]
        val second = slices[1]
        val firstDurMs = first.endMs - first.startMs
        assertTrue(
            "Expected first slice cut near 9.40 s micro-breath (in 9000..9800 ms), got $firstDurMs ms",
            firstDurMs in 9_000L..9_800L,
        )
        assertEquals("Carry-over must be zero-loss (slice0.endMs == slice1.startMs)", first.endMs, second.startMs)
        val totalCoveredMs = (first.endMs - first.startMs) + (second.endMs - second.startMs)
        assertTrue("Expected full ~15.28 s audio preserved, got $totalCoveredMs ms", totalCoveredMs in 15_000L..15_500L)
    }

    @Test
    fun emitsPeriodicPartialSnapshotsEvery2800msWithoutBlockingFinals() {
        val detector = OnlineUtteranceDetector()
        val room = frameAtDb(-38.0)
        val speech = frameAtDb(-16.0)

        repeat(25) { detector.pushFrame(room) }

        val partials = mutableListOf<PartialUtteranceSnapshot>()
        // 7.8 s of speech = 390 frames -> partials at ~1.8 s, ~4.6 s, ~7.4 s
        repeat(390) {
            assertNull(detector.pushFrame(speech))
            detector.pollPartialSnapshot()?.let { partials.add(it) }
        }

        assertEquals("Expected 3 partial snapshots in 7.8 s of speech", 3, partials.size)
        assertTrue("All partials should belong to chunk 0", partials.all { it.chunkIndex == 0 })
        assertTrue("Partials should grow monotonically", partials[0].pcmFloat.size < partials[1].pcmFloat.size && partials[1].pcmFloat.size < partials[2].pcmFloat.size)

        // Silence closes utterance 0
        var finalSlice: UtteranceSlice? = null
        repeat(30) {
            detector.pushFrame(room)?.let { finalSlice = it }
        }
        assertNotNull(finalSlice)
        assertEquals(0, finalSlice!!.chunkIndex)
        assertNull("No partial should emit while gate is closed", detector.pollPartialSnapshot())
    }

    @Test
    fun replaysRealDogfoodingWavWithNaturalPausesAndSmartSplits() {
        val realWav = File(
            "/Users/maheidem/.gemini/antigravity-cli/brain/baaf77b6-eccb-4f2e-826e-31778f0e4678/scratch/device_db/91f6575c-9105-4733-87c8-fc8ac799406e.wav",
        )
        if (!realWav.exists()) return

        val bytes = realWav.readBytes()
        assertTrue("WAV header too small", bytes.size > 44)
        val dataBytes = bytes.size - 44
        val totalSamples = dataBytes / 2
        val bb = ByteBuffer.wrap(bytes, 44, totalSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        val pcm = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            pcm[i] = bb.short
        }

        val detector = OnlineUtteranceDetector()
        val slices = mutableListOf<UtteranceSlice>()
        val frameSamples = 320
        var offset = 0
        while (offset < pcm.size) {
            val count = minOf(frameSamples, pcm.size - offset)
            val frame = pcm.copyOfRange(offset, offset + count)
            detector.pushFrame(frame, count)?.let { slices.add(it) }
            offset += count
        }
        detector.flushRemaining()?.let { slices.add(it) }

        val summary = slices.joinToString("\n") { s ->
            "  [#${s.chunkIndex}] ${s.startMs}..${s.endMs} ms (dur=${s.endMs - s.startMs} ms)"
        }
        println("REAL_WAV_REPLAY (91f6575c, 126.76 s) -> ${slices.size} utterances:\n$summary")

        assertTrue("Expected >= 10 natural utterances on 2m06s real WAV (was 6 rigid 22s blocks), got ${slices.size}", slices.size >= 10)
        assertTrue(
            "Every utterance must stay <= 12.2 s (never 22 s), max was ${slices.maxOf { it.endMs - it.startMs }} ms",
            slices.all { (it.endMs - it.startMs) <= 12_200L },
        )
        assertTrue(
            "First utterance should close near the real 6.80 s pause (6400..7800 ms), got ${slices.first().endMs} ms",
            slices.first().endMs in 6_400L..7_800L,
        )
        val matracaSlices = slices.filter { it.startMs in 66_000L..96_000L }
        assertTrue(
            "Continuous 68..96 s 'matraca' span must split into >= 2 smart chunks, got ${matracaSlices.size}",
            matracaSlices.size >= 2,
        )
    }
}
