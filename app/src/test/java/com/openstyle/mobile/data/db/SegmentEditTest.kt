package com.openstyle.mobile.data.db

import com.openstyle.mobile.asr.WordTimestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentEditTest {

    private class FakeTranscriptionDao : TranscriptionDao {
        private val rows = MutableStateFlow<Map<String, TranscriptionEntity>>(emptyMap())
        private val segments = MutableStateFlow<List<TranscriptSegmentEntity>>(emptyList())

        override fun observeAll(query: String): Flow<List<TranscriptionEntity>> =
            rows.map { map ->
                map.values
                    .filter { it.deletedAt == null }
                    .filter {
                        query.isEmpty() ||
                            it.title.contains(query, ignoreCase = true) ||
                            it.fullText.contains(query, ignoreCase = true)
                    }
                    .sortedByDescending { it.createdAt }
            }

        override fun observeTrashed(): Flow<List<TranscriptionEntity>> =
            rows.map { map ->
                map.values
                    .filter { it.deletedAt != null }
                    .sortedByDescending { it.deletedAt }
            }

        override suspend fun getTrashed(): List<TranscriptionEntity> =
            rows.value.values
                .filter { it.deletedAt != null }
                .sortedByDescending { it.deletedAt }

        override suspend fun getExpiredTrashed(cutoffMs: Long): List<TranscriptionEntity> =
            rows.value.values
                .filter { it.deletedAt != null && it.deletedAt <= cutoffMs }

        override fun observeById(id: String): Flow<TranscriptionEntity?> =
            rows.map { it[id] }

        override suspend fun getById(id: String): TranscriptionEntity? = rows.value[id]

        override fun observeSegments(transcriptionId: String): Flow<List<TranscriptSegmentEntity>> =
            segments.map { list ->
                list.filter { it.transcriptionId == transcriptionId }
                    .sortedWith(compareBy({ it.chunkIndex }, { it.id }))
            }

        override suspend fun getSegments(transcriptionId: String): List<TranscriptSegmentEntity> =
            segments.value.filter { it.transcriptionId == transcriptionId }
                .sortedWith(compareBy({ it.chunkIndex }, { it.id }))

        override suspend fun getSegmentsOnce(transcriptionId: String): List<TranscriptSegmentEntity> =
            getSegments(transcriptionId)

        override suspend fun updateSegmentText(segmentId: Long, text: String, isEdited: Boolean) {
            segments.value = segments.value.map { seg ->
                if (seg.id == segmentId) seg.copy(text = text, isEdited = isEdited) else seg
            }
        }

        override suspend fun updateFullText(id: String, fullText: String, updatedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(fullText = fullText, updatedAt = updatedAt))
        }

        override suspend fun setStarred(id: String, isStarred: Boolean, updatedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(isStarred = isStarred, updatedAt = updatedAt))
        }

        override suspend fun updateTags(id: String, tagsJson: String, updatedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(tagsJson = tagsJson, updatedAt = updatedAt))
        }

        override suspend fun updateSpeakerNames(id: String, speakerNamesJson: String, updatedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(speakerNamesJson = speakerNamesJson, updatedAt = updatedAt))
        }

        override suspend fun clearSegmentSpeakers(transcriptionId: String) {
            segments.value = segments.value.map { seg ->
                if (seg.transcriptionId == transcriptionId) seg.copy(speakerId = null) else seg
            }
        }

        override suspend fun getInterruptedCandidates(): List<TranscriptionEntity> =
            rows.value.values.filter {
                it.deletedAt == null && TranscriptionStatus.isInProgress(it.status)
            }

        override suspend fun insertTranscription(entity: TranscriptionEntity) {
            rows.value = rows.value + (entity.id to entity)
        }

        override suspend fun updateTranscription(entity: TranscriptionEntity) {
            rows.value = rows.value + (entity.id to entity)
        }

        override suspend fun insertSegment(segment: TranscriptSegmentEntity): Long {
            val nextId = (segments.value.maxOfOrNull { it.id } ?: 0L) + 1L
            segments.value = segments.value + segment.copy(id = nextId)
            return nextId
        }

        override suspend fun insertSegments(segments: List<TranscriptSegmentEntity>) {
            segments.forEach { insertSegment(it) }
        }

        override suspend fun deleteSegmentsFor(transcriptionId: String) {
            segments.value = segments.value.filterNot { it.transcriptionId == transcriptionId }
        }

        override suspend fun softDelete(id: String, deletedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(deletedAt = deletedAt, updatedAt = deletedAt))
        }

        override suspend fun restore(id: String, updatedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(deletedAt = null, updatedAt = updatedAt))
        }

        override suspend fun deleteById(id: String) {
            rows.value = rows.value - id
            deleteSegmentsFor(id)
        }

        private val folders = MutableStateFlow<Map<String, FolderEntity>>(emptyMap())

        override fun observeFolders(): Flow<List<FolderEntity>> =
            folders.map { it.values.sortedBy { f -> f.name.lowercase() } }

        override suspend fun getFolderById(id: String): FolderEntity? = folders.value[id]

        override suspend fun findFolderByNameIgnoreCase(name: String): FolderEntity? =
            folders.value.values.firstOrNull { it.name.equals(name, ignoreCase = true) }

        override suspend fun insertFolder(folder: FolderEntity) {
            folders.value = folders.value + (folder.id to folder)
        }

        override suspend fun updateFolder(folder: FolderEntity) {
            folders.value = folders.value + (folder.id to folder)
        }

        override suspend fun deleteFolderById(folderId: String) {
            folders.value = folders.value - folderId
        }

        override suspend fun unassignFolder(folderId: String, updatedAt: Long) {
            rows.value = rows.value.mapValues { (_, v) ->
                if (v.folderId == folderId) v.copy(folderId = null, updatedAt = updatedAt) else v
            }
        }

        override suspend fun setFolderId(id: String, folderId: String?, updatedAt: Long) {
            val cur = rows.value[id] ?: return
            rows.value = rows.value + (id to cur.copy(folderId = folderId, updatedAt = updatedAt))
        }

        override suspend fun setFolderIdForIds(ids: List<String>, folderId: String?, updatedAt: Long) {
            val set = ids.toSet()
            rows.value = rows.value.mapValues { (k, v) ->
                if (k in set) v.copy(folderId = folderId, updatedAt = updatedAt) else v
            }
        }
    }

    @Test
    fun updateSegmentTextUpdatesTextSetsEditedPreservesWordsAndRecomputesFullText() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)

        val created = repo.create(
            id = "rec-edit-1",
            title = "Reunião de produto",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )

        val firstWords = listOf(
            WordTimestamp(0L, 220L, "Bom"),
            WordTimestamp(230L, 480L, "dia"),
        )
        val secondWords = listOf(
            WordTimestamp(1000L, 1300L, "Vamos"),
            WordTimestamp(1320L, 1850L, "começar"),
        )

        repo.appendSegment(
            transcriptionId = created.id,
            chunkIndex = 0,
            startMs = 0L,
            endMs = 500L,
            text = "Bom dia",
            words = firstWords,
        )
        repo.appendSegment(
            transcriptionId = created.id,
            chunkIndex = 1,
            startMs = 1000L,
            endMs = 1900L,
            text = "Vamos começar",
            words = secondWords,
        )

        val beforeSegments = repo.observeSegments(created.id).first()
        assertEquals(2, beforeSegments.size)
        val firstSeg = beforeSegments[0]
        val secondSeg = beforeSegments[1]
        assertFalse(firstSeg.isEdited)
        assertFalse(secondSeg.isEdited)
        val originalWordsJson = firstSeg.wordsJson
        val beforeUpdatedAt = repo.getById(created.id)!!.updatedAt
        val editTimestamp = beforeUpdatedAt + 5_000L

        repo.updateSegmentText(
            transcriptionId = created.id,
            segmentId = firstSeg.id,
            newText = "  Bom dia a todos!  ",
            updatedAt = editTimestamp,
        )

        val afterSegments = repo.observeSegments(created.id).first()
        val updatedFirst = afterSegments[0]
        val untouchedSecond = afterSegments[1]

        assertEquals("Bom dia a todos!", updatedFirst.text)
        assertTrue("Edited segment must be flagged with isEdited = true", updatedFirst.isEdited)
        assertEquals("Word alignment JSON must be preserved for provenance", originalWordsJson, updatedFirst.wordsJson)
        assertFalse("Unedited sibling segment must remain isEdited = false", untouchedSecond.isEdited)
        assertEquals("Vamos começar", untouchedSecond.text)

        val updatedParent = repo.getById(created.id)
        assertNotNull(updatedParent)
        assertEquals("Bom dia a todos!\n\nVamos começar", updatedParent!!.fullText)
        assertEquals(editTimestamp, updatedParent.updatedAt)
        assertTrue(updatedParent.updatedAt > beforeUpdatedAt)
    }

    @Test
    fun updateSegmentTextIgnoresBlankInputWithoutMutatingSegmentOrParent() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)

        val created = repo.create(
            id = "rec-edit-blank",
            title = "Nota rápida",
            source = TranscriptionSource.IMPORT,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )

        val words = listOf(WordTimestamp(0L, 450L, "Original"))
        repo.appendSegment(
            transcriptionId = created.id,
            chunkIndex = 0,
            startMs = 0L,
            endMs = 500L,
            text = "Texto original",
            words = words,
        )

        val segBefore = repo.observeSegments(created.id).first().single()
        val parentBefore = repo.getById(created.id)!!

        repo.updateSegmentText(
            transcriptionId = created.id,
            segmentId = segBefore.id,
            newText = "    \n\t  ",
            updatedAt = parentBefore.updatedAt + 10_000L,
        )

        val segAfter = repo.observeSegments(created.id).first().single()
        val parentAfter = repo.getById(created.id)!!

        assertEquals("Texto original", segAfter.text)
        assertFalse("Blank edit must not flip isEdited", segAfter.isEdited)
        assertEquals(segBefore.wordsJson, segAfter.wordsJson)
        assertEquals("Texto original", parentAfter.fullText)
        assertEquals(parentBefore.updatedAt, parentAfter.updatedAt)
    }
}
