package com.sole.cinevault.glasses.stereo

internal enum class PackingChoice(val label: String, val mode: StereoPlaybackMode?, val full: Boolean? = null) {
    AUTO("Auto", null), MONO("2D", StereoPlaybackMode.NORMAL_2D),
    HALF_SBS("Half SBS", StereoPlaybackMode.SIDE_BY_SIDE, false),
    FULL_SBS("Full SBS", StereoPlaybackMode.SIDE_BY_SIDE, true),
    HALF_TB("Half T/B", StereoPlaybackMode.TOP_BOTTOM, false),
    FULL_TB("Full T/B", StereoPlaybackMode.TOP_BOTTOM, true)
}

/** Source orientation and pixel ratio before video effects. No URI or provider credentials. */
internal data class TechnicalMedia(
    val width: Int, val height: Int, val pixelRatio: Float,
    val codec: String?, val transfer: Int?, val declared: StereoPlaybackMode?,
    val name: String,
    /** Immediate parent folder name only (never logged); B12-16 evidence, suggestion only. */
    val parent: String = "",
) {
    /** B12-16: canonical classification for the panel, notices and library. */
    fun evidence(confirmed: PackingChoice?): StereoEvidence =
        StereoPlaybackDetector.classify(name, parent, width, height, declared, confirmed)

    fun resolved(packing: PackingChoice, global: StereoModeChoice, external: Boolean): StereoPlaybackDecision {
        val auto = evidence(packing)
        val mode = when {
            global == StereoModeChoice.OFF -> StereoPlaybackMode.NORMAL_2D
            else -> packing.mode
        }
        val detected = if (auto.kind == StereoEvidenceKind.DETECTED && auto.suggested != null)
            StereoPlaybackDecision(auto.suggested, StereoDetectionConfidence.STRONG, auto.reason)
        else StereoPlaybackDecision(StereoPlaybackMode.NORMAL_2D, StereoDetectionConfidence.NONE, auto.reason)
        return StereoPlaybackPolicy.resolve(detected, external, mode)
    }

    fun decision(override: StereoPlaybackMode?, external: Boolean): StereoPlaybackDecision {
        val evidence = declared?.let {
            StereoPlaybackDecision(it, StereoDetectionConfidence.STRONG, "selected track")
        } ?: StereoPlaybackDetector.detect(name, name, width, height)
        return StereoPlaybackPolicy.resolve(evidence, external, override)
    }

    fun eyeAspect(mode: StereoPlaybackMode, packing: PackingChoice = PackingChoice.AUTO): Float {
        if (width <= 0 || height <= 0) return 16f / 9
        val ratio = width.toFloat() / height * pixelRatio.takeIf { it.isFinite() && it > 0f }.orOne()
        val tokens = name.lowercase().split(Regex("[^a-z0-9]+"))
        val full = packing.full ?: tokens.any { it in setOf("fsbs","ftab","fou","full") }
        val half = packing.full?.not() ?: tokens.any { it in setOf("hsbs","htab","hou","half") }
        return when (mode) {
            StereoPlaybackMode.NORMAL_2D -> ratio
            StereoPlaybackMode.SIDE_BY_SIDE -> if (full || (!half && ratio >= 3f)) ratio / 2 else ratio
            StereoPlaybackMode.TOP_BOTTOM -> if (full || (!half && ratio < 1.2f)) ratio * 2 else ratio
        }
    }
    private fun Float?.orOne() = this ?: 1f
}

internal data class OutputRequest(val mode: StereoPlaybackMode, val dual: Boolean) {
    val native get() = dual && mode == StereoPlaybackMode.SIDE_BY_SIDE
    val vertical get() = dual && mode == StereoPlaybackMode.TOP_BOTTOM
    fun applied(matches: Boolean) = EyePresentation(mode, dual, matches && dual)
}

// VideoSize can describe the packed effect output. Feeding it back into
// source detection changes both packing and fit after the first frame.
internal data class SourceGeometry(val width: Int, val height: Int, val par: Float) {
    fun oriented(rotation: Int, fallback: SourceGeometry): SourceGeometry {
        if (width <= 0 || height <= 0) return fallback
        val ratio = par.takeIf { it.isFinite() && it > 0f } ?: 1f
        return if (rotation == 90 || rotation == 270) SourceGeometry(height, width, 1f / ratio)
        else copy(par = ratio)
    }
}
