package com.sole.cinevault.casting

import com.sole.cinevault.network.CineVaultDirectMedia
import com.sole.cinevault.network.ShareableLibraryItem

/** File identities are case-sensitive even on a sender with case-insensitive storage. */
internal fun castFileId(absolutePath: String): String {
    val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(absolutePath.toByteArray(Charsets.UTF_8))
    val hex = "0123456789abcdef"
    return buildString(64) {
        for (byte in bytes) {
            append(hex[(byte.toInt() and 255) ushr 4])
            append(hex[byte.toInt() and 15])
        }
    }
}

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
    // Deduplicate identical rows only. An ambiguous ID must never select another path or scope.
    val eligible = catalogue.groupBy { it.id }.values.mapNotNull { rows ->
        val first = rows.first()
        first.takeIf {
            rows.all { row -> row.file.absolutePath == first.file.absolutePath &&
                row.folderId == first.folderId && !row.isVaultOrSecret }
        }
    }.filter {
        !it.isVaultOrSecret && it.file.isFile && it.id.matches(Regex("[A-Za-z0-9_-]{1,128}"))
    }
    val allowed = filterCastLibrary(eligible.map {
        ShareableLibraryItem(it.id, it.file.absolutePath, it.folderId, it.isVaultOrSecret)
    }, snapshot).mapTo(hashSetOf()) { it.id }
    val media = eligible.filter { it.id in allowed }
    if (media.isEmpty()) return null
    return CastSelectionPlan(snapshot, media)
}
