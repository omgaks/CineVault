package com.sole.cinevault

/**
 * Plain, testable rules for the Library screen. No Android types here.
 */

/** Three ways to show the films. Classic is the normal look. */
enum class LibraryViewMode(val label: String) {
    Classic("CV Classic"),
    Mosaic("CV Mosaic"),
    /** Full rows with the whole name, file facts and size; best for long names. */
    List("CV List")
}

/** How the films are ordered. [first] says what comes first; choosing the same one again turns it round. */
enum class LibrarySort(val label: String, val first: String) {
    TITLE("Title", "A to Z"),
    ADDED("Just added", "Newest first"),
    YEAR("Year", "Latest first"),
    RATING("Rating", "Best first"),
    LENGTH("Length", "Shortest first"),
    SIZE("Size", "Biggest first")
}

/** What sorting needs to know about one film. Unknown values always go last, whichever way round. */
internal data class SortFacts(val title: String, val addedMs: Long, val year: Int?, val rating: Double?, val lengthMs: Long, val sizeBytes: Long)

private val leadingArticle = Regex("^(the|a|an) ", RegexOption.IGNORE_CASE)
internal fun sortTitle(title: String): String = title.trim().replace(leadingArticle, "").lowercase()

internal fun <T> sortLibrary(items: List<T>, sort: LibrarySort, reversed: Boolean, facts: (T) -> SortFacts): List<T> {
    val rows = items.map { it to facts(it) }
    val byTitle = compareBy<Pair<T, SortFacts>> { sortTitle(it.second.title) }
    if (sort == LibrarySort.TITLE) return rows.sortedWith(if (reversed) byTitle.reversed() else byTitle).map { it.first }
    fun value(f: SortFacts): Double? = when (sort) {
        LibrarySort.ADDED -> f.addedMs.takeIf { it > 0 }?.toDouble()
        LibrarySort.YEAR -> f.year?.toDouble()
        LibrarySort.RATING -> f.rating?.takeIf { it > 0.0 }
        LibrarySort.LENGTH -> f.lengthMs.takeIf { it > 0 }?.toDouble()
        LibrarySort.SIZE -> f.sizeBytes.takeIf { it > 0 }?.toDouble()
        LibrarySort.TITLE -> null
    }
    val ascending = (sort == LibrarySort.LENGTH) != reversed
    val (known, unknown) = rows.partition { value(it.second) != null }
    val ordered = known.sortedWith(
        (if (ascending) compareBy<Pair<T, SortFacts>> { value(it.second)!! } else compareByDescending { value(it.second)!! }).then(byTitle))
    return (ordered + unknown.sortedWith(byTitle)).map { it.first }
}

// TMDB uses slightly different genre names for films and shows; known synonyms share one name.
private val genreNormalizationMap = mapOf(
    "science fiction" to "Sci-Fi & Fantasy",
    "sci-fi" to "Sci-Fi & Fantasy",
    "sci fi" to "Sci-Fi & Fantasy",
    "war & politics" to "War"
)

internal fun normalizeGenreName(raw: String): String = genreNormalizationMap[raw.trim().lowercase()] ?: raw.trim()

/** B12-02: the 3D Cinema collection, opened from this chip or from the first Movies tile. */
internal const val CATEGORY_3D = "3D Movies"

/** B13-06: first tile wherever films are browsed. It used to appear only under Movies, never in All. */
internal fun showsCinemaTile(category: String, films: Int): Boolean = films > 0 && (category == "All" || category == "Movies")

internal val LIBRARY_CATEGORIES: List<String> = listOf(
    "All", "Movies", "TV Shows", CATEGORY_3D, CATEGORY_ANIME, CATEGORY_ANIMATION, "Continue Watching", "Favorites", "Folders", "Secret"
)

internal const val CATEGORY_ANIME = "Anime"
internal const val CATEGORY_ANIMATION = "Animation"

/** The saved keys stay as they always were; only the words on screen are shorter. */
internal fun categoryLabel(category: String): String = when (category) {
    "TV Shows" -> "Shows"
    CATEGORY_3D -> "3D"
    "Favorites" -> "Favourites"
    else -> category
}

/** The ones that fit on a single line; the rest are under More. */
internal fun frontCategories(upright: Boolean): List<String> =
    if (upright) listOf("All", "Movies", CATEGORY_3D) else listOf("All", "Movies", "TV Shows", CATEGORY_3D)

internal fun isAnimeFilm(genres: List<String>, language: String?, keywords: List<String>): Boolean {
    val tags = genres.map { it.lowercase() }
    val animated = tags.any { it == "animation" || it == "anime" }
    return "anime" in tags || (animated && (language.equals("ja", true) || keywords.any { it.equals("anime", true) }))
}

internal fun isAnimationFilm(genres: List<String>, language: String?, keywords: List<String>): Boolean =
    genres.any { it.equals("Animation", true) } && !isAnimeFilm(genres, language, keywords)

/** "3D · Drama · 4K or HDR", or null when nothing narrows the Library. */
internal fun filterLabel(category: String, genre: String?, filters: SearchFilters, query: String): String? = listOfNotNull(
    categoryLabel(category).takeIf { category != "All" }, genre,
    "Not watched".takeIf { filters.unwatched }, "4K or HDR".takeIf { filters.fourKOrHdr }, "7 or more".takeIf { filters.rating7 },
    query.trim().takeIf { it.isNotEmpty() }?.let { "“$it”" },
).joinToString(" · ").ifEmpty { null }

/** A remembered category that no longer exists (for example Downloads) falls back to All. */
internal fun normalizeLibraryCategory(saved: String): String =
    if (saved in LIBRARY_CATEGORIES) saved else "All"

/** Best-effort year taken from a file name, or null when there isn't one. */
internal fun extractYearFromName(fileName: String): String? =
    Regex("\\b(19|20)\\d{2}\\b").find(fileName)?.value

/** Joins the parts that exist with a middle dot: "2018 · Sci-Fi, Action". */
internal fun joinMeta(vararg parts: String?): String =
    parts.mapNotNull { it?.trim()?.takeIf { text -> text.isNotEmpty() } }.joinToString(" · ")

/** Columns that fit a window: posters stay at least 100dp wide. */
internal fun libraryColumnsFor(windowWidthDp: Float, horizontalPaddingDp: Float = 32f): Int =
    com.sole.cinevault.ui.theme.adaptiveColumnCount(windowWidthDp - horizontalPaddingDp, minCardDp = 100f, gapDp = 12f)

/**
 * Other screens (a collection page's "search my library") can ask Library to
 * open with its Search card already filled in.
 */
object LibrarySearchRequest {
    var pending: String? = null
}

// ── Duplicates: show the best copy, keep the rest one tap away ─────────────

internal data class CopyInfo(val path: String, val name: String, val sizeBytes: Long)

/** Higher is better. Resolution matters most, then HDR and HEVC. */
internal fun qualityRank(fileName: String): Int {
    val lower = fileName.lowercase()
    var rank = when {
        lower.contains("2160p") || lower.contains("4k") -> 40
        lower.contains("1080p") -> 30
        lower.contains("720p") -> 20
        else -> 10
    }
    if (lower.contains("hdr")) rank += 5
    if (lower.contains("hevc") || lower.contains("x265") || lower.contains("h265")) rank += 2
    return rank
}

/**
 * The copy to show. A copy the person chose ("Make this the main one") wins;
 * otherwise the highest quality, then the bigger file, then the path.
 */
internal fun chooseMainCopy(copies: List<CopyInfo>, preferredPaths: Set<String>): CopyInfo =
    copies.firstOrNull { it.path in preferredPaths }
        ?: copies.sortedWith(
            compareByDescending<CopyInfo> { qualityRank(it.name) }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.path }
        ).first()

internal data class FoldPlan(
    /** Copies that are tucked away behind their main copy. */
    val hiddenPaths: Set<String>,
    /** Main copy path -> every path in its group (main included). */
    val groupsByMain: Map<String, List<String>>
)

internal fun planDuplicateFold(groups: List<List<CopyInfo>>, preferredPaths: Set<String>): FoldPlan {
    val hidden = mutableSetOf<String>()
    val byMain = linkedMapOf<String, List<String>>()
    groups.filter { it.size > 1 }.forEach { group ->
        val main = chooseMainCopy(group, preferredPaths)
        byMain[main.path] = group.map { it.path }
        group.forEach { if (it.path != main.path) hidden += it.path }
    }
    return FoldPlan(hidden, byMain)
}

/** Remembers a choice: this path is the main one, and the others in its group are not. */
internal fun withMainCopy(preferred: Set<String>, mainPath: String, groupPaths: List<String>): Set<String> =
    (preferred - groupPaths.toSet()) + mainPath

// ── Search ────────────────────────────────────────────────────────────────

internal data class SearchDoc(
    val title: String,
    val fileName: String,
    val cast: List<String>,
    val director: String?,
    val genres: List<String>,
    val year: String?
)

/** Which field a search word matched, best first. */
internal enum class SearchMatch(val label: String) {
    Title("Title"), Cast("Cast"), Director("Director"), Genre("Genre"), Year("Year"), File("File")
}

internal data class SearchHit(val matchedBy: SearchMatch, val rank: Int)

private fun String.hasWord(token: String) = this.lowercase().contains(token)

private fun matchToken(doc: SearchDoc, token: String): SearchHit? {
    val title = doc.title.lowercase()
    return when {
        title.startsWith(token) -> SearchHit(SearchMatch.Title, 0)
        title.contains(token) -> SearchHit(SearchMatch.Title, 1)
        doc.cast.any { it.hasWord(token) } -> SearchHit(SearchMatch.Cast, 2)
        doc.director?.hasWord(token) == true -> SearchHit(SearchMatch.Director, 3)
        doc.genres.any { it.hasWord(token) } -> SearchHit(SearchMatch.Genre, 4)
        doc.year?.contains(token) == true -> SearchHit(SearchMatch.Year, 5)
        doc.fileName.hasWord(token) -> SearchHit(SearchMatch.File, 6)
        else -> null
    }
}

/**
 * Every word you type must match something. The result is tagged with where
 * the first word matched, and ranked by the weakest match among the words.
 */
internal fun searchDocument(doc: SearchDoc, query: String): SearchHit? {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    val hits = tokens.map { matchToken(doc, it) ?: return null }
    return SearchHit(hits.first().matchedBy, hits.maxOf { it.rank })
}

/** Quick filters shown as chips under the search box. */
internal data class SearchFilters(
    val films: Boolean = false,
    val rating7: Boolean = false,
    val fourKOrHdr: Boolean = false,
    val unwatched: Boolean = false,
    val favourites: Boolean = false
) {
    val anyOn: Boolean get() = films || rating7 || fourKOrHdr || unwatched || favourites
}

internal fun isFourKOrHdr(fileName: String): Boolean {
    val lower = fileName.lowercase()
    return lower.contains("2160p") || lower.contains("4k") || lower.contains("hdr")
}

internal fun passesSearchFilters(
    filters: SearchFilters,
    isFilm: Boolean,
    rating: Double?,
    fileName: String,
    watched: Boolean,
    favourite: Boolean
): Boolean =
    (!filters.films || isFilm) &&
        (!filters.rating7 || (rating ?: 0.0) >= 7.0) &&
        (!filters.fourKOrHdr || isFourKOrHdr(fileName)) &&
        (!filters.unwatched || !watched) &&
        (!filters.favourites || favourite)

/** Newest first, no repeats (ignoring case), at most [max]. Blank queries are ignored. */
internal fun pushRecentSearch(recents: List<String>, query: String, max: Int = 6): List<String> {
    val clean = query.trim()
    if (clean.isEmpty()) return recents
    return (listOf(clean) + recents.filterNot { it.equals(clean, ignoreCase = true) }).take(max)
}
