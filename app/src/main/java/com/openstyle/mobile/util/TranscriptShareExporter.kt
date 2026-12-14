package com.openstyle.mobile.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.openstyle.mobile.data.db.TranscriptionEntity
import java.io.File

/**
 * Writes a recording's transcript to a Markdown file in the app cache and offers
 * it through the system share sheet (one file per recording). Only the
 * `cache/shared_md/` directory is exposed, via the FileProvider declared in
 * the manifest with [file_paths.xml].
 */
object TranscriptShareExporter {

    private const val CACHE_DIR = "shared_md"

    fun buildMarkdown(entity: TranscriptionEntity): String =
        ExportFormatter.formatMarkdown(entity, emptyList())

    /**
     * Shares [entity]'s transcript as a `.md` file. Returns false when the
     * transcript is blank or the file/intent could not be prepared; the caller
     * decides how to surface that.
     */
    fun shareTranscript(context: Context, entity: TranscriptionEntity): Boolean {
        if (entity.fullText.isBlank()) return false
        return runCatching {
            val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
            val safeTitle = entity.title.trim()
                .replace(Regex("[^\\p{L}\\p{N}]+"), "_")
                .trim('_')
                .take(48)
                .ifBlank { "transcricao" }
            val file = File(dir, "${safeTitle}_${entity.id.take(8)}.md")
            file.writeText(buildMarkdown(entity))
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/markdown"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, entity.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartilhar transcrição"))
        }.isSuccess
    }
}
