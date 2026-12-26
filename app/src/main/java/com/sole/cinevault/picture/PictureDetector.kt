package com.sole.cinevault.picture

/** How sure the classifier is. Only MEDIUM or better may unlock content-specific heavy processing. */
enum class PictureConfidence { LOW, MEDIUM, HIGH }

/** Where the decision came from, shown to the user as "Auto · Film — Library". */
enum class PictureEvidenceSource(val label: String) {
    MANUAL("Manual"),
    /** A manual choice the user applied to the whole series; inherited by this episode. */
    SERIES("Series choice"),
    /** Your choice for another copy of the same film, for example its 2D version. */
    SAME_FILM("Your choice for this film"),
    LIBRARY("Library"),
    VISUAL("Visual analysis"),
    COMBINED("Combined evidence"),
    FILENAME("Release name"),
    FALLBACK("Safe fallback"),
}

/**
 * One authoritative classification result. [content] is never AUTO: an uncertain result is a
 * conservative Film fallback with [source] FALLBACK, not an accidental fourth processing mode.
 */
data class PictureClassification(
    val content: PictureContent,
    val confidence: PictureConfidence,
    val source: PictureEvidenceSource,
    /** Short, privacy-safe reason (no paths or titles). */
    val reason: String,
    /** Evidence that pointed elsewhere, when any. */
    val conflict: String? = null,
) {
    init { require(content != PictureContent.AUTO) { "Classification must resolve to a profile" } }

    /** Uncertain results get restrained strength. */
    val conservative: Boolean get() = source == PictureEvidenceSource.FALLBACK || confidence == PictureConfidence.LOW

    /**
     * Anime-only heavy stages (enlargement) need explicit user choice, or corroborated
     * reliable evidence: library metadata (alone or combined) at MEDIUM or better. A release
     * group in the file name alone, or a visual-only result, never qualifies.
     */
    val heavyAnimeEligible: Boolean
        get() = content == PictureContent.ANIME && when (source) {
            PictureEvidenceSource.MANUAL, PictureEvidenceSource.SERIES, PictureEvidenceSource.SAME_FILM -> true
            PictureEvidenceSource.LIBRARY, PictureEvidenceSource.COMBINED -> confidence != PictureConfidence.LOW
            PictureEvidenceSource.FILENAME, PictureEvidenceSource.VISUAL, PictureEvidenceSource.FALLBACK -> false
        }

    companion object {
        val SAFE_FALLBACK = PictureClassification(
            PictureContent.FILM, PictureConfidence.LOW, PictureEvidenceSource.FALLBACK, "no reliable evidence yet")

        fun manual(content: PictureContent) = PictureClassification(
            content, PictureConfidence.HIGH, PictureEvidenceSource.MANUAL, "chosen by you")

        fun series(content: PictureContent) = PictureClassification(
            content, PictureConfidence.HIGH, PictureEvidenceSource.SERIES, "chosen by you for the whole series")

        fun sameFilm(content: PictureContent) = PictureClassification(
            content, PictureConfidence.HIGH, PictureEvidenceSource.SAME_FILM, "chosen by you on another copy")
    }
}

/** Everything the classifier may consider. All fields are optional evidence. */
data class PictureEvidence(
    val fileName: String,
    val title: String = "",
    val genres: List<String> = emptyList(),
    val type: String = "",
    val tmdbId: Int? = null,
    val language: String? = null,
    val keywords: List<String> = emptyList(),
)

/**
 * The single content classifier (it replaces the old classify()/detect() pair, of which only
 * classify() was reachable). Decision order:
 *
 * 1. Library metadata with a verified TMDB identity is reliable: no Animation genre means Film,
 *    including Japanese live action and live-action remakes.
 * 2. Animation metadata splits into Anime (Japanese origin, explicit "anime", or corroborating
 *    release/script/title evidence) and Animation (everything else). Chinese and Korean
 *    animation stays Animation at MEDIUM confidence: style varies and visual analysis decides.
 * 3. Without metadata, a known anime fansub release group is MEDIUM anime evidence; Japanese
 *    script, "anime" in a name and known titles only corroborate and never decide alone.
 * 4. Otherwise: a conservative Film fallback that says so honestly.
 */
object PictureContentDetector {

    private val animeReleaseGroups = Regex(
        "\\[(subsplease|erai-raws|horriblesubs|judas|ember|animetime|anime time|asw|yameii|" +
            "sallysubs|ohys-raws|neo-raws|mtbb|df68|tsundere)\\]",
        RegexOption.IGNORE_CASE,
    )

    private val animeWord = Regex("\\banime\\b", RegexOption.IGNORE_CASE)

    /**
     * Well-known Japanese animated titles often stored under English/romanised names, where no
     * Japanese script or fansub tag exists. Corroboration only, never decisive on its own.
     */
    private val japaneseAnimationTitleHint = Regex(
        "\\b(demon slayer|kimetsu no yaiba|mononoke|nausicaa|totoro|ponyo|kiki'?s delivery service|" +
            "spirited away|howl'?s moving castle|castle in the sky|grave of the fireflies|the wind rises|" +
            "porco rosso|only yesterday|whisper of the heart|the cat returns|tale of the princess kaguya|" +
            "when marnie was there|akira|perfect blue|paprika|ghost in the shell|your name|" +
            "weathering with you|suzume|wolf children|summer wars|a silent voice)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val liveActionKeywords = setOf("live action", "live-action", "live action remake", "live action adaptation")
    private val animeKeywords = setOf("anime", "japanese animation")
    private val animationKeywords = setOf(
        "animation", "computer animation", "2d animation", "3d animation", "adult animation",
        "stop motion", "stop-motion", "hand-drawn animation", "cartoon", "donghua",
    )
    private val eastAsianNonJapanese = setOf("zh", "cn", "chi", "zho", "cmn", "yue", "ko", "kor")

    /**
     * Splits TMDB genre text into comparable words. TV genres arrive combined ("Action &
     * Adventure", "Sci-Fi & Fantasy", "War & Politics"); older records use "," or "|".
     */
    fun normalizeGenres(genres: List<String>): Set<String> =
        genres.asSequence()
            .flatMap { it.split(',', '|', '&', '/').asSequence() }
            .map { it.trim().lowercase().replace(Regex("\\s+"), " ") }
            .map { if (it == "sci-fi" || it == "scifi") "science fiction" else it }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun languageCode(language: String?): String? =
        language?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')?.takeIf { it.isNotEmpty() }

    fun classify(evidence: PictureEvidence): PictureClassification {
        val tags = normalizeGenres(evidence.genres)
        val keys = evidence.keywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val type = evidence.type.trim().lowercase()
        val verifiedIdentity = type in setOf("movie", "tv") && (evidence.tmdbId ?: 0) > 0
        val name = "${evidence.title} ${evidence.fileName}".replace(Regex("[._]+"), " ").trim()
        val lang = languageCode(evidence.language)
        val japanese = lang in setOf("ja", "jpn", "japanese")
        val eastAsian = lang in eastAsianNonJapanese

        // Genres are the reliable signal. Keywords decide only when genres are missing: a
        // live-action adaptation may carry an "anime" keyword while its genres are not animation.
        val animatedGenre = "animation" in tags || "anime" in tags
        val animatedKeyword = keys.any { it in animationKeywords || it in animeKeywords }
        val animatedMeta = animatedGenre || (tags.isEmpty() && animatedKeyword)
        val explicitAnime = "anime" in tags || (keys.any { it in animeKeywords } && animatedMeta)
        val keywordConflict = tags.isNotEmpty() && !animatedGenre && animatedKeyword
        val liveActionMeta = keys.any { it in liveActionKeywords }

        val fansub = animeReleaseGroups.containsMatchIn(name)
        val japaneseScript = name.any { it in '\u3040'..'\u30FF' }
        val corroboration = listOfNotNull(
            "anime release group".takeIf { fansub },
            "Japanese script".takeIf { japaneseScript },
            "\"anime\" in name".takeIf { animeWord.containsMatchIn(name) },
            "known anime title".takeIf { japaneseAnimationTitleHint.containsMatchIn(name) },
        )

        // 1-2. Metadata says animated.
        if (animatedMeta && !liveActionMeta) {
            val source = if (corroboration.isEmpty()) PictureEvidenceSource.LIBRARY else PictureEvidenceSource.COMBINED
            return when {
                explicitAnime || japanese -> PictureClassification(
                    PictureContent.ANIME, PictureConfidence.HIGH, source,
                    if (explicitAnime) "library marks it as anime" else "animated, Japanese original language")
                corroboration.isNotEmpty() && !eastAsian -> PictureClassification(
                    PictureContent.ANIME, PictureConfidence.MEDIUM, PictureEvidenceSource.COMBINED,
                    "animated, with ${corroboration.joinToString()}")
                eastAsian -> PictureClassification(
                    PictureContent.ANIMATION, PictureConfidence.MEDIUM, PictureEvidenceSource.LIBRARY,
                    "animated, Chinese or Korean origin", conflict = "art style varies; may look like anime")
                else -> PictureClassification(
                    PictureContent.ANIMATION,
                    if (verifiedIdentity) PictureConfidence.HIGH else PictureConfidence.MEDIUM,
                    PictureEvidenceSource.LIBRARY, "library marks it as animation")
            }
        }

        // 1. Reliable non-animation metadata: Film, whatever the language or file name says.
        if (tags.isNotEmpty() || liveActionMeta) {
            val conflict = listOfNotNull(
                "animation keyword without an Animation genre".takeIf { keywordConflict },
                corroboration.takeIf { it.isNotEmpty() }?.let { "name hints at anime (${it.joinToString()})" },
            ).joinToString("; ").ifEmpty { null }
            return PictureClassification(
                PictureContent.FILM,
                if (verifiedIdentity || liveActionMeta) PictureConfidence.HIGH else PictureConfidence.MEDIUM,
                PictureEvidenceSource.LIBRARY,
                if (liveActionMeta) "library marks it as live action" else "library genres are not animation",
                conflict,
            )
        }

        // 3. No usable metadata. A dedicated anime release group is identity-grade evidence.
        if (fansub) {
            return PictureClassification(
                PictureContent.ANIME, PictureConfidence.MEDIUM, PictureEvidenceSource.FILENAME,
                "anime release group in the file name")
        }

        // 4. Corroboration alone (Japanese script, known title, "anime" word) is not enough.
        //    Say honestly whether the library match is missing or only incomplete.
        val reason = when {
            verifiedIdentity -> "library match has no genres yet"
            else -> "no library match yet"
        }
        val conflict = corroboration.takeIf { it.isNotEmpty() }?.let { "name hints at anime (${it.joinToString()})" }
        return if (!verifiedIdentity && conflict == null) PictureClassification.SAFE_FALLBACK
        else PictureClassification.SAFE_FALLBACK.copy(reason = reason, conflict = conflict)
    }
}

/**
 * Merges the library answer with the experimental visual verdict.
 *
 * - Reliable library metadata (HIGH) is never overruled; agreement or disagreement is noted.
 * - Library Animation + a picture that looks like anime resolves the art style (for example
 *   Chinese or Korean 2D animation) to Anime at MEDIUM.
 * - Medium library evidence that agrees becomes HIGH; disagreement is noted, not acted on.
 * - With no reliable metadata, the picture decides, but only at LOW confidence: restrained
 *   strength, and never the heavy enlargement stage.
 * - Release-name evidence keeps its provenance: the picture agreeing never turns it into
 *   COMBINED evidence, so filename + visual can never unlock enlargement.
 * - Mixed or inconclusive frames (hybrid productions, stylised films) change nothing.
 */
object PictureClassificationCombiner {
    fun combine(
        library: PictureClassification,
        visual: com.sole.cinevault.picture.visual.VisualVerdict?,
    ): PictureClassification {
        if (library.source in setOf(PictureEvidenceSource.MANUAL, PictureEvidenceSource.SERIES, PictureEvidenceSource.SAME_FILM)) return library
        val seen = visual?.content ?: return if (visual?.mixed == true)
            library.copy(conflict = library.conflict ?: "picture frames were mixed") else library
        val looks = "picture looks like ${seen.label.lowercase()}"
        return when {
            library.confidence == PictureConfidence.HIGH ->
                if (seen == library.content) library.copy(source = PictureEvidenceSource.COMBINED)
                else library.copy(conflict = looks)

            library.source == PictureEvidenceSource.FALLBACK -> PictureClassification(
                seen, PictureConfidence.LOW, PictureEvidenceSource.VISUAL,
                "${visual.reason}; no reliable library match",
                conflict = library.conflict,
            )

            // Provenance: only reliable library evidence may become COMBINED (enlargement-eligible).
            // A release-name answer that the picture agrees with stays a release-name answer.
            library.source != PictureEvidenceSource.LIBRARY && library.source != PictureEvidenceSource.COMBINED ->
                if (seen == library.content) library.copy(reason = "${library.reason}; $looks too")
                else library.copy(conflict = looks)

            seen == library.content -> library.copy(
                confidence = PictureConfidence.HIGH, source = PictureEvidenceSource.COMBINED,
                reason = "${library.reason}; $looks too")

            library.content == PictureContent.ANIMATION && seen == PictureContent.ANIME &&
                visual.confidence == PictureConfidence.MEDIUM -> PictureClassification(
                PictureContent.ANIME, PictureConfidence.MEDIUM, PictureEvidenceSource.COMBINED,
                "library says animated; $looks")

            else -> library.copy(conflict = looks)
        }
    }
}
