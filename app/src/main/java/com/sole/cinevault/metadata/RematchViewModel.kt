package com.sole.cinevault.metadata

import com.sole.cinevault.BuildConfig
import com.sole.cinevault.VideoWithMetadata

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/*
 * RematchViewModel.kt
 *
 * Not an androidx ViewModel — plain suspend functions, same pattern as
 * enrichVideoWithOnlineMetadata in MetadataCache.kt. Called directly from
 * RematchDialog.kt via rememberCoroutineScope, no factory/DI needed.
 *
 * Reuses fetchTmdbExtraDetails / fetchOmdbRatings / extractTopCast from
 * MetadataCache.kt (now non-private) instead of duplicating that logic, so
 * this stays in sync automatically if that enrichment logic ever changes.
 */

data class MatchCandidate(
    val tmdbId: Int,
    val title: String,
    val releaseYear: Int?,
    val posterPath: String?,
    val backdropPath: String?,
    val overview: String?,
    val voteAverage: Double?
)

private suspend fun fetchTmdbArtworkOptions(
    tmdbId: Int,
    type: String,
    preferredLanguage: String
): List<ArtworkOption> {
    val configuredToken = BuildConfig.TMDB_TOKEN.trim()
    require(configuredToken.isNotBlank()) { "TMDB credential is missing from this build" }

    // Accept either credential TMDB provides: the long API Read Access Token
    // (v4 bearer token) or the shorter v3 API key. This prevents the chooser
    // from silently returning an empty grid when a valid v3 key was supplied.
    val isV3ApiKey = configuredToken.matches(Regex("^[a-fA-F0-9]{32}$"))
    val authorization = if (isV3ApiKey) null else configuredToken
        .let { if (it.startsWith("Bearer ", ignoreCase = true)) it else "Bearer $it" }
    val apiKey = configuredToken.takeIf { isV3ApiKey }
    val imageLanguages = listOf(preferredLanguage, "en", "null").distinct().joinToString(",")
    val response = if (type == "tv") {
        TmdbClient.api.getTvImages(authorization, tmdbId, imageLanguages, apiKey)
    } else {
        TmdbClient.api.getMovieImages(authorization, tmdbId, imageLanguages, apiKey)
    }
    val posters = response.posters.mapNotNull { image ->
        val path = image.file_path ?: return@mapNotNull null
        ArtworkOption(
            url = "https://image.tmdb.org/t/p/w780$path",
            source = "TMDB",
            kind = ArtworkKind.POSTER,
            language = image.iso_639_1,
            score = (image.vote_average ?: 0.0) + when {
                image.iso_639_1.equals(preferredLanguage, ignoreCase = true) -> 3_000.0
                image.iso_639_1.equals("en", ignoreCase = true) -> 2_000.0
                image.iso_639_1.isNullOrBlank() -> 1_000.0
                else -> 0.0
            }
        )
    }
    val backdrops = response.backdrops.mapNotNull { image ->
        val path = image.file_path ?: return@mapNotNull null
        ArtworkOption(
            url = "https://image.tmdb.org/t/p/w1280$path",
            source = "TMDB",
            kind = ArtworkKind.BACKDROP,
            language = image.iso_639_1,
            score = (image.vote_average ?: 0.0) + when {
                image.iso_639_1.equals(preferredLanguage, ignoreCase = true) -> 3_000.0
                image.iso_639_1.equals("en", ignoreCase = true) -> 2_000.0
                image.iso_639_1.isNullOrBlank() -> 1_000.0
                else -> 0.0
            }
        )
    }
    return posters + backdrops
}

private suspend fun loadArtworkOptionsForLanguage(
    tmdbId: Int,
    type: String,
    preferredLanguage: String
): List<ArtworkOption> =
    coroutineScope {
        val tmdb = async(Dispatchers.IO) {
            runCatching { fetchTmdbArtworkOptions(tmdbId, type, preferredLanguage) }
        }
        val fanart = async(Dispatchers.IO) {
            fetchFanartArtworkOptions(tmdbId, type, preferredLanguage)
        }
        val tmdbResult = tmdb.await()
        val fanartOptions = fanart.await()
        if (tmdbResult.isFailure && fanartOptions.isEmpty()) {
            throw tmdbResult.exceptionOrNull()
                ?: IllegalStateException("Artwork could not be loaded from TMDB")
        }
        (tmdbResult.getOrDefault(emptyList()) + fanartOptions)
            .distinctBy { it.url }
            .sortedWith(
                compareBy<ArtworkOption> { if (it.source == "TMDB") 0 else 1 }
                    .thenByDescending { it.score }
            )
    }

suspend fun loadArtworkOptions(context: Context, tmdbId: Int, type: String): List<ArtworkOption> =
    loadArtworkOptionsForLanguage(tmdbId, type, metadataArtworkLanguage(context))

// Compatibility overload keeps a safe upload sequence while the dialog file
// is replaced in a later GitHub commit.
suspend fun loadArtworkOptions(tmdbId: Int, type: String): List<ArtworkOption> =
    loadArtworkOptionsForLanguage(tmdbId, type, "en")

/** Searches TMDB movies for the given query and returns candidate matches. */
suspend fun searchMovieCandidates(context: Context, query: String): List<MatchCandidate> =
    searchMovieCandidatesForLanguage(query, loadMetadataLanguage(context))

// Compatibility overload keeps the previous dialog compiling until its full
// replacement is uploaded. New code uses the context-aware overload above.
suspend fun searchMovieCandidates(query: String): List<MatchCandidate> =
    searchMovieCandidatesForLanguage(query, "en-US")

private suspend fun searchMovieCandidatesForLanguage(
    query: String,
    metadataLanguage: String
): List<MatchCandidate> =
    withContext(Dispatchers.IO) {
        try {
            // FIX: a query like "wall E 2008" was being sent to TMDB
            // completely as-is — including the year as part of the free-
            // text search string, which TMDB's search doesn't handle
            // well (a year isn't part of a movie's actual title). The
            // automatic matching path already avoids this via
            // tmdbMovieSearchQuery() stripping the year before search;
            // this manual path just never had the same treatment.
            val yearHint = extractYearHint(query)
            val titleOnlyQuery = query.replace(Regex("\\b(19\\d{2}|20\\d{2})\\b"), "").replace(Regex("\\s+"), " ").trim()
            val finalQuery = titleOnlyQuery.ifBlank { query }

            val yearFiltered = TmdbClient.api
                .searchMovie(
                    bearerToken = BuildConfig.TMDB_TOKEN,
                    query = finalQuery,
                    primaryReleaseYear = yearHint,
                    language = metadataLanguage
                )
                .results

            // FIX: primary_release_year filters strictly against TMDB's
            // single registered "primary" release date for a film — which
            // can genuinely differ from the year most people know a film
            // by (a festival premiere registered as primary instead of
            // the wide release, for example). That mismatch would zero
            // out results for a search typed with the commonly-known
            // year, for a film that unambiguously exists on TMDB. Retried
            // without the year filter specifically when a year was
            // provided AND it returned nothing — a plain query with no
            // year hint at all was already unfiltered, nothing to fall
            // back from there.
            val results = if (yearFiltered.isEmpty() && yearHint != null) {
                TmdbClient.api
                    .searchMovie(
                        bearerToken = BuildConfig.TMDB_TOKEN,
                        query = finalQuery,
                        primaryReleaseYear = null,
                        language = metadataLanguage
                    )
                    .results
            } else {
                yearFiltered
            }

            results
                .mapNotNull { movie ->
                    val id = movie.id ?: return@mapNotNull null
                    MatchCandidate(
                        tmdbId = id,
                        title = movie.title ?: "Untitled",
                        releaseYear = movie.release_date?.take(4)?.toIntOrNull(),
                        posterPath = movie.poster_path,
                        backdropPath = movie.backdrop_path,
                        overview = movie.overview,
                        voteAverage = movie.vote_average
                    )
                }
        } catch (e: Exception) {
            emptyList()
        }
    }

/**
 * Applies a chosen TMDB match to an existing video's metadata: re-fetches
 * full details (genres, director, collection, cast) and OMDB ratings, then
 * overwrites the cached metadata for that video path, exactly like a fresh
 * enrichment would — just using the caller-chosen tmdbId instead of the
 * first automatic search hit.
 */
suspend fun applyRematch(
    context: Context,
    currentItem: VideoWithMetadata,
    candidate: MatchCandidate
): VideoWithMetadata {
    // A person who picks a film for this file means it: keep it a film even if its name has "E01".
    com.sole.cinevault.library.EpisodeOverrides.markMovie(context, currentItem.video.path)
    val metadataLanguage = loadMetadataLanguage(context)
    val extra = fetchTmdbExtraDetails(candidate.tmdbId, "movie", metadataLanguage)

    val (imdb, rt) = fetchOmdbRatings(
        candidate.title,
        candidate.releaseYear?.toString()
    )

    val tmdbPoster = candidate.posterPath?.let { "https://image.tmdb.org/t/p/w780$it" }
    val tmdbBackdrop = candidate.backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
    val fanart = if (tmdbPoster == null || tmdbBackdrop == null) {
        fetchFanartArtwork(candidate.tmdbId, "movie", metadataLanguage.substringBefore('-'))
    } else {
        null
    }

    val updated = currentItem.copy(
        title = candidate.title,
        subtitle = candidate.releaseYear?.toString() ?: currentItem.subtitle,
        posterUrl = tmdbPoster ?: fanart?.posterUrl,
        backdropUrl = tmdbBackdrop ?: fanart?.backdropUrl,
        overview = candidate.overview ?: currentItem.overview,
        rating = candidate.voteAverage ?: currentItem.rating,
        imdbRating = imdb ?: currentItem.imdbRating,
        rottenTomatoesRating = rt ?: currentItem.rottenTomatoesRating,
        tmdbId = candidate.tmdbId,
        type = "movie",
        genres = extra?.genres ?: emptyList(),
        director = extra?.director,
        collectionId = extra?.collectionId,
        collectionName = extra?.collectionName,
        curatedCollections = extra?.curatedCollections ?: emptyList(),
        cast = extra?.cast ?: emptyList()
    )

    // A manual choice belongs to the old match. Keeping it here could make
    // the newly matched title display artwork from the previous movie.
    clearManualArtworkChoices(context, currentItem.video.path)
    saveCachedVideoMetadata(context, currentItem.video.path, updated)
    // The person's own choice: protected from every automatic lookup from now on.
    saveManualMatch(context, updated)
    return updated
}

/**
 * Refreshes artwork for the existing TMDB match without searching for or
 * changing the matched title. TMDB remains the first source; Fanart.tv is
 * consulted only for an image TMDB still does not provide.
 */
suspend fun refreshArtwork(
    context: Context,
    currentItem: VideoWithMetadata
): VideoWithMetadata = withContext(Dispatchers.IO) {
    val tmdbId = currentItem.tmdbId
        ?: throw IllegalStateException("Use Fix Match before refreshing artwork")
    val metadataLanguage = loadMetadataLanguage(context)

    val details = if (currentItem.type == "tv") {
        TmdbClient.api.getTvDetails(BuildConfig.TMDB_TOKEN, tmdbId, language = metadataLanguage)
    } else {
        TmdbClient.api.getMovieDetails(BuildConfig.TMDB_TOKEN, tmdbId, language = metadataLanguage)
    }

    val tmdbPosterPath = when (details) {
        is TmdbTvDetails -> details.poster_path
        is TmdbMovieDetails -> details.poster_path
        else -> null
    }
    val tmdbBackdropPath = when (details) {
        is TmdbTvDetails -> details.backdrop_path
        is TmdbMovieDetails -> details.backdrop_path
        else -> null
    }

    val tmdbPoster = tmdbPosterPath?.let { "https://image.tmdb.org/t/p/w780$it" }
    val tmdbBackdrop = tmdbBackdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
    val fanart = if (tmdbPoster == null || tmdbBackdrop == null) {
        fetchFanartArtwork(tmdbId, currentItem.type, metadataLanguage.substringBefore('-'))
    } else {
        null
    }

    val updated = currentItem.copy(
        posterUrl = tmdbPoster ?: fanart?.posterUrl ?: currentItem.posterUrl,
        backdropUrl = tmdbBackdrop ?: fanart?.backdropUrl ?: currentItem.backdropUrl
    )
    saveCachedVideoMetadata(context, currentItem.video.path, updated)
    applyManualArtworkPreference(context, updated)
}

suspend fun refreshTvArtwork(
    context: Context,
    episodes: List<VideoWithMetadata>
): List<VideoWithMetadata> = withContext(Dispatchers.IO) {
    val representative = episodes.firstOrNull { it.tmdbId != null }
        ?: throw IllegalStateException("No matched TV metadata is available")
    refreshArtwork(context, representative)
    val automaticRepresentative = loadCachedVideoMetadata(context, representative.video.path)
        ?.let { applyCachedVideoMetadata(representative, it) }
        ?: representative
    val automaticEpisodes = episodes.map { episode ->
        episode.copy(
            posterUrl = automaticRepresentative.posterUrl,
            backdropUrl = automaticRepresentative.backdropUrl,
            tmdbId = automaticRepresentative.tmdbId,
            type = "tv"
        )
    }
    automaticEpisodes.forEach { episode ->
        saveCachedVideoMetadata(context, episode.video.path, episode)
    }
    automaticEpisodes.map { episode -> applyManualArtworkPreference(context, episode) }
}

suspend fun applyArtworkChoice(
    context: Context,
    currentItem: VideoWithMetadata,
    kind: ArtworkKind,
    selectedUrl: String?
): VideoWithMetadata = withContext(Dispatchers.IO) {
    saveManualArtworkChoice(context, currentItem.video.path, kind, selectedUrl, currentItem.video.name)

    val cached = loadCachedVideoMetadata(context, currentItem.video.path)
    val automatic = if (cached != null) {
        applyCachedVideoMetadata(currentItem, cached)
    } else {
        currentItem
    }
    val preference = loadArtworkPreference(context, currentItem.video.path)
    automatic.copy(
        posterUrl = preference?.manualPosterUrl ?: automatic.posterUrl,
        backdropUrl = preference?.manualBackdropUrl ?: automatic.backdropUrl
    )
}

suspend fun applyTvArtworkChoice(
    context: Context,
    episodes: List<VideoWithMetadata>,
    kind: ArtworkKind,
    selectedUrl: String?
): List<VideoWithMetadata> = withContext(Dispatchers.IO) {
    episodes.map { episode ->
        applyArtworkChoice(context, episode, kind, selectedUrl)
    }
}
