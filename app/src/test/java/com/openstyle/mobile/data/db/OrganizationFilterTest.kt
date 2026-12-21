package com.openstyle.mobile.data.db

import com.openstyle.mobile.ui.screens.library.LibraryFilter
import com.openstyle.mobile.ui.screens.library.collectAvailableTags
import com.openstyle.mobile.ui.screens.library.filterTranscriptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizationFilterTest {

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
                    .sortedWith(
                        compareByDescending<TranscriptionEntity> { it.createdAt }
                            .thenBy { it.id },
                    )
            }

        override fun observeTrashed(): Flow<List<TranscriptionEntity>> =
            rows.map { map ->
                map.values
                    .filter { it.deletedAt != null }
                    .sortedByDescending { it.deletedAt }
            }

        override suspend fun getTrashed(): List<TranscriptionEntity> =
            rows.value.values.filter { it.deletedAt != null }

        override suspend fun getExpiredTrashed(cutoffMs: Long): List<TranscriptionEntity> =
            rows.value.values.filter { it.deletedAt != null && it.deletedAt <= cutoffMs }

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
    fun tagCodecNormalizesDeduplicatesAndRoundTripsJson() {
        assertNull(TagCodec.normalize("   "))
        assertNull(TagCodec.normalize("  ###  "))
        assertEquals("Trabalho", TagCodec.normalize("  #Trabalho  "))
        assertEquals("Reunião Semanal", TagCodec.normalize("  Reunião   Semanal "))

        val encoded = TagCodec.encode(
            listOf(
                "  Trabalho  ",
                "#trabalho",
                "   ",
                "Produto \"Alpha\"",
                "Ideias\\2026",
                "TRABALHO",
            ),
        )
        val decoded = TagCodec.decode(encoded)
        assertEquals(listOf("Trabalho", "Produto \"Alpha\"", "Ideias\\2026"), decoded)

        assertEquals("[]", TagCodec.encode(emptyList()))
        assertTrue(TagCodec.decode("[]").isEmpty())
        assertTrue(TagCodec.decode("").isEmpty())
        assertTrue(TagCodec.decode(null).isEmpty())
        assertTrue(TagCodec.decode("not-json").isEmpty())
    }

    @Test
    fun repositorySetStarredAndUpdateTagsPersistNormalizedValues() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)

        val item = repo.create(
            id = "rec-org-1",
            title = "Planejamento trimestral",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )
        assertFalse(item.isStarred)
        assertEquals("[]", item.tagsJson)

        val starTs = item.updatedAt + 1_000L
        repo.setStarred(item.id, isStarred = true, updatedAt = starTs)
        val starred = repo.getById(item.id)!!
        assertTrue(starred.isStarred)
        assertEquals(starTs, starred.updatedAt)

        val tagTs = starTs + 1_000L
        repo.updateTags(
            id = item.id,
            tags = listOf("  Trabalho ", "#trabalho", "Produto", "   ", "PRODUTO"),
            updatedAt = tagTs,
        )
        val tagged = repo.getById(item.id)!!
        assertEquals(listOf("Trabalho", "Produto"), TagCodec.decode(tagged.tagsJson))
        assertEquals(tagTs, tagged.updatedAt)

        repo.setStarred(item.id, isStarred = false, updatedAt = tagTs + 1_000L)
        assertFalse(repo.getById(item.id)!!.isStarred)
    }

    @Test
    fun libraryFilteringByStarAndTagIsNonDestructiveAndClearingRestoresAllNonTrashed() = runBlocking {
        val dao = FakeTranscriptionDao()
        val repo = TranscriptionRepository(dao)

        val a = repo.create(
            id = "a",
            title = "Daily equipe",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )
        val b = repo.create(
            id = "b",
            title = "Áudio cliente WhatsApp",
            source = TranscriptionSource.SHARE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )
        val c = repo.create(
            id = "c",
            title = "Ideias de roadmap",
            source = TranscriptionSource.IMPORT,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )
        val trashed = repo.create(
            id = "trashed",
            title = "Gravação apagada",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )

        repo.setStarred(a.id, true)
        repo.setStarred(c.id, true)
        repo.setStarred(trashed.id, true)

        repo.updateTags(a.id, listOf("Trabalho", "Equipe"))
        repo.updateTags(b.id, listOf("trabalho", "Cliente"))
        repo.updateTags(c.id, listOf("Produto", "Ideias"))
        repo.updateTags(trashed.id, listOf("Trabalho", "Apagada"))
        repo.softDelete(trashed.id)

        val storedBefore = repo.observeAll().first()
        assertEquals(setOf("a", "b", "c"), storedBefore.map { it.id }.toSet())

        // Filter by star
        val starredOnly = filterTranscriptions(storedBefore, filter = LibraryFilter.STARRED)
        assertEquals(setOf("a", "c"), starredOnly.map { it.id }.toSet())

        // Filter by tag (case-insensitive)
        val trabalhoOnly = filterTranscriptions(storedBefore, selectedTag = "TRABALHO")
        assertEquals(setOf("a", "b"), trabalhoOnly.map { it.id }.toSet())

        // Combined star + tag
        val starredTrabalho = filterTranscriptions(
            storedBefore,
            filter = LibraryFilter.STARRED,
            selectedTag = "Trabalho",
        )
        assertEquals(listOf("a"), starredTrabalho.map { it.id })

        // Search query matches tag names too
        val searchByTag = filterTranscriptions(storedBefore, searchQuery = "Cliente")
        assertEquals(listOf("b"), searchByTag.map { it.id })

        // Available tags ignore trashed recordings and deduplicate case-insensitively
        val allPlusTrashed = storedBefore + repo.getById(trashed.id)!!
        assertEquals(
            listOf("Cliente", "Equipe", "Ideias", "Produto", "Trabalho"),
            collectAvailableTags(allPlusTrashed),
        )

        // Clearing filters restores all non-trashed recordings and never mutates stored rows
        val cleared = filterTranscriptions(allPlusTrashed, filter = LibraryFilter.ALL, selectedTag = null, searchQuery = "")
        assertEquals(setOf("a", "b", "c"), cleared.map { it.id }.toSet())
        assertEquals(storedBefore, repo.observeAll().first())
    }
}
