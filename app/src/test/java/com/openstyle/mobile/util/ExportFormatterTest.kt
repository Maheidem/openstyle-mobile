package com.openstyle.mobile.util

import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.TranscriptionSource
import com.openstyle.mobile.data.db.TranscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportFormatterTest {
    private val sampleEntity = TranscriptionEntity(
        id = "tx-1",
        title = "Revisão de Produto",
        source = TranscriptionSource.LIVE,
        status = TranscriptionStatus.DONE,
        durationMs = 85_400L,
        modelId = "cohere-transcribe-2.0-q8_0",
        modelLabel = "COHERE 2.0 Q8_0",
        language = "pt",
        cleanStyle = true,
        fullText = "Primeira frase.\n\nSegunda frase.",
    )

    private val sampleSegments = listOf(
        TranscriptSegmentEntity(
            id = 1L,
            transcriptionId = "tx-1",
            chunkIndex = 0,
            startMs = 800L,
            endMs = 6_850L,
            text = "Primeira frase.",
        ),
        TranscriptSegmentEntity(
            id = 2L,
            transcriptionId = "tx-1",
            chunkIndex = 1,
            startMs = 74_250L,
            endMs = 85_400L,
            text = "Segunda frase.",
        ),
    )

    @Test
    fun formatsSrtTimestampsAccurately() {
        assertEquals("00:00:00,000", ExportFormatter.formatSrtTimestamp(0L))
        assertEquals("00:00:00,800", ExportFormatter.formatSrtTimestamp(800L))
        assertEquals("00:01:14,250", ExportFormatter.formatSrtTimestamp(74_250L))
        assertEquals("01:02:03,450", ExportFormatter.formatSrtTimestamp(3_723_450L))
    }

    @Test
    fun formatsSubRipSrtCues() {
        val srt = ExportFormatter.formatSrt(sampleSegments)
        val expected = """
            1
            00:00:00,800 --> 00:00:06,850
            Primeira frase.

            2
            00:01:14,250 --> 00:01:25,400
            Segunda frase.
        """.trimIndent() + "\n"
        assertEquals(expected, srt)
    }

    @Test
    fun formatsTimestampedClipboardAndMarkdown() {
        val stamped = ExportFormatter.formatWithTimestamps(sampleEntity, sampleSegments)
        assertEquals("[00:00] Primeira frase.\n\n[01:14] Segunda frase.", stamped)

        val md = ExportFormatter.formatMarkdown(sampleEntity, sampleSegments)
        assertTrue(md.startsWith("# Revisão de Produto\n\n"))
        assertTrue(md.contains("- Modelo: COHERE 2.0 Q8_0"))
        assertTrue(md.contains("- Duração: 01:25"))
        assertTrue(md.contains("**00:00** — Primeira frase."))
        assertTrue(md.contains("**01:14** — Segunda frase."))

        val txt = ExportFormatter.formatPlainText(sampleEntity, sampleSegments)
        assertEquals("Primeira frase.\n\nSegunda frase.", txt)
    }
}
