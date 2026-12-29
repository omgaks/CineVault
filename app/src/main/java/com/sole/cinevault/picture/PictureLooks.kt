package com.sole.cinevault.picture

/**
 * PRISM-06: which looks a film is offered and what they are called. The engine keeps one small set
 * of recipes; only the names and the choice of four change with the kind of film.
 */
object PictureLooks {
    data class Look(val preset: PicturePreset, val label: String)
    data class Adaptive(val base: PicturePreset, val reason: String)

    /** Auto and four looks. A saved look that isn't in this film's four is still shown, so it never vanishes. */
    fun offered(content: PictureContent, stereo: Boolean, selected: PicturePreset): List<Look> {
        val looks = when {
            stereo -> listOf(
                Look(PicturePreset.ADAPTIVE, "3D Auto"), Look(PicturePreset.NATURAL, "Natural 3D"),
                Look(PicturePreset.CINEMA, "Cinema 3D"), Look(PicturePreset.SHARP, "Crystal 3D"), Look(PicturePreset.COMFORT, "Comfort"))
            content == PictureContent.ANIME -> listOf(
                Look(PicturePreset.ADAPTIVE, "Auto"), Look(PicturePreset.NATURAL, "Natural"),
                Look(PicturePreset.SHARP, "Crystal Lines"), Look(PicturePreset.VIVID, "Vivid"), Look(PicturePreset.RESTORE, "Restoration"))
            content == PictureContent.ANIMATION -> listOf(
                Look(PicturePreset.ADAPTIVE, "Auto"), Look(PicturePreset.NATURAL, "Natural"),
                Look(PicturePreset.CINEMA, "Cinema"), Look(PicturePreset.SHARP, "Crystal"), Look(PicturePreset.RESTORE, "Smooth Gradients"))
            else -> listOf(
                Look(PicturePreset.ADAPTIVE, "Auto"), Look(PicturePreset.NATURAL, "Natural"),
                Look(PicturePreset.CINEMA, "Cinema"), Look(PicturePreset.SHARP, "Crystal Detail"), Look(PicturePreset.RESTORE, "Restoration"))
        }
        val hidden = selected != PicturePreset.OFF && selected != PicturePreset.CUSTOM && looks.none { it.preset == selected }
        return if (hidden) looks + Look(selected, selected.label) else looks
    }

    /**
     * What Auto uses. Smoothing is left out for films on purpose: in tools/prism/restore_bench.py it
     * moved compressed film further from its original, and helped only drawn pictures.
     */
    fun adaptive(content: PictureContent, quality: PictureSourceQualityProfile): Adaptive {
        val weak = quality.quality == PictureSourceQuality.LOW || quality.resolution == PictureSourceResolution.SD
        val drawn = content == PictureContent.ANIME || content == PictureContent.ANIMATION
        return when {
            drawn && weak -> Adaptive(PicturePreset.RESTORE, "gentler on a compressed drawn picture")
            quality.grain == PictureGrain.HEAVY -> Adaptive(PicturePreset.NATURAL, "keeps the film's grain")
            weak -> Adaptive(PicturePreset.NATURAL, "light touch, so detail isn't smoothed away")
            quality.resolution == PictureSourceResolution.UNKNOWN -> Adaptive(PicturePreset.NATURAL, "safe start until the source is known")
            else -> Adaptive(PicturePreset.NATURAL, "the source needs little help")
        }
    }

    /** The line under the looks: what is really applied, in the names this film's looks use. */
    fun appliedLine(settings: PictureSettings, content: PictureContent, stereo: Boolean, adaptive: Adaptive,
                    quality: PictureSourceQualityProfile = PictureSourceQualityProfile.UNKNOWN): String? {
        val look = when (settings.preset) {
            PicturePreset.OFF -> return null
            PicturePreset.ADAPTIVE -> quality.eye?.let { "Auto: " + PictureStereoLooks.autoReason(content, it, quality.grain) } ?: "Auto uses " + offered(content, stereo, adaptive.base).first { it.preset == adaptive.base }.label +
                ": " + adaptive.reason
            PicturePreset.CUSTOM -> "Your own Fine Tune settings"
            else -> null
        }
        val extra = if (settings.tone.neutral) null else "with your light and colour changes"
        return listOfNotNull(look, extra).joinToString(", ").replaceFirstChar(Char::uppercase).ifEmpty { null }
    }
}
