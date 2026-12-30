package com.sole.cinevault

import com.sole.cinevault.library.sameFilmGroups

/**
 * Builds the list the player may auto-advance through.
 *
 * - Secret / restricted items are never pulled in as "next" from a normal
 *   video, and a Secret / restricted video only ever plays by itself.
 * - A TV episode gets the other episodes of the same show, in order.
 * - Anything else gets the visible library (so "next" still works for movies), with one version
 *   per film: after the 2D Spider-Verse, "next" is another film, not the 3D copy of the same one.
 */
internal fun buildPlaybackPlaylist(
    selected: VideoWithMetadata,
    library: List<VideoWithMetadata>,
    isHidden: (VideoWithMetadata) -> Boolean
): List<VideoWithMetadata> {
    if (isHidden(selected)) return listOf(selected)
    val visible = library.filter { !isHidden(it) }
    if (selected.type != "tv") return oneVersionPerFilm(selected, visible)
    val sameShow = visible
        .filter { it.type == "tv" && it.title == selected.title }
        .sortedBy { it.subtitle }
    return if (sameShow.any { it.video.path == selected.video.path }) sameShow else visible
}

/** Keeps [selected] itself and the best copy of every other film; order is unchanged. */
private fun oneVersionPerFilm(selected: VideoWithMetadata, visible: List<VideoWithMetadata>): List<VideoWithMetadata> {
    val dropped = sameFilmGroups(visible).flatMap { group ->
        val keep = group.firstOrNull { it.video.path == selected.video.path }?.video?.path
            ?: chooseMainCopy(group.map { CopyInfo(it.video.path, it.video.name, 0L) }, emptySet()).path
        group.map { it.video.path }.filter { it != keep }
    }.toSet()
    return visible.filter { it.video.path !in dropped }
}
