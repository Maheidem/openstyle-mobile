package com.openstyle.mobile.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object TranscriptionStatus {
    const val QUEUED = "queued"
    const val RECORDING = "recording"
    const val DECODING = "decoding"
    const val TRANSCRIBING = "transcribing"
    const val DONE = "done"
    const val INTERRUPTED = "interrupted"
    const val FAILED = "failed"
    const val CANCELLED = "cancelled"

    fun isInProgress(status: String): Boolean =
        status == QUEUED || status == RECORDING || status == DECODING || status == TRANSCRIBING
}

object TranscriptionSource {
    const val LIVE = "live"
    const val IMPORT = "import"
    const val SHARE = "share"
}

/**
 * Editorial folder color keys — strictly reuses WCAG AA tokens from OpenstyleTheme.colors
 * (mutedForeground, ring, speaker1..speaker4) and NEVER uses Coral Fence colors.
 */
enum class FolderColorKey(
    val wireKey: String,
    val labelPtBr: String,
) {
    NEUTRAL("neutral", "Neutro"),
    BLUE("blue", "Azul"),
    INDIGO("indigo", "Índigo"),
    TEAL("teal", "Verde-água"),
    PLUM("plum", "Ameixa"),
    OCHRE("ochre", "Ocre");

    companion object {
        fun fromWire(raw: String?): FolderColorKey =
            entries.firstOrNull { it.wireKey.equals(raw?.trim(), ignoreCase = true) } ?: NEUTRAL
    }
}

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorKey: String = FolderColorKey.NEUTRAL.wireKey,
    val parentId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "transcriptions",
    indices = [Index(value = ["folderId"], name = "index_transcriptions_folderId")],
)
data class TranscriptionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val source: String,
    val status: String,
    val audioPath: String? = null,
    val durationMs: Long = 0L,
    val modelId: String = "",
    val modelLabel: String = "",
    val language: String = "auto",
    val cleanStyle: Boolean = true,
    val fullText: String = "",
    val completedChunks: Int = 0,
    val totalChunks: Int = 0,
    val rtf: Double? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val isStarred: Boolean = false,
    val tagsJson: String = "[]",
    val speakerNamesJson: String = "{}",
    val folderId: String? = null,
)

@Entity(
    tableName = "transcript_segments",
    foreignKeys = [
        ForeignKey(
            entity = TranscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transcriptionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["transcriptionId", "chunkIndex"])],
)
data class TranscriptSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val transcriptionId: String,
    val chunkIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val wordsJson: String = "[]",
    val isEdited: Boolean = false,
    val speakerId: Int? = null,
)
