package com.sole.cinevault.library

import com.sole.cinevault.VideoWithMetadata
import kotlin.math.abs

/** A film's name as its file states it: tidy title words, plus the release year when there is one. */
internal data class FilmNameKey(val title: String, val year: Int?)

private val TECH_WORDS = setOf(
    "3d", "2d", "sbs", "hsbs", "fsbs", "half", "htab", "ftab", "tab", "hou", "fou", "ou", "mvc", "4k", "uhd", "hd", "fhd", "8k",
    "480p", "576p", "720p", "1080p", "1440p", "2160p", "4320p", "1080i", "bluray", "blu", "brrip", "bdrip", "dvdrip", "remux",
    "web", "webrip", "webdl", "hdrip", "hdtv", "hdts", "hdcam", "cam", "x264", "x265", "h264", "h265", "hevc", "avc", "av1", "xvid",
    "10bit", "8bit", "hdr", "hdr10", "dv", "dolby", "dts", "ac3", "aac", "ddp5", "atmos", "imax", "remastered", "extended",
    "unrated", "proper", "repack", "multi", "dual", "dubbed", "amzn", "nf",
)
private val NOT_A_WHOLE_FILM = Regex(
    "(?i)(^|[^a-z0-9])(s\\d{1,2}\\s?e\\d{1,3}|\\d{1,2}x\\d{2,3}|e\\d{1,3}|ep\\d{1,3}|episode|cd\\d|disc\\d|disk\\d|sample|trailer|teaser|extras?|featurette)([^a-z0-9]|$)")

/**
 * B13-07: the film's name from its file name, or null for an episode, a half of a film or an extra.
 * The year must be a possible release year after the title, so "Blade Runner 2049 (2017)",
 * "Wonder Woman 1984 (2020)" and "2012 (2009)" keep their numbers.
 */
internal fun filmNameKey(fileName: String, newestYear: Int = 2035): FilmNameKey? {
    val base = fileName.substringBeforeLast('.').replace(Regex("^\\s*\\[[^\\]]*]"), " ")
    if (NOT_A_WHOLE_FILM.containsMatchIn(base)) return null
    val words = base.lowercase().replace("'", "").replace("’", "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    // The first word is always title. Technical words end it, but only "3d" may stand before the year.
    val end = (1 until words.size).firstOrNull { i ->
        val word = words[i]
        // WEB is also a title word. Keep it unless it terminates the name or starts a release suffix.
        word in TECH_WORDS && word != "3d" && (word != "web" || i == words.lastIndex ||
            words[i + 1] in TECH_WORDS || words[i + 1] == "dl")
    } ?: words.size
    val yearAt = (end - 1 downTo 1).firstOrNull { words[it].length == 4 && words[it].toIntOrNull()?.let { y -> y in 1900..newestYear } == true }
    val title = words.take(yearAt ?: end).let { list -> list.take(1) + list.drop(1).filter { it != "3d" } }.joinToString(" ")
    if (title.isBlank() || (yearAt == null && title.none { it.isLetter() })) return null
    return FilmNameKey(title, yearAt?.let { words[it].toInt() })
}

private const val SAME_RUNTIME_MS = 90_000L

private fun sameRuntime(a: Long?, b: Long?) = a != null && b != null && a > 0 && b > 0 && abs(a - b) <= SAME_RUNTIME_MS

/** Two films really can share a title and year; clearly different lengths keep them apart. */
private fun runtimeContradicts(a: Long?, b: Long?): Boolean {
    if (a == null || b == null || a <= 0 || b <= 0) return false
    return abs(a - b) > maxOf(a, b) / 5
}

/**
 * The versions of each film, also when the film was never matched online.
 *
 * 1. The same TMDB id is the same film, as before.
 * 2. A file without an id joins on the same title and the same year.
 * 3. When a year is missing, the title must match and the running times must agree within 90 s.
 * A file that fits two different films joins neither. Sequels and remakes have another title or year.
 */
internal fun groupFilmVersions(
    videos: List<VideoWithMetadata>, runtimeMs: (String) -> Long?
): List<List<VideoWithMetadata>> {
    val films = videos.filter { it.type.equals("movie", ignoreCase = true) }.distinctBy { it.video.path }
    val keys = films.associate { it.video.path to filmNameKey(it.video.name) }
    val groups = films.filter { it.tmdbId != null }.groupBy { it.tmdbId }.values.map { it.toMutableList() }.toMutableList()
    fun fits(file: VideoWithMetadata, member: VideoWithMetadata): Boolean {
        val a = keys[file.video.path] ?: return false
        val b = keys[member.video.path] ?: return false
        if (a.title != b.title) return false
        val mine = runtimeMs(file.video.path); val theirs = runtimeMs(member.video.path)
        return if (a.year != null && b.year != null) a.year == b.year && !runtimeContradicts(mine, theirs) else sameRuntime(mine, theirs)
    }
    // Only groups holding the same title can match, so a big library stays quick.
    val byTitle = HashMap<String, MutableSet<MutableList<VideoWithMetadata>>>()
    fun index(group: MutableList<VideoWithMetadata>, file: VideoWithMetadata) {
        keys[file.video.path]?.let { byTitle.getOrPut(it.title) { java.util.Collections.newSetFromMap(java.util.IdentityHashMap()) } += group }
    }
    groups.forEach { group -> group.forEach { index(group, it) } }
    // Dated files first, so a file without a year meets complete groups.
    films.filter { it.tmdbId == null }.sortedWith(compareBy<VideoWithMetadata>(
        { keys[it.video.path]?.year == null }, { it.video.path },
    )).forEach { file ->
        val matching = keys[file.video.path]?.let { byTitle[it.title] }.orEmpty().filter { group -> group.any { fits(file, it) } }
        // Runtime proximity is not transitive. Do not bridge different cuts via
        // an intermediate file, or join a conflicting year via an undated one.
        val group = matching.singleOrNull()?.takeIf { members ->
            members.all { member ->
                keys[member.video.path]?.title != keys[file.video.path]?.title || fits(file, member)
            }
        } ?: mutableListOf<VideoWithMetadata>().also { groups += it }
        group += file
        index(group, file)
    }
    return groups.filter { it.size > 1 }
}
