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
        2, record?.localRevision, record?.inspectedAt,
        resolveStyle(pictureEvidenceFor(fileName, exact), record),
        exact?.let { com.sole.cinevault.library.filmVersion(it, confirmed, facts).evidence },
    )
}

/** Private part of the existing inspection record. No title, file name, path or provider credentials. */
internal data class StyleMemo(
    val schema: Int?, val content: String?, val confidence: String?, val source: String?,
    val tmdb: Int?, val kind: String?,
)

internal fun embeddedStyleTag(text: String): String? {
    val genres = PictureContentDetector.normalizeGenres(listOf(text))
    return when {
        "anime" in genres -> "anime"
        "animation" in genres -> "animation"
        else -> null
    }
}

internal fun rememberStyleEvidence(
    path: String, row: VideoWithMetadata?, record: com.sole.cinevault.mediainfo.MediaInfoRecord,
): com.sole.cinevault.mediainfo.MediaInfoRecord {
    if (record.localRevision == null || row?.video?.path != path) return record
    val evidence = pictureEvidenceFor(row.video.name, row)
    val result = resolveStyle(evidence, record.copy(styleMemo = null))
    if (result.confidence == PictureConfidence.LOW ||
        result.source !in setOf(PictureEvidenceSource.LIBRARY, PictureEvidenceSource.COMBINED)) return record
    return record.copy(styleMemo = StyleMemo(1, result.content.name, result.confidence.name,
        result.source.name, evidence.tmdbId, evidence.type))
}

internal fun resolveStyle(e: PictureEvidence, record: com.sole.cinevault.mediainfo.MediaInfoRecord?): PictureClassification {
    val direct = PictureContentDetector.classify(e)
    if (record?.localRevision == null || e.genres.any { it.isNotBlank() }) return direct
    // A plot keyword is not a genre. Preserve explicit editorial evidence, including live action.
    val hasKeywords = e.keywords.any { it.isNotBlank() }
    if (hasKeywords && !direct.conservative && direct.source in setOf(PictureEvidenceSource.LIBRARY, PictureEvidenceSource.COMBINED)) return direct
    val saved = record.styleMemo?.takeIf { it.schema == 1 &&
        (e.tmdbId == null || e.tmdbId == it.tmdb) && (e.type.isBlank() || e.type == it.kind) }
    if (saved != null && !hasKeywords && e.language.isNullOrBlank()) {
        val style = PictureContent.entries.firstOrNull { it.name == saved.content && it != PictureContent.AUTO }
        val confidence = PictureConfidence.entries.firstOrNull { it.name == saved.confidence }
        if (style != null && confidence != null && saved.source in setOf("LIBRARY", "COMBINED"))
            return PictureClassification(style, confidence, PictureEvidenceSource.LIBRARY, "cached evidence for this file revision")
    }
    val tag = record.embeddedStyle?.let(::embeddedStyleTag) ?: return direct
    return PictureContentDetector.classify(e.copy(genres = listOf(tag))).copy(
        confidence = PictureConfidence.MEDIUM, reason = "embedded genre · $tag")
}
