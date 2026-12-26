package com.sole.cinevault.picture

import com.sole.cinevault.VideoWithMetadata

/**
 * The one bridge from a library record to classifier evidence, used by the player. Records
 * read back from the library cache come through Gson, which skips Kotlin defaults: absent
 * lists arrive as null and are treated as empty here.
 */
internal fun pictureEvidenceFor(fileName: String, meta: VideoWithMetadata?): PictureEvidence {
    return PictureEvidence(
        fileName = fileName,
        title = meta?.title ?: "",
        genres = meta?.genres ?: emptyList(),
        type = meta?.type ?: "",
        tmdbId = meta?.tmdbId,
        language = meta?.originalLanguage,
        keywords = meta?.metadataKeywords ?: emptyList(),
    )
}
