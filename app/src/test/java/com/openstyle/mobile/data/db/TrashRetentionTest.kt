package com.openstyle.mobile.data.db

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrashRetentionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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

    private fun newAudioFile(name: String): File =
        tempFolder.newFile(name).apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

    private suspend fun seedItem(
        repo: TranscriptionRepository,
        id: String,
        title: String,
        audioFile: File,
    ): TranscriptionEntity =
        repo.create(
            id = id,
            title = title,
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
            audioPath = audioFile.absolutePath,
        )

    @Test
    fun softDeleteSetsDeletedAtAndPreservesAudioFile() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)
        val audio = newAudioFile("soft-delete.wav")
        seedItem(repo, "rec-1", "Reunião semanal", audio)

        repo.delete("rec-1")

        val stored = repo.getById("rec-1")
        assertNotNull(stored)
        assertNotNull(stored!!.deletedAt)
        assertTrue("Audio file must remain on disk after soft-delete", audio.exists())
        assertTrue(repo.observeAll().first().isEmpty())
        assertEquals(listOf("rec-1"), repo.observeTrashed().first().map { it.id })
    }

    @Test
    fun restoreClearsDeletedAtAndReturnsItemToLibrary() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)
        val audio = newAudioFile("restore.wav")
        seedItem(repo, "rec-restore", "Entrevista cliente", audio)

        repo.delete("rec-restore")
        assertEquals(1, repo.observeTrashed().first().size)
        assertTrue(repo.observeAll().first().isEmpty())

        repo.restore("rec-restore")

        val restored = repo.getById("rec-restore")
        assertNotNull(restored)
        assertNull(restored!!.deletedAt)
        assertTrue("Audio file must remain intact after restore", audio.exists())
        assertEquals(listOf("rec-restore"), repo.observeAll().first().map { it.id })
        assertTrue(repo.observeTrashed().first().isEmpty())
    }

    @Test
    fun purgeExpiredTrashRemovesOnlyItemsOlderThan30Days() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)
        val nowMs = 1_800_000_000_000L
        val dayMs = TranscriptionRepository.MILLIS_PER_DAY

        val expiredAudio = newAudioFile("expired.wav")
        val youngAudio = newAudioFile("young.wav")
        val activeAudio = newAudioFile("active.wav")

        seedItem(repo, "expired-31d", "Antiga na lixeira", expiredAudio)
        seedItem(repo, "young-29d", "Recente na lixeira", youngAudio)
        seedItem(repo, "active-item", "Ativa na biblioteca", activeAudio)

        repo.softDelete("expired-31d", deletedAt = nowMs - 31L * dayMs)
        repo.softDelete("young-29d", deletedAt = nowMs - 29L * dayMs)

        val purgedCount = repo.purgeExpiredTrash(nowMs = nowMs, retentionDays = 30)

        assertEquals(1, purgedCount)
        assertNull(repo.getById("expired-31d"))
        assertFalse("Expired audio file must be deleted on purge", expiredAudio.exists())

        val keptTrashed = repo.getById("young-29d")
        assertNotNull(keptTrashed)
        assertNotNull(keptTrashed!!.deletedAt)
        assertTrue("Younger trashed audio file must stay intact", youngAudio.exists())

        val keptActive = repo.getById("active-item")
        assertNotNull(keptActive)
        assertNull(keptActive!!.deletedAt)
        assertTrue("Active audio file must stay intact", activeAudio.exists())
    }

    @Test
    fun permanentlyDeleteRemovesDbRowAndAudioFile() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)
        val audio = newAudioFile("perm-delete.wav")
        seedItem(repo, "rec-perm", "Apagar para sempre", audio)

        repo.softDelete("rec-perm")
        assertTrue(audio.exists())

        repo.permanentlyDelete("rec-perm")

        assertNull(repo.getById("rec-perm"))
        assertFalse("Audio file must be removed on permanent delete", audio.exists())
        assertTrue(repo.observeTrashed().first().isEmpty())
    }

    @Test
    fun emptyTrashRemovesAllTrashedItemsWithoutAffectingActiveItems() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)
        val trash1Audio = newAudioFile("trash1.wav")
        val trash2Audio = newAudioFile("trash2.wav")
        val activeAudio = newAudioFile("active-keep.wav")

        seedItem(repo, "t1", "Lixo 1", trash1Audio)
        seedItem(repo, "t2", "Lixo 2", trash2Audio)
        seedItem(repo, "a1", "Ativa", activeAudio)

        repo.delete("t1")
        repo.delete("t2")

        val removed = repo.emptyTrash()

        assertEquals(2, removed)
        assertNull(repo.getById("t1"))
        assertNull(repo.getById("t2"))
        assertFalse(trash1Audio.exists())
        assertFalse(trash2Audio.exists())

        assertNotNull(repo.getById("a1"))
        assertTrue(activeAudio.exists())
        assertEquals(listOf("a1"), repo.observeAll().first().map { it.id })
        assertTrue(repo.observeTrashed().first().isEmpty())
    }
}
