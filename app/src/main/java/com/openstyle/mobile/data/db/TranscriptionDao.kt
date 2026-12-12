package com.openstyle.mobile.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptionDao {
    @Query(
        """
        SELECT * FROM transcriptions
        WHERE (:query = '' OR title LIKE '%' || :query || '%' OR fullText LIKE '%' || :query || '%')
        ORDER BY createdAt DESC
        """,
    )
    fun observeAll(query: String = ""): Flow<List<TranscriptionEntity>>

    @Query("SELECT * FROM transcriptions WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<TranscriptionEntity?>

    @Query("SELECT * FROM transcriptions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TranscriptionEntity?

    @Query("SELECT * FROM transcript_segments WHERE transcriptionId = :transcriptionId ORDER BY chunkIndex ASC, id ASC")
    fun observeSegments(transcriptionId: String): Flow<List<TranscriptSegmentEntity>>

    @Query("SELECT * FROM transcript_segments WHERE transcriptionId = :transcriptionId ORDER BY chunkIndex ASC, id ASC")
    suspend fun getSegments(transcriptionId: String): List<TranscriptSegmentEntity>

    @Query("SELECT * FROM transcriptions WHERE status IN ('queued', 'recording', 'decoding', 'transcribing')")
    suspend fun getInterruptedCandidates(): List<TranscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranscription(entity: TranscriptionEntity)

    @Update
    suspend fun updateTranscription(entity: TranscriptionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(segment: TranscriptSegmentEntity): Long

    @Query("DELETE FROM transcript_segments WHERE transcriptionId = :transcriptionId")
    suspend fun deleteSegmentsFor(transcriptionId: String)

    @Query("DELETE FROM transcriptions WHERE id = :id")
    suspend fun deleteById(id: String)
}
