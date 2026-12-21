package com.openstyle.mobile.util

import com.openstyle.mobile.data.db.SpeakerNameCodec
import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.TranscriptionEntity
import java.util.Locale

/**
 * Pure-Kotlin export & clipboard formatter for Openstyle Mobile transcripts
 * (`.txt`, timestamped clipboard text, `.md`, and standard SubRip `.srt`).
 */
object ExportFormatter {
    fun formatClock(ms: Long): String {
        val totalSec = ms.coerceAtLeast(0L) / 1000L
        val hrs = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hrs > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatTimestampBracket(ms: Long): String = "[${formatClock(ms)}]"

    fun formatSrtTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hrs = clamped / 3_600_000L
        val mins = (clamped % 3_600_000L) / 60_000L
        val secs = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hrs, mins, secs, millis)
    }

    fun formatPlainText(
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity>,
    ): String {
        val speakerNames = SpeakerNameCodec.decode(entity.speakerNamesJson)
        val nonBlank = segments.filter { it.text.isNotBlank() }
        if (nonBlank.isEmpty()) return entity.fullText.trim()
        val hasSpeakers = nonBlank.any { it.speakerId != null }
        return if (hasSpeakers) {
            nonBlank.joinToString("\n\n") { seg ->
                val prefix = seg.speakerId?.let { "${SpeakerNameCodec.displayName(it, speakerNames)}: " } ?: ""
                "$prefix${seg.text.trim()}"
            }
        } else {
            nonBlank.joinToString("\n\n") { it.text.trim() }
        }
    }

    fun formatWithTimestamps(
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity>,
    ): String {
        val speakerNames = SpeakerNameCodec.decode(entity.speakerNamesJson)
        val nonBlank = segments.filter { it.text.isNotBlank() }
        if (nonBlank.isEmpty()) return entity.fullText.trim()
        return nonBlank.joinToString("\n\n") { seg ->
            val spk = seg.speakerId?.let { " ${SpeakerNameCodec.displayName(it, speakerNames)}:" } ?: ""
            "${formatTimestampBracket(seg.startMs)}$spk ${seg.text.trim()}"
        }
    }

    fun formatMarkdown(
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity>,
    ): String = buildString {
        val speakerNames = SpeakerNameCodec.decode(entity.speakerNamesJson)
        append("# ").append(entity.title.trim()).append("\n\n")
        if (entity.modelLabel.isNotBlank()) {
            append("- Modelo: ").append(entity.modelLabel).append('\n')
        }
        if (entity.language.isNotBlank()) {
            append("- Idioma: ").append(entity.language.uppercase(Locale.US)).append('\n')
        }
        if (entity.durationMs > 0L) {
            append("- Duração: ").append(formatClock(entity.durationMs)).append('\n')
        }
        append('\n')
        val nonBlank = segments.filter { it.text.isNotBlank() }
        if (nonBlank.isNotEmpty()) {
            nonBlank.forEachIndexed { idx, seg ->
                if (idx > 0) append("\n\n")
                val spk = seg.speakerId?.let { " · ${SpeakerNameCodec.displayName(it, speakerNames)}" } ?: ""
                append("**").append(formatClock(seg.startMs)).append(spk).append("** — ").append(seg.text.trim())
            }
        } else {
            append(entity.fullText.trim())
        }
        append('\n')
    }

    fun formatSrt(
        segments: List<TranscriptSegmentEntity>,
        speakerNames: Map<Int, String> = emptyMap(),
    ): String {
        val nonBlank = segments.filter { it.text.isNotBlank() }
        if (nonBlank.isEmpty()) return ""
        return buildString {
            nonBlank.forEachIndexed { idx, seg ->
                val start = seg.startMs.coerceAtLeast(0L)
                val end = seg.endMs.coerceAtLeast(start + 200L)
                if (idx > 0) append("\n\n")
                append(idx + 1).append('\n')
                append(formatSrtTimestamp(start))
                append(" --> ")
                append(formatSrtTimestamp(end))
                append('\n')
                val prefix = seg.speakerId?.let { "${SpeakerNameCodec.displayName(it, speakerNames)}: " } ?: ""
                append(prefix).append(seg.text.trim())
            }
            append('\n')
        }
    }
}
