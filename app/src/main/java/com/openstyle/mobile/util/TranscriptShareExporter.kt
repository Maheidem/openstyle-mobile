package com.openstyle.mobile.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.openstyle.mobile.data.db.SpeakerNameCodec
import com.openstyle.mobile.data.db.TranscriptSegmentEntity
import com.openstyle.mobile.data.db.TranscriptionEntity
import java.io.File

/**
 * Writes a recording's transcript to a file in the app cache and offers
 * it through the system share sheet (one file per recording). Only the
 * `cache/shared_md/` directory is exposed, via the FileProvider declared in
 * the manifest with [file_paths.xml].
 */
object TranscriptShareExporter {

    private const val CACHE_DIR = "shared_md"

    fun buildMarkdown(
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity> = emptyList(),
    ): String = ExportFormatter.formatMarkdown(entity, segments)

    /**
     * Shares [entity]'s transcript as a `.md` file. Returns false when the
     * transcript is blank or the file/intent could not be prepared; the caller
     * decides how to surface that.
     */
    fun shareTranscript(
        context: Context,
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity> = emptyList(),
    ): Boolean {
        if (entity.fullText.isBlank()) return false
        return shareFile(
            context = context,
            entity = entity,
            content = buildMarkdown(entity, segments),
            extension = "md",
            mimeType = "text/markdown",
        )
    }

    fun shareSrt(
        context: Context,
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity>,
    ): Boolean {
        if (segments.isEmpty()) return false
        return shareFile(
            context = context,
            entity = entity,
            content = ExportFormatter.formatSrt(
                segments = segments,
                speakerNames = SpeakerNameCodec.decode(entity.speakerNamesJson),
            ),
            extension = "srt",
            mimeType = "application/x-subrip",
        )
    }

    fun shareTxt(
        context: Context,
        entity: TranscriptionEntity,
        segments: List<TranscriptSegmentEntity> = emptyList(),
    ): Boolean {
        if (entity.fullText.isBlank()) return false
        return shareFile(
            context = context,
            entity = entity,
            content = ExportFormatter.formatPlainText(entity, segments),
            extension = "txt",
            mimeType = "text/plain",
        )
    }

    fun sharePlainText(context: Context, entity: TranscriptionEntity): Boolean {
        if (entity.fullText.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, entity.title)
                putExtra(Intent.EXTRA_TEXT, entity.fullText)
            }
            context.startActivity(Intent.createChooser(intent, "Compartilhar transcrição"))
        }.isSuccess
    }

    fun shareFile(
        context: Context,
        entity: TranscriptionEntity,
        content: String,
        extension: String,
        mimeType: String,
    ): Boolean {
        if (content.isBlank()) return false
        return runCatching {
            val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
            val safeTitle = entity.title.trim()
                .replace(Regex("[^\\p{L}\\p{N}]+"), "_")
                .trim('_')
                .take(48)
                .ifBlank { "transcricao" }
            val file = File(dir, "${safeTitle}_${entity.id.take(8)}.$extension")
            file.writeText(content)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, entity.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartilhar transcrição"))
        }.isSuccess
    }
}
