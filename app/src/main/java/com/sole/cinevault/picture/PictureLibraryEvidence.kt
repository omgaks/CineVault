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

/** Ephemeral view of existing sources. Never persists a second copy or authorizes colour processing. */
internal data class ContentSnapshot(
    val version: Int,
    val revision: String?,
    val inspectedAt: Long?,
    val editorial: PictureClassification,
    val layout: com.sole.cinevault.glasses.stereo.StereoEvidence?,
)

internal fun contentSnapshot(
    path: String, fileName: String, row: VideoWithMetadata?,
    record: com.sole.cinevault.mediainfo.MediaInfoRecord?,
    confirmed: com.sole.cinevault.glasses.stereo.PackingChoice?,
): ContentSnapshot {
    val exact = row?.takeIf { it.video.path == path }
    val track = record?.video
    val facts = track?.let { com.sole.cinevault.library.StereoFacts(it.width, it.height, it.stereo) }
    return ContentSnapshot(
        1, record?.localRevision, record?.inspectedAt,
        PictureContentDetector.classify(pictureEvidenceFor(fileName, exact)),
        exact?.let { com.sole.cinevault.library.filmVersion(it, confirmed, facts).evidence },
    )
}
