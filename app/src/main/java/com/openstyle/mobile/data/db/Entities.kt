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

@Entity(tableName = "transcriptions")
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
