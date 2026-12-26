package com.sole.cinevault

import com.sole.cinevault.library.VideoFile
import androidx.compose.runtime.Immutable

@Immutable
data class CastEntry(
    val id: Int,
    val name: String,
    val profilePath: String?
)

@Immutable
data class VideoWithMetadata(
    val video: VideoFile,
    val title: String,
    val subtitle: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val episodeStill: String? = null,
    val overview: String?,
    val rating: Double?,
    val imdbRating: String? = null,
    val rottenTomatoesRating: String? = null,
    val tmdbId: Int? = null,
    val type: String,
    val genres: List<String> = emptyList(),
    val director: String? = null,
    val collectionId: Int? = null,
    val collectionName: String? = null,
    val curatedCollections: List<String> = emptyList(),
    val cast: List<CastEntry> = emptyList(),
    // Evidence for Picture Enhancement's content classifier (PictureContentDetector).
    // The unfinished F2 subtype/confidence/source/evidence/version fields were never written
    // or read and were removed; Gson ignores them in older cached library JSON.
    val originalLanguage: String? = null,
    val metadataKeywords: List<String> = emptyList(),
)
