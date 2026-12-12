package com.openstyle.mobile.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineUtteranceDetectorTest {
    private fun frameOf(amplitude: Short): ShortArray = ShortArray(320) { amplitude }

    @Test
    fun opensWithPreRollAndClosesAfter700msSilence() {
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

        // 700 ms silence (35 frames) should trigger utterance emission
        var emitted: UtteranceSlice? = null
        repeat(40) {
            val s = detector.pushFrame(quiet)
            if (s != null) emitted = s
        }

        assertNotNull("Expected utterance to emit after 700 ms silence", emitted)
        val slice = emitted!!
        assertEquals(0, slice.chunkIndex)
        // Speech began at 1000 ms, so 300 ms pre-roll means startMs <= 720 ms
        assertTrue("Expected pre-roll before 1000 ms, got startMs=${slice.startMs}", slice.startMs in 680L..740L)
        assertTrue("Expected duration ~2000 ms, got ${slice.endMs - slice.startMs}", (slice.endMs - slice.startMs) in 1800L..2200L)
    }

    @Test
    fun forceFlushesContinuousSpeechAt22SecondCeiling() {
        val detector = OnlineUtteranceDetector()
        val loud = frameOf(9000)

        var emitted: UtteranceSlice? = null
        // 23 seconds of continuous speech = 1150 frames
        for (i in 0 until 1150) {
            val s = detector.pushFrame(loud)
            if (s != null && emitted == null) {
                emitted = s
                break
            }
        }
        assertNotNull("Expected forced flush at 22 s ceiling", emitted)
        assertTrue((emitted!!.endMs - emitted!!.startMs) in 21_900L..22_200L)
    }
}
