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
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun delete(id: String) {
        val cur = dao.getById(id)
        if (cur?.audioPath != null) {
            runCatching { File(cur.audioPath).delete() }
        }
        dao.deleteById(id)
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
