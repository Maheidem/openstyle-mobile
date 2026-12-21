package com.openstyle.mobile.data.db

import com.openstyle.mobile.asr.WordTimestamp
import com.openstyle.mobile.audio.WavWriter
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID

class TranscriptionRepository(
    private val dao: TranscriptionDao,
) {
    fun observeAll(query: String = ""): Flow<List<TranscriptionEntity>> = dao.observeAll(query.trim())

    fun observeTrashed(): Flow<List<TranscriptionEntity>> = dao.observeTrashed()

    fun observeById(id: String): Flow<TranscriptionEntity?> = dao.observeById(id)

    fun observeSegments(id: String): Flow<List<TranscriptSegmentEntity>> = dao.observeSegments(id)

    suspend fun getById(id: String): TranscriptionEntity? = dao.getById(id)

    suspend fun create(
        title: String,
        source: String,
        status: String,
        modelId: String,
        modelLabel: String,
        language: String,
        cleanStyle: Boolean,
        audioPath: String? = null,
        id: String = UUID.randomUUID().toString(),
    ): TranscriptionEntity {
        val now = System.currentTimeMillis()
        val entity = TranscriptionEntity(
            id = id,
            title = title,
            source = source,
            status = status,
            audioPath = audioPath,
            modelId = modelId,
            modelLabel = modelLabel,
            language = language,
            cleanStyle = cleanStyle,
            createdAt = now,
            updatedAt = now,
        )
        dao.insertTranscription(entity)
        return entity
    }

    suspend fun update(entity: TranscriptionEntity) {
        dao.updateTranscription(entity.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateTitle(id: String, newTitle: String) {
        val cur = dao.getById(id) ?: return
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty() && trimmed != cur.title) {
            dao.updateTranscription(cur.copy(title = trimmed, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setStarred(
        id: String,
        isStarred: Boolean,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        dao.setStarred(id = id, isStarred = isStarred, updatedAt = updatedAt)
    }

    suspend fun updateTags(
        id: String,
        tags: List<String>,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        val encoded = TagCodec.encode(tags)
        dao.updateTags(id = id, tagsJson = encoded, updatedAt = updatedAt)
    }

    suspend fun getSegmentsOnce(transcriptionId: String): List<TranscriptSegmentEntity> =
        dao.getSegmentsOnce(transcriptionId)

    suspend fun applyDiarization(
        transcriptionId: String,
        diarizedSegments: List<TranscriptSegmentEntity>,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        dao.deleteSegmentsFor(transcriptionId)
        if (diarizedSegments.isNotEmpty()) {
            dao.insertSegments(diarizedSegments.map { it.copy(id = 0L, transcriptionId = transcriptionId) })
        }
        val joined = diarizedSegments.map { it.text }.filter { it.isNotBlank() }.joinToString("\n\n")
        dao.updateFullText(id = transcriptionId, fullText = joined, updatedAt = updatedAt)
    }

    suspend fun updateSpeakerName(
        transcriptionId: String,
        speakerId: Int,
        newName: String,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        val cur = dao.getById(transcriptionId) ?: return
        val map = SpeakerNameCodec.decode(cur.speakerNamesJson).toMutableMap()
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed.equals(SpeakerNameCodec.defaultLabel(speakerId), ignoreCase = true)) {
            map.remove(speakerId)
        } else {
            map[speakerId] = trimmed
        }
        dao.updateSpeakerNames(
            id = transcriptionId,
            speakerNamesJson = SpeakerNameCodec.encode(map),
            updatedAt = updatedAt,
        )
    }

    suspend fun clearDiarization(
        transcriptionId: String,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        dao.clearSegmentSpeakers(transcriptionId)
        dao.updateSpeakerNames(id = transcriptionId, speakerNamesJson = "{}", updatedAt = updatedAt)
    }

    suspend fun appendSegment(
        transcriptionId: String,
        chunkIndex: Int,
        startMs: Long,
        endMs: Long,
        text: String,
        words: List<WordTimestamp>,
        completedChunks: Int? = null,
        totalChunks: Int? = null,
    ) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            dao.insertSegment(
                TranscriptSegmentEntity(
                    transcriptionId = transcriptionId,
                    chunkIndex = chunkIndex,
                    startMs = startMs,
                    endMs = endMs,
                    text = clean,
                    wordsJson = WordTimestampCodec.encode(words),
                ),
            )
        }
        val cur = dao.getById(transcriptionId) ?: return
        val segments = dao.getSegments(transcriptionId)
        val joined = segments.map { it.text }.filter { it.isNotBlank() }.joinToString("\n\n")
        dao.updateTranscription(
            cur.copy(
                fullText = joined,
                completedChunks = completedChunks ?: cur.completedChunks,
                totalChunks = totalChunks ?: cur.totalChunks,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateSegmentText(
        transcriptionId: String,
        segmentId: Long,
        newText: String,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return
        dao.updateSegmentText(segmentId = segmentId, text = trimmed, isEdited = true)
        val segments = dao.getSegmentsOnce(transcriptionId)
        val joined = segments.map { it.text }.filter { it.isNotBlank() }.joinToString("\n\n")
        dao.updateFullText(
            id = transcriptionId,
            fullText = joined,
            updatedAt = updatedAt,
        )
    }

    suspend fun clearSegmentsForRetranscribe(
        id: String,
        modelId: String,
        modelLabel: String,
        language: String,
        cleanStyle: Boolean,
    ) {
        dao.deleteSegmentsFor(id)
        val cur = dao.getById(id) ?: return
        dao.updateTranscription(
            cur.copy(
                status = TranscriptionStatus.QUEUED,
                modelId = modelId,
                modelLabel = modelLabel,
                language = language,
                cleanStyle = cleanStyle,
                fullText = "",
                completedChunks = 0,
                totalChunks = 0,
                rtf = null,
                errorMessage = null,
                speakerNamesJson = "{}",
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun delete(id: String) {
        softDelete(id)
    }

    suspend fun softDelete(id: String, deletedAt: Long = System.currentTimeMillis()) {
        dao.softDelete(id, deletedAt)
    }

    suspend fun restore(id: String) {
        dao.restore(id, System.currentTimeMillis())
    }

    suspend fun permanentlyDelete(id: String) {
        val cur = dao.getById(id)
        if (!cur?.audioPath.isNullOrBlank()) {
            runCatching { File(cur!!.audioPath!!).delete() }
        }
        dao.deleteById(id)
    }

    suspend fun emptyTrash(): Int {
        val trashed = dao.getTrashed()
        for (item in trashed) {
            if (!item.audioPath.isNullOrBlank()) {
                runCatching { File(item.audioPath).delete() }
            }
            dao.deleteById(item.id)
        }
        return trashed.size
    }

    suspend fun purgeExpiredTrash(
        nowMs: Long = System.currentTimeMillis(),
        retentionDays: Int = DEFAULT_TRASH_RETENTION_DAYS,
    ): Int {
        val cutoffMs = nowMs - retentionDays * MILLIS_PER_DAY
        val expired = dao.getExpiredTrashed(cutoffMs)
        for (item in expired) {
            if (!item.audioPath.isNullOrBlank()) {
                runCatching { File(item.audioPath).delete() }
            }
            dao.deleteById(item.id)
        }
        return expired.size
    }

    companion object {
        const val DEFAULT_TRASH_RETENTION_DAYS = 30
        const val MILLIS_PER_DAY = 86_400_000L
    }

    suspend fun recoverInterruptedOnStartup(): Int {
        val stale = dao.getInterruptedCandidates()
        for (item in stale) {
            var repairedDurationMs = item.durationMs
            val path = item.audioPath
            if (!path.isNullOrBlank()) {
                val wav = File(path)
                if (wav.exists() && wav.length() >= 44L) {
                    val repaired = runCatching { WavWriter.repairHeaderIfTruncated(wav) }.getOrNull()
                    if (repaired != null && repaired > 0L) {
                        repairedDurationMs = repaired
                    }
                }
            }
            dao.updateTranscription(
                item.copy(
                    status = TranscriptionStatus.INTERRUPTED,
                    durationMs = repairedDurationMs,
                    errorMessage = "Processo interrompido antes da conclusão. Você pode ouvir o áudio salvo ou retranscrever.",
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
        return stale.size
    }
}
