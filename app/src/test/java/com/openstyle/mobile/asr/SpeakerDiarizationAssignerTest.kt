package com.openstyle.mobile.asr

import com.openstyle.mobile.data.db.SpeakerNameCodec
import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.WordTimestampCodec
import com.openstyle.mobile.util.ExportFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerDiarizationAssignerTest {

    @Test
    fun `splits multi-speaker segment along word boundaries while preserving punctuation`() {
        val words = listOf(
            WordTimestamp(100, 400, "Oi,"),
            WordTimestamp(420, 800, "tudo"),
            WordTimestamp(820, 1200, "bem?"),
            WordTimestamp(1600, 1950, "Tudo"),
            WordTimestamp(1980, 2350, "ótimo!"),
            WordTimestamp(2400, 2900, "Vamos"),
            WordTimestamp(2920, 3400, "começar."),
        )
        val seg = TranscriptSegmentEntity(
            id = 1L,
            transcriptionId = "tx1",
            chunkIndex = 0,
            startMs = 0L,
            endMs = 3500L,
            text = "Oi, tudo bem? Tudo ótimo! Vamos começar.",
            wordsJson = WordTimestampCodec.encode(words),
        )
        val turns = listOf(
            SpeakerTurn(startMs = 50L, endMs = 1350L, speakerId = 2),
            SpeakerTurn(startMs = 1500L, endMs = 3450L, speakerId = 1),
        )

        val result = SpeakerDiarizationAssigner.assign(listOf(seg), turns)

        assertEquals(2, result.speakerCount)
        assertEquals(2, result.segments.size)
        // Renumbered in arrival order: first speaker becomes 1, second becomes 2
        assertEquals(1, result.segments[0].speakerId)
        assertEquals("Oi, tudo bem?", result.segments[0].text)
        assertEquals(2, result.segments[1].speakerId)
        assertEquals("Tudo ótimo! Vamos começar.", result.segments[1].text)
        assertEquals(3, WordTimestampCodec.decode(result.segments[0].wordsJson).size)
        assertEquals(4, WordTimestampCodec.decode(result.segments[1].wordsJson).size)
    }

    @Test
    fun `smooths single-word mid-clause flicker without splitting`() {
        val words = listOf(
            WordTimestamp(100, 400, "A"),
            WordTimestamp(420, 750, "gente"),
            WordTimestamp(770, 980, "vai"), // brief 210ms flicker to speaker 2 mid-clause
            WordTimestamp(1000, 1400, "lançar"),
            WordTimestamp(1420, 1800, "hoje."),
        )
        val seg = TranscriptSegmentEntity(
            transcriptionId = "tx1",
            chunkIndex = 0,
            startMs = 100L,
            endMs = 1800L,
            text = "A gente vai lançar hoje.",
            wordsJson = WordTimestampCodec.encode(words),
        )
        val turns = listOf(
            SpeakerTurn(0L, 760L, 1),
            SpeakerTurn(760L, 990L, 2),
            SpeakerTurn(990L, 1900L, 1),
        )

        val result = SpeakerDiarizationAssigner.assign(listOf(seg), turns)

        assertEquals(1, result.speakerCount)
        assertEquals(1, result.segments.size)
        assertEquals(1, result.segments[0].speakerId)
        assertEquals("A gente vai lançar hoje.", result.segments[0].text)
    }

    @Test
    fun `preserves short single-word backchannel separated by pause and punctuation`() {
        val words = listOf(
            WordTimestamp(100, 500, "Fechou?"),
            WordTimestamp(1000, 1250, "Sim."),
            WordTimestamp(1800, 2300, "Perfeito!"),
        )
        val seg = TranscriptSegmentEntity(
            transcriptionId = "tx1",
            chunkIndex = 0,
            startMs = 100L,
            endMs = 2300L,
            text = "Fechou? Sim. Perfeito!",
            wordsJson = WordTimestampCodec.encode(words),
        )
        val turns = listOf(
            SpeakerTurn(50L, 600L, 1),
            SpeakerTurn(950L, 1300L, 2),
            SpeakerTurn(1750L, 2350L, 1),
        )

        val result = SpeakerDiarizationAssigner.assign(listOf(seg), turns)

        assertEquals(2, result.speakerCount)
        assertEquals(3, result.segments.size)
        assertEquals("Fechou?", result.segments[0].text)
        assertEquals(1, result.segments[0].speakerId)
        assertEquals("Sim.", result.segments[1].text)
        assertEquals(2, result.segments[1].speakerId)
        assertEquals("Perfeito!", result.segments[2].text)
        assertEquals(1, result.segments[2].speakerId)
    }

    @Test
    fun `speaker name codec roundtrip and export formatting`() {
        val encoded = SpeakerNameCodec.encode(mapOf(1 to "Marcos", 2 to "Mari \"Co-founder\""))
        val decoded = SpeakerNameCodec.decode(encoded)
        assertEquals("Marcos", decoded[1])
        assertEquals("Mari \"Co-founder\"", decoded[2])
        assertEquals("Falante 3", SpeakerNameCodec.displayName(3, decoded))

        val entity = TranscriptionEntity(
            id = "tx1",
            title = "Reunião",
            source = "live",
            status = "done",
            speakerNamesJson = SpeakerNameCodec.encode(mapOf(1 to "Marcos", 2 to "Mari")),
        )
        val segs = listOf(
            TranscriptSegmentEntity(transcriptionId = "tx1", chunkIndex = 0, startMs = 0L, endMs = 2000L, text = "Bom dia.", speakerId = 1),
            TranscriptSegmentEntity(transcriptionId = "tx1", chunkIndex = 1, startMs = 2500L, endMs = 4500L, text = "Bom dia!", speakerId = 2),
        )

        val md = ExportFormatter.formatMarkdown(entity, segs)
        assertTrue(md.contains("**00:00 · Marcos** — Bom dia."))
        assertTrue(md.contains("**00:02 · Mari** — Bom dia!"))

        val srt = ExportFormatter.formatSrt(segs, SpeakerNameCodec.decode(entity.speakerNamesJson))
        assertTrue(srt.contains("Marcos: Bom dia."))
        assertTrue(srt.contains("Mari: Bom dia!"))
    }
}
