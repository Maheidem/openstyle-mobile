package com.openstyle.mobile.ui.screens.library

import com.openstyle.mobile.data.db.TagCodec
import com.openstyle.mobile.data.db.TranscriptionEntity
import com.openstyle.mobile.data.db.TranscriptionSource

enum class LibraryFilter {
    ALL,
    LIVE,
    IMPORTED,
    STARRED,
}

const val UNASSIGNED_FOLDER_FILTER = "__openstyle_unassigned__"

/**
 * Pure, non-destructive filter over library transcriptions.
 * Excludes trashed items and never mutates stored entities.
 */
fun filterTranscriptions(
    items: List<TranscriptionEntity>,
    filter: LibraryFilter = LibraryFilter.ALL,
    selectedTag: String? = null,
    selectedFolderId: String? = null,
    folderNamesById: Map<String, String> = emptyMap(),
    searchQuery: String = "",
): List<TranscriptionEntity> {
    val normalizedTag = selectedTag?.let { TagCodec.normalize(it) }
    val needle = searchQuery.trim()
    return items.filter { item ->
        if (item.deletedAt != null) return@filter false

        val matchesFolder = when (selectedFolderId) {
            null -> true
            UNASSIGNED_FOLDER_FILTER -> item.folderId.isNullOrBlank()
            else -> item.folderId == selectedFolderId
        }
        if (!matchesFolder) return@filter false

        val matchesFilter = when (filter) {
            LibraryFilter.ALL -> true
            LibraryFilter.LIVE -> item.source == TranscriptionSource.LIVE
            LibraryFilter.IMPORTED -> item.source != TranscriptionSource.LIVE
            LibraryFilter.STARRED -> item.isStarred
        }
        if (!matchesFilter) return@filter false

        val tags = if (normalizedTag != null || needle.isNotEmpty()) {
            TagCodec.decode(item.tagsJson)
        } else {
            emptyList()
        }

        if (normalizedTag != null) {
            val hasTag = tags.any { it.equals(normalizedTag, ignoreCase = true) }
            if (!hasTag) return@filter false
        }

        if (needle.isNotEmpty()) {
            val folderName = item.folderId?.let { folderNamesById[it] }.orEmpty()
            val matchesText = item.title.contains(needle, ignoreCase = true) ||
                item.fullText.contains(needle, ignoreCase = true) ||
                folderName.contains(needle, ignoreCase = true) ||
                tags.any { it.contains(needle, ignoreCase = true) }
            if (!matchesText) return@filter false
        }

        true
    }
}

/**
 * Collects unique display tags across all non-trashed transcriptions,
 * deduplicated case-insensitively and sorted alphabetically.
 */
fun collectAvailableTags(items: List<TranscriptionEntity>): List<String> {
    val seen = LinkedHashMap<String, String>()
    for (item in items) {
        if (item.deletedAt != null) continue
        for (tag in TagCodec.decode(item.tagsJson)) {
            val key = tag.lowercase()
            if (key !in seen) {
                seen[key] = tag
            }
        }
    }
    return seen.values.sortedWith(String.CASE_INSENSITIVE_ORDER)
}
