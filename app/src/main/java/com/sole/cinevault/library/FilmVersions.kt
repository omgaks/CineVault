package com.sole.cinevault.library

import com.sole.cinevault.CopyInfo
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.chooseMainCopy
import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.glasses.stereo.StereoEvidence
import com.sole.cinevault.glasses.stereo.StereoEvidenceKind
import com.sole.cinevault.glasses.stereo.StereoPlaybackDetector
import com.sole.cinevault.glasses.stereo.StereoPlaybackMode

/**
 * B12-02 / B12-03: the versions of one film and the 3D Cinema collection.
 * Plain rules only. Grouping comes from the library's existing fold plan and [sameFilmGroups];
 * stereo evidence comes from the one canonical [StereoPlaybackDetector.classify]. A version is
 * always identified by its file path, so resume, history and permissions stay per file.
 */
internal enum class NativeStereoLayout(val label: String) {
    HALF_SBS("Half SBS"), FULL_SBS("Full SBS"), SIDE_BY_SIDE("Side by side"),
    HALF_TB("Half T/B"), FULL_TB("Full T/B"), TOP_BOTTOM("Top/bottom")
}

/** Where a film page was opened from. The default lets the viewing environment decide. */
enum class FilmOrigin { FILM, CINEMA_3D, EXACT_FILE }

internal data class FilmVersion(
    val item: VideoWithMetadata,
    val evidence: StereoEvidence,
    val layout: NativeStereoLayout?
) {
    val path: String get() = item.video.path
    /** True only for confirmed, detected or likely stereo. A bare "3D" word is not enough. */
    val native3d: Boolean get() = layout != null
}

/** What the media database read from the file: frame size and container 3D signalling ("sbs", "tb"). */
internal data class StereoFacts(val width: Int?, val height: Int?, val signalled: String?)

internal fun filmVersion(item: VideoWithMetadata, confirmed: PackingChoice?, facts: StereoFacts? = null): FilmVersion {
    val parent = item.video.folderPath.trimEnd('/').substringAfterLast('/')
    val declared = when (facts?.signalled) {
        "sbs" -> StereoPlaybackMode.SIDE_BY_SIDE
        "tb" -> StereoPlaybackMode.TOP_BOTTOM
        else -> null
    }
    val evidence = StereoPlaybackDetector.classify(item.video.name, parent, facts?.width, facts?.height, declared, confirmed)
    return FilmVersion(item, evidence, nativeLayout(item.video.name, evidence, confirmed, facts?.width, facts?.height))
}

internal fun nativeLayout(
    name: String, evidence: StereoEvidence, confirmed: PackingChoice?, width: Int? = null, height: Int? = null
): NativeStereoLayout? {
    if (evidence.kind !in setOf(StereoEvidenceKind.CONFIRMED, StereoEvidenceKind.DETECTED, StereoEvidenceKind.LIKELY)) return null
    val tokens = name.lowercase().split(Regex("[^a-z0-9]+"))
    val wide = width != null && height != null && height > 0 && width.toFloat() / height >= 3f
    // "full" alone is an ordinary word in titles; it only counts beside a layout marker.
    fun near(word: String) = tokens.zipWithNext().any { it.first == word && it.second in setOf("sbs", "side", "tab", "ou", "top", "over") }
    val full = confirmed?.full ?: (tokens.any { it in setOf("fsbs", "ftab", "fou") } || near("full") || wide)
    val half = confirmed?.full?.not() ?: (tokens.any { it in setOf("hsbs", "htab", "hou") } || near("half") || near("h"))
    return when (evidence.suggested) {
        StereoPlaybackMode.SIDE_BY_SIDE ->
            if (full) NativeStereoLayout.FULL_SBS else if (half) NativeStereoLayout.HALF_SBS else NativeStereoLayout.SIDE_BY_SIDE
        StereoPlaybackMode.TOP_BOTTOM ->
            if (full) NativeStereoLayout.FULL_TB else if (half) NativeStereoLayout.HALF_TB else NativeStereoLayout.TOP_BOTTOM
        else -> null
    }
}

/**
 * Every version of [item]'s film, [item] included. Only an identified film (TMDB id) can have
 * versions; an episode, an unmatched file or a file missing from [library] stands alone.
 */
internal fun versionsOf(item: VideoWithMetadata, library: List<VideoWithMetadata>): List<VideoWithMetadata> =
    sameFilmGroups(library.filter { it.tmdbId != null && it.tmdbId == item.tmdbId && !it.type.equals("restricted", true) })
        .firstOrNull { group -> group.any { it.video.path == item.video.path } }
        ?: listOf(item)

private fun best(versions: List<FilmVersion>): FilmVersion {
    val main = chooseMainCopy(versions.map { CopyInfo(it.path, it.item.video.name, 0L) }, emptySet())
    return versions.first { it.path == main.path }
}

/**
 * The version that suits how the film is being watched: native 3D from 3D Cinema or with the
 * glasses in hardware 3D, otherwise 2D. Never invents a 3D version: when the wanted kind does
 * not exist the best other version is recommended.
 */
internal fun recommendedVersion(
    versions: List<FilmVersion>, openedPath: String, want3d: Boolean
): FilmVersion {
    val matching = versions.filter { it.native3d == want3d }
    // For 2D, a file marked "3D" with an unknown layout is the last resort.
    val certain = if (want3d) matching else matching.filter { it.evidence.kind == StereoEvidenceKind.ORDINARY_2D ||
        it.evidence.kind == StereoEvidenceKind.CONFIRMED }
    val pool = certain.ifEmpty { matching }.ifEmpty { versions }
    return pool.firstOrNull { it.path == openedPath } ?: best(pool)
}

/**
 * What Play uses before the user touches the selector. The user's own decisions always win:
 * a version picked on the film page, an exact file, "Make this the main one", or a version
 * that is already part-watched. Only then does the recommendation apply.
 */
internal fun initialVersion(
    versions: List<FilmVersion>, openedPath: String, origin: FilmOrigin, hardware3d: Boolean,
    picked: String?, mainChoices: Set<String>, inProgress: Set<String>
): FilmVersion {
    fun at(path: String?) = versions.firstOrNull { it.path == path }
    at(picked)?.let { return it }
    if (origin == FilmOrigin.EXACT_FILE) at(openedPath)?.let { return it }
    if (origin == FilmOrigin.CINEMA_3D) return recommendedVersion(versions, openedPath, want3d = true)
    versions.firstOrNull { it.path in mainChoices }?.let { return it }
    if (openedPath in inProgress) at(openedPath)?.let { return it }
    return recommendedVersion(versions, openedPath, want3d = hardware3d)
}

/**
 * One 3D Cinema entry: the film once, opening on its native 3D version. Without layouts it is a
 * candidate: marked 3D, but nobody knows how it is packed yet. Candidates are never counted as films.
 */
internal data class Cinema3dFilm(val item: VideoWithMetadata, val layouts: Set<NativeStereoLayout>) {
    val candidate get() = layouts.isEmpty()
}

/**
 * 3D Cinema over the library's already folded films. [membersOf] is the fold plan (main path ->
 * every path). Each film appears once, however many 3D versions it has. TV and restricted
 * content never enter.
 */
internal fun cinema3dFilms(
    folded: List<VideoWithMetadata>, membersOf: Map<String, List<String>>,
    byPath: Map<String, VideoWithMetadata>, confirmedFor: (String) -> PackingChoice?,
    factsFor: (String) -> StereoFacts? = { null }
): List<Cinema3dFilm> = folded
    .filterNot { it.type.equals("tv", true) || it.type.equals("restricted", true) }
    .mapNotNull { main ->
        val members = membersOf[main.video.path]?.mapNotNull(byPath::get) ?: listOf(main)
        val all = members.map { filmVersion(it, confirmedFor(it.video.path), factsFor(it.video.path)) }
        val stereo = all.filter { it.native3d }.ifEmpty {
            all.filter { it.evidence.kind == StereoEvidenceKind.UNKNOWN_PACKING || it.evidence.kind == StereoEvidenceKind.CONFLICTING }
        }
        if (stereo.isEmpty()) return@mapNotNull null
        val shown = best(stereo).item
        Cinema3dFilm(
            shown.copy(posterUrl = shown.posterUrl ?: main.posterUrl, backdropUrl = shown.backdropUrl ?: main.backdropUrl),
            stereo.mapNotNull { it.layout }.toSet()
        )
    }

/**
 * B12-04: Continue Watching shows each film once, as the version that was actually being
 * watched last. Before, progress on a folded (hidden) version made the film disappear here.
 */
internal fun continueWatchingVersions(
    folded: List<VideoWithMetadata>, membersOf: Map<String, List<String>>,
    byPath: Map<String, VideoWithMetadata>, inProgress: Set<String>, watchedAt: Map<String, Long>
): List<VideoWithMetadata> = folded.mapNotNull { main ->
    val members = membersOf[main.video.path] ?: listOf(main.video.path)
    members.filter { it in inProgress }
        .maxWithOrNull(compareBy<String> { watchedAt[it] ?: 0L }.thenBy { it == main.video.path })
        ?.let { if (it == main.video.path) main else byPath[it] }
}

/** For film-level questions ("Unwatched"): any version counts. */
internal fun anyVersionIn(mainPath: String, membersOf: Map<String, List<String>>, paths: Set<String>): Boolean =
    (membersOf[mainPath] ?: listOf(mainPath)).any { it in paths }
