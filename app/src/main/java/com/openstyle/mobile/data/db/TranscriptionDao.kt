package com.openstyle.mobile.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptionDao {
    @Query(
        """
        SELECT * FROM transcriptions
        WHERE deletedAt IS NULL
          AND (:query = '' OR title LIKE '%' || :query || '%' OR fullText LIKE '%' || :query || '%')
        ORDER BY createdAt DESC
        """,
    )
    fun observeAll(query: String = ""): Flow<List<TranscriptionEntity>>

    @Query("SELECT * FROM transcriptions WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashed(): Flow<List<TranscriptionEntity>>

    @Query("SELECT * FROM transcriptions WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    suspend fun getTrashed(): List<TranscriptionEntity>

    @Query("SELECT * FROM transcriptions WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoffMs")
    suspend fun getExpiredTrashed(cutoffMs: Long): List<TranscriptionEntity>

    @Query("SELECT * FROM transcriptions WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<TranscriptionEntity?>

    @Query("SELECT * FROM transcriptions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TranscriptionEntity?

    @Query("SELECT * FROM transcript_segments WHERE transcriptionId = :transcriptionId ORDER BY chunkIndex ASC, id ASC")
    fun observeSegments(transcriptionId: String): Flow<List<TranscriptSegmentEntity>>

    @Query("SELECT * FROM transcript_segments WHERE transcriptionId = :transcriptionId ORDER BY chunkIndex ASC, id ASC")
    suspend fun getSegments(transcriptionId: String): List<TranscriptSegmentEntity>

    @Query("SELECT * FROM transcript_segments WHERE transcriptionId = :transcriptionId ORDER BY chunkIndex ASC, id ASC")
    suspend fun getSegmentsOnce(transcriptionId: String): List<TranscriptSegmentEntity>

    @Query("UPDATE transcript_segments SET text = :text, isEdited = :isEdited WHERE id = :segmentId")
    suspend fun updateSegmentText(segmentId: Long, text: String, isEdited: Boolean = true)

    @Query("UPDATE transcriptions SET fullText = :fullText, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateFullText(id: String, fullText: String, updatedAt: Long)

    @Query("UPDATE transcriptions SET isStarred = :isStarred, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setStarred(id: String, isStarred: Boolean, updatedAt: Long)

    @Query("UPDATE transcriptions SET tagsJson = :tagsJson, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTags(id: String, tagsJson: String, updatedAt: Long)

    @Query("UPDATE transcriptions SET speakerNamesJson = :speakerNamesJson, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSpeakerNames(id: String, speakerNamesJson: String, updatedAt: Long)

    @Query("UPDATE transcript_segments SET speakerId = NULL WHERE transcriptionId = :transcriptionId")
    suspend fun clearSegmentSpeakers(transcriptionId: String)

    @Query("SELECT * FROM transcriptions WHERE deletedAt IS NULL AND status IN ('queued', 'recording', 'decoding', 'transcribing')")
    suspend fun getInterruptedCandidates(): List<TranscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranscription(entity: TranscriptionEntity)

    @Update
    suspend fun updateTranscription(entity: TranscriptionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(segment: TranscriptSegmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<TranscriptSegmentEntity>)

    @Query("DELETE FROM transcript_segments WHERE transcriptionId = :transcriptionId")
    suspend fun deleteSegmentsFor(transcriptionId: String)

    @Query("UPDATE transcriptions SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("UPDATE transcriptions SET deletedAt = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun restore(id: String, updatedAt: Long)

    @Query("DELETE FROM transcriptions WHERE id = :id")
    suspend fun deleteById(id: String)

    // --- Folders / Collections ---

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findFolderByNameIgnoreCase(name: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity)

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: String)

    @Query("UPDATE transcriptions SET folderId = NULL, updatedAt = :updatedAt WHERE folderId = :folderId")
    suspend fun unassignFolder(folderId: String, updatedAt: Long)

    @Transaction
    suspend fun deleteFolderAndUnassign(folderId: String, updatedAt: Long) {
        unassignFolder(folderId = folderId, updatedAt = updatedAt)
        deleteFolderById(folderId = folderId)
    }

    @Query("UPDATE transcriptions SET folderId = :folderId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFolderId(id: String, folderId: String?, updatedAt: Long)

    @Query("UPDATE transcriptions SET folderId = :folderId, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun setFolderIdForIds(ids: List<String>, folderId: String?, updatedAt: Long)
}
