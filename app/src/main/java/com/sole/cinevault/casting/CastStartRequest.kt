package com.sole.cinevault.casting

import com.sole.cinevault.network.CineVaultDirectMedia
import java.io.File

data class CastStartRequest(
    val plan: CastSelectionPlan,
    val mediaId: String,
    val positionMs: Long,
    val autoplay: Boolean,
)

/** Never silently widen a selected scope or substitute a different movie. Run on IO. */
fun prepareCastStartRequest(
    catalogue: List<CineVaultDirectMedia>,
    currentPath: String,
    positionMs: Long,
    autoplay: Boolean,
    scope: CastLibraryScope,
    movieIds: Set<String>,
    folderIds: Set<String>,
): CastStartRequest? {
    if (currentPath.isBlank()) return null
    val path = File(currentPath).absolutePath
    val current = catalogue.firstOrNull {
        !it.isVaultOrSecret && it.file.absolutePath == path && it.file.isFile
    } ?: return null
    if (castMediaMimeType(current.file.name) == null) return null
    val selection = CastLibrarySelection(scope, current.id, movieIds.toSet(), folderIds.toSet())
    val plan = planCastSelection(catalogue, selection) ?: return null
    if (plan.media.none { it.id == current.id && it.file.absolutePath == path }) return null
    return CastStartRequest(plan, current.id, positionMs.coerceAtLeast(0L), autoplay)
}
