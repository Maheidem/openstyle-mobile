package com.openstyle.mobile.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSegmenterTest {

    @Test
    fun segmentsSpeechSeparatedByLongPauseAndMergesShortPausesTowardTarget() {
        // 20 ms frames: 50 frames = 1 second.
        // Build 60 seconds:
        //  0..2s quiet (-60 dB)
        //  2..8s speech (-18 dB)
        //  8..10s pause (-60 dB, 2 s -> coalesced or merged toward 22.5 s!)
        // 10..18s speech (-18 dB)
        // 18..28s long silence (-60 dB, 10 s -> > 4 s maxGapMs so must split!)
        // 28..35s speech (-18 dB)
        val totalMs = 40_000L
        val frames = DoubleArray((totalMs / 20L).toInt()) { -60.0 }

        fun fillSpeech(startMs: Int, endMs: Int, db: Double = -18.0) {
            for (f in (startMs / 20) until (endMs / 20)) {
                frames[f] = db
            }
        }

        fillSpeech(2_000, 8_000)
        fillSpeech(10_500, 18_000)
        fillSpeech(28_000, 35_000)

        val segments = AudioSegmenter.segmentFromRmsDb(frames, totalMs)
        assertEquals(2, segments.size)

        // First merged chunk spans ~2 s..18 s (padded) and stays <= 30 s.
        assertTrue(segments[0].startMs <= 2_000L)
        assertTrue(segments[0].endMs >= 18_000L)
        assertTrue(segments[0].durationMs <= 30_000L)
        assertTrue((segments[0].voicedMs ?: 0L) >= 12_000L)

        // Second chunk spans ~28 s..35 s.
        assertTrue(segments[1].startMs >= 27_000L)
        assertTrue(segments[1].endMs >= 35_000L)
    }

    @Test
    fun forceSplitsContinuousSpeechOver30sAtQuietDip() {
        val totalMs = 45_000L
        val frames = DoubleArray((totalMs / 20L).toInt()) { -60.0 }
        // Continuous speech from 1 s to 43 s (42 s > 30 s maxSegmentMs)
        for (f in (1_000 / 20) until (43_000 / 20)) {
            frames[f] = -18.0
        }
        // Quiet dip around 22.0 s (within 25%-75% middle of the 42 s span)
        for (f in (21_900 / 20) until (22_200 / 20)) {
            frames[f] = -45.0
        }

        val segments = AudioSegmenter.segmentFromRmsDb(frames, totalMs)
        assertEquals(2, segments.size)
        assertTrue(segments[0].durationMs <= 30_000L)
        assertTrue(segments[1].durationMs <= 30_000L)
        // Cut should land right inside the quiet dip around 22 s.
        assertTrue(segments[0].endMs in 21_800L..22_300L)
        assertEquals(segments[0].endMs, segments[1].startMs)
    }

    @Test
    fun attachSpeechSpansClipsToSegmentBoundsAndFlagsSilence() {
        val segments = listOf(
            AudioSegment(startMs = 1_000L, endMs = 5_000L, voicedMs = 2_000L),
            AudioSegment(startMs = 10_000L, endMs = 14_000L, voicedMs = 100L),
        )
        val spans = listOf(
            SpeechSpan(startMs = 500L, endMs = 2_500L),
        )
        val attached = AudioSegmenter.attachSpeechSpans(segments, spans)
        assertEquals(1, attached[0].speechSpans?.size)
        assertEquals(SpeechSpan(1_000L, 2_500L), attached[0].speechSpans?.first())
        assertTrue(attached[1].speechSpans?.isEmpty() == true)
    }

    @Test
    fun collapsesStuckDecoderLoopsOverThreshold() {
        val input = "bom dia " + List(10) { "obrigado" }.joinToString(" ") + " tudo bem"
        val cleaned = ChunkedTranscriber.collapseLoopRepeats(input)
        assertEquals("bom dia obrigado tudo bem", cleaned)
    }
}
