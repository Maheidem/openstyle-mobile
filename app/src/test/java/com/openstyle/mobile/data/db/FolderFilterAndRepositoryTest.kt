package com.openstyle.mobile.data.db

import androidx.room.Room
import com.openstyle.mobile.ui.accessibility.AccessibilityLabels
import com.openstyle.mobile.ui.screens.library.LibraryFilter
import com.openstyle.mobile.ui.screens.library.UNASSIGNED_FOLDER_FILTER
import com.openstyle.mobile.ui.screens.library.filterTranscriptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FolderFilterAndRepositoryTest {

    private lateinit var db: OpenstyleDatabase
    private lateinit var repo: TranscriptionRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            OpenstyleDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        repo = TranscriptionRepository(db.transcriptionDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun sanitizeFolderNameStripsSlashesCollapsesWhitespaceAndCapsLength() {
        assertNull(TranscriptionRepository.sanitizeFolderName("   "))
        assertNull(TranscriptionRepository.sanitizeFolderName("///"))
        assertEquals("Trabalho Produto", TranscriptionRepository.sanitizeFolderName("  Trabalho / Produto  "))
        assertEquals("Reuniões 2026", TranscriptionRepository.sanitizeFolderName("  Reuniões   2026 "))
        val longName = "A".repeat(80)
        assertEquals(40, TranscriptionRepository.sanitizeFolderName(longName)!!.length)
    }

    @Test
    fun folderColorKeyRoundTripsAndFallsBackToNeutral() {
        assertEquals(FolderColorKey.INDIGO, FolderColorKey.fromWire("indigo"))
        assertEquals(FolderColorKey.TEAL, FolderColorKey.fromWire("TEAL"))
        assertEquals(FolderColorKey.NEUTRAL, FolderColorKey.fromWire(null))
        assertEquals(FolderColorKey.NEUTRAL, FolderColorKey.fromWire("coral"))
        assertEquals(FolderColorKey.NEUTRAL, FolderColorKey.fromWire("unknown"))
    }

    @Test
    fun roomFolderCrudBulkMoveAndDeletePreservesRecordings() = runBlocking {
        val work = repo.createFolder("Trabalho", FolderColorKey.INDIGO)
        val study = repo.createFolder("Estudos", FolderColorKey.TEAL)
        assertNotNull(work)
        assertNotNull(study)
        // Duplicate name (case-insensitive) returns existing folder instead of duplicating
        val dup = repo.createFolder("trabalho", FolderColorKey.PLUM)
        assertEquals(work!!.id, dup!!.id)

        val r1 = repo.create(
            id = "rec-f1",
            title = "Standup de segunda",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )
        val r2 = repo.create(
            id = "rec-f2",
            title = "Aula de arquitetura",
            source = TranscriptionSource.IMPORT,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )
        val r3 = repo.create(
            id = "rec-f3",
            title = "Nota rápida",
            source = TranscriptionSource.LIVE,
            status = TranscriptionStatus.DONE,
            modelId = "cohere-q8",
            modelLabel = "Cohere 2.0",
            language = "pt",
            cleanStyle = true,
        )

        // Bulk move r1 + r2 into Trabalho
        repo.setTranscriptionsFolder(listOf(r1.id, r2.id), work.id)
        assertEquals(work.id, repo.getById(r1.id)!!.folderId)
        assertEquals(work.id, repo.getById(r2.id)!!.folderId)
        assertNull(repo.getById(r3.id)!!.folderId)

        // Move single recording r2 into Estudos
        repo.setTranscriptionFolder(r2.id, study!!.id)
        assertEquals(study.id, repo.getById(r2.id)!!.folderId)

        // Update folder name & color
        repo.updateFolder(work.id, "Trabalho / Equipe", FolderColorKey.BLUE)
        val renamed = repo.observeFolders().first().first { it.id == work.id }
        assertEquals("Trabalho Equipe", renamed.name)
        assertEquals(FolderColorKey.BLUE.wireKey, renamed.colorKey)

        // Deleting a folder MUST preserve recordings and clear their folderId (never cascade-delete)
        repo.deleteFolder(work.id)
        val remainingFolders = repo.observeFolders().first()
        assertEquals(listOf(study.id), remainingFolders.map { it.id })
        val survived = repo.getById(r1.id)
        assertNotNull("Recording must survive folder deletion", survived)
        assertNull("Recording folderId must be cleared after folder deletion", survived!!.folderId)
        assertEquals(study.id, repo.getById(r2.id)!!.folderId)
    }

    @Test
    fun filterTranscriptionsFiltersByFolderUnassignedCombinedAndSearchByFolderName() {
        val items = listOf(
            TranscriptionEntity(
                id = "a",
                title = "Revisão sprint",
                source = TranscriptionSource.LIVE,
                status = TranscriptionStatus.DONE,
                modelId = "m",
                modelLabel = "M",
                language = "pt",
                cleanStyle = true,
                isStarred = true,
                folderId = "f-work",
            ),
            TranscriptionEntity(
                id = "b",
                title = "Podcast engenharia",
                source = TranscriptionSource.IMPORT,
                status = TranscriptionStatus.DONE,
                modelId = "m",
                modelLabel = "M",
                language = "pt",
                cleanStyle = true,
                isStarred = false,
                folderId = "f-study",
            ),
            TranscriptionEntity(
                id = "c",
                title = "Lembrete mercado",
                source = TranscriptionSource.LIVE,
                status = TranscriptionStatus.DONE,
                modelId = "m",
                modelLabel = "M",
                language = "pt",
                cleanStyle = true,
                isStarred = false,
                folderId = null,
            ),
        )
        val folderNames = mapOf("f-work" to "Trabalho", "f-study" to "Estudos")

        // Filter by specific folder
        assertEquals(
            listOf("a"),
            filterTranscriptions(
                items = items,
                filter = LibraryFilter.ALL,
                selectedFolderId = "f-work",
                folderNamesById = folderNames,
            ).map { it.id },
        )

        // Filter by unassigned
        assertEquals(
            listOf("c"),
            filterTranscriptions(
                items = items,
                filter = LibraryFilter.ALL,
                selectedFolderId = UNASSIGNED_FOLDER_FILTER,
                folderNamesById = folderNames,
            ).map { it.id },
        )

        // Combined folder + STARRED filter
        assertTrue(
            filterTranscriptions(
                items = items,
                filter = LibraryFilter.STARRED,
                selectedFolderId = "f-study",
                folderNamesById = folderNames,
            ).isEmpty(),
        )
        assertEquals(
            listOf("a"),
            filterTranscriptions(
                items = items,
                filter = LibraryFilter.STARRED,
                selectedFolderId = "f-work",
                folderNamesById = folderNames,
            ).map { it.id },
        )

        // Search query matches folder name
        assertEquals(
            listOf("b"),
            filterTranscriptions(
                items = items,
                filter = LibraryFilter.ALL,
                folderNamesById = folderNames,
                searchQuery = "estudos",
            ).map { it.id },
        )
    }

    @Test
    fun accessibilityLabelsIncludeFolderNameAndSelectionMoveDescription() {
        val desc = AccessibilityLabels.libraryCardDescription(
            title = "Reunião semanal",
            durationLabel = "12:30",
            isStarred = true,
            tags = emptyList(),
            inSelectionMode = false,
            isSelected = false,
            folderName = "Trabalho",
        )
        assertTrue(desc.contains("pasta Trabalho"))
        assertEquals("Mover 1 gravação selecionada para pasta", AccessibilityLabels.selectionMoveActionDescription(1))
        assertEquals("Mover 3 gravações selecionadas para pasta", AccessibilityLabels.selectionMoveActionDescription(3))
    }
}
