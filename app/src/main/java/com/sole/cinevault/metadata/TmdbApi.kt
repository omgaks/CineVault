package com.sole.cinevault.metadata

import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface TmdbApi {
    @GET("search/movie")
    suspend fun searchMovie(
        @Header("Authorization") bearerToken: String,
        @Query("query") query: String,
        // FIX: previously no way to filter by year at all — every caller
        // had to embed a year (if any) directly into the free-text query
        // string itself, which TMDB's search doesn't handle well (a year
        // isn't part of a movie's actual title, and mixing it into the
        // text query can suppress otherwise-good matches rather than
        // narrow them). TMDB's search endpoint has always supported year
        // filtering as its OWN separate parameter — this just actually
        // uses it. Optional/nullable so existing callers that don't pass
        // a year keep behaving exactly as before.
        @Query("primary_release_year") primaryReleaseYear: String? = null,
        @Query("language") language: String? = null
    ): TmdbMovieSearchResponse

    @GET("search/tv")
    suspend fun searchTv(
        @Header("Authorization") bearerToken: String,
        @Query("query") query: String,
        @Query("language") language: String? = null
    ): TmdbTvSearchResponse

    @GET("movie/{movie_id}/credits")
    suspend fun getMovieCredits(
        @Header("Authorization") bearerToken: String,
        @Path("movie_id") movieId: Int,
        @Query("language") language: String? = null
    ): TmdbCreditsResponse

    @GET("tv/{series_id}/credits")
    suspend fun getTvCredits(
        @Header("Authorization") bearerToken: String,
        @Path("series_id") seriesId: Int,
        @Query("language") language: String? = null
    ): TmdbCreditsResponse

    @GET("tv/{series_id}/season/{season_number}/episode/{episode_number}")
    suspend fun getEpisodeDetails(
        @Header("Authorization") bearerToken: String,
        @Path("series_id") seriesId: Int,
        @Path("season_number") seasonNumber: Int,
        @Path("episode_number") episodeNumber: Int,
        @Query("language") language: String? = null
    ): TmdbEpisode

    @GET("tv/{series_id}/season/{season_number}")
    suspend fun getTvSeason(
        @Header("Authorization") bearerToken: String,
        @Path("series_id") seriesId: Int,
        @Path("season_number") seasonNumber: Int,
        @Query("language") language: String? = null
    ): TmdbSeasonDetails

    @GET("movie/{movie_id}/release_dates")
    suspend fun getMovieReleaseDates(
        @Header("Authorization") bearerToken: String,
        @Path("movie_id") movieId: Int
    ): TmdbReleaseDatesResponse

    @GET("tv/{series_id}/content_ratings")
    suspend fun getTvContentRatings(
        @Header("Authorization") bearerToken: String,
        @Path("series_id") seriesId: Int
    ): TmdbContentRatingsResponse

    @GET("movie/{movie_id}/external_ids")
    suspend fun getMovieExternalIds(
        @Header("Authorization") bearerToken: String,
        @Path("movie_id") movieId: Int
    ): TmdbExternalIds

    @GET("tv/{series_id}/external_ids")
    suspend fun getTvExternalIds(
        @Header("Authorization") bearerToken: String,
        @Path("series_id") seriesId: Int
    ): TmdbExternalIds

    @GET("movie/{movie_id}/images")
    suspend fun getMovieImages(
        @Header("Authorization") bearerToken: String?,
        @Path("movie_id") movieId: Int,
        @Query("include_image_language") languages: String? = null,
        @Query("api_key") apiKey: String? = null
    ): TmdbImagesResponse

    @GET("tv/{series_id}/images")
    suspend fun getTvImages(
        @Header("Authorization") bearerToken: String?,
        @Path("series_id") seriesId: Int,
        @Query("include_image_language") languages: String? = null,
        @Query("api_key") apiKey: String? = null
    ): TmdbImagesResponse

    // ── Media intelligence additions ───────────────────────────────────────
    // append_to_response bundles credits AND keywords into the SAME
    // response as genres/collection — zero extra network round-trips.
    @GET("movie/{movie_id}")
    suspend fun getMovieDetails(
        @Header("Authorization") bearerToken: String,
        @Path("movie_id") movieId: Int,
        @Query("append_to_response") appendToResponse: String = "credits,keywords",
        @Query("language") language: String? = null
    ): TmdbMovieDetails

    @GET("tv/{series_id}")
    suspend fun getTvDetails(
        @Header("Authorization") bearerToken: String,
        @Path("series_id") seriesId: Int,
        @Query("append_to_response") appendToResponse: String = "credits,keywords",
        @Query("language") language: String? = null
    ): TmdbTvDetails

    // ── Collections V2 ─────────────────────────────────────────────────────
    // The full franchise list for a TMDB collection: every film it contains,
    // owned or not. Previously CineVault stored belongs_to_collection.id but
    // never asked TMDB what else is in that collection.
    @GET("collection/{collection_id}")
    suspend fun getCollection(
        @Header("Authorization") bearerToken: String,
        @Path("collection_id") collectionId: Int,
        @Query("language") language: String? = null
    ): TmdbCollectionDetails

    // One round-trip for the "missing film" sheet: runtime/rating/overview
    // plus trailer videos plus streaming providers (JustWatch data via TMDB).
    @GET("movie/{movie_id}")
    suspend fun getMovieExtras(
        @Header("Authorization") bearerToken: String,
        @Path("movie_id") movieId: Int,
        @Query("append_to_response") appendToResponse: String = "videos,watch/providers",
        @Query("language") language: String? = null
    ): TmdbMovieExtras

    // Slice B: resolve a franchise's collection id from its NAME, so no TMDB ids are
    // hardcoded in the app. Result is cached forever (ids don't change).
    @GET("search/collection")
    suspend fun searchCollection(
        @Header("Authorization") bearerToken: String,
        @Query("query") query: String,
        @Query("language") language: String? = null
    ): TmdbCollectionSearchResponse
}

data class TmdbExternalIds(
    val imdb_id: String?,
    val tvdb_id: Int? = null
)

data class TmdbReleaseDatesResponse(val results: List<TmdbCountryReleases> = emptyList())
data class TmdbCountryReleases(
    val iso_3166_1: String = "",
    val release_dates: List<TmdbReleaseCertification> = emptyList()
)
data class TmdbReleaseCertification(val certification: String = "")
data class TmdbContentRatingsResponse(val results: List<TmdbCountryRating> = emptyList())
data class TmdbCountryRating(val iso_3166_1: String = "", val rating: String = "")
