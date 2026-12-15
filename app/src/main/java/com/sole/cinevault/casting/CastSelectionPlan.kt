package com.sole.cinevault.casting

import com.sole.cinevault.network.CineVaultDirectMedia
import com.sole.cinevault.network.ShareableLibraryItem

/** Validated draft; the controller must revalidate against fresh library data before serving. */
data class CastSelectionPlan(
    val selection: CastLibrarySelection,
    val media: List<CineVaultDirectMedia>,
)

fun planCastSelection(
    catalogue: List<CineVaultDirectMedia>,
    selection: CastLibrarySelection,
): CastSelectionPlan? {
    val snapshot = selection.copy(
        mediaIds = selection.mediaIds.toSet(),
        folderIds = selection.folderIds.toSet(),
    )
    val eligible = catalogue.filter {
        !it.isVaultOrSecret && it.file.isFile && it.id.matches(Regex("[A-Za-z0-9_-]{1,128}"))
    }.distinctBy { it.id }
    val allowed = filterCastLibrary(eligible.map {
        ShareableLibraryItem(it.id, it.file.absolutePath, it.folderId, it.isVaultOrSecret)
    }, snapshot).mapTo(hashSetOf()) { it.id }
    val media = eligible.filter { it.id in allowed }
    if (media.isEmpty()) return null
    return CastSelectionPlan(snapshot, media)
}
