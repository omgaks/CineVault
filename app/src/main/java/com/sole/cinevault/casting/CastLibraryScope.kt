package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import com.sole.cinevault.network.ShareLibrarySelection
import com.sole.cinevault.network.SharedLibraryScope
import com.sole.cinevault.network.filterShareableLibrary

enum class CastLibraryScope { CURRENT_MOVIE, SELECTED_MOVIES, SELECTED_FOLDERS, ENTIRE_LIBRARY }

/** Explicit session scope; empty selections never expand into entire-library access. */
data class CastLibrarySelection(
    val scope: CastLibraryScope,
    val currentMediaId: String? = null,
    val mediaIds: Set<String> = emptySet(),
    val folderIds: Set<String> = emptySet(),
)

fun filterCastLibrary(
    items: List<ShareableLibraryItem>,
    selection: CastLibrarySelection,
): List<ShareableLibraryItem> {
    val eligible = filterShareableLibrary(
        items, ShareLibrarySelection(SharedLibraryScope.ENTIRE_LIBRARY),
    )
    return when (selection.scope) {
        CastLibraryScope.CURRENT_MOVIE -> eligible.filter { it.id == selection.currentMediaId }
        CastLibraryScope.SELECTED_MOVIES -> eligible.filter { it.id in selection.mediaIds }
        CastLibraryScope.SELECTED_FOLDERS -> filterShareableLibrary(
            eligible, ShareLibrarySelection(SharedLibraryScope.SELECTED_FOLDERS, selection.folderIds),
        )
        CastLibraryScope.ENTIRE_LIBRARY -> eligible
    }
}
