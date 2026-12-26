package com.sole.cinevault.picture

/**
 * P2 Slice 4 bridge between the premium Experience/Quality UX and the existing
 * proven PictureSettings/rendering pipeline.
 *
 * This deliberately contains no Compose or Android types so the mapping stays
 * deterministic and can be locked by plain JVM tests before the panel is wired.
 */
object PictureExperienceBridge {

    fun selectedFamily(settings: PictureSettings): PictureExperienceFamily =
        when (settings.content) {
            PictureContent.AUTO -> PictureExperienceFamily.AUTO
            PictureContent.ANIME -> PictureExperienceFamily.ANIME
            PictureContent.ANIMATION -> PictureExperienceFamily.ANIMATION
            PictureContent.FILM -> PictureExperienceFamily.MOVIE
        }

    fun contentFor(family: PictureExperienceFamily): PictureContent =
        when (family) {
            PictureExperienceFamily.AUTO -> PictureContent.AUTO
            PictureExperienceFamily.ANIME -> PictureContent.ANIME
            PictureExperienceFamily.ANIMATION -> PictureContent.ANIMATION
            PictureExperienceFamily.MOVIE -> PictureContent.FILM
        }

    fun qualityFor(settings: PictureSettings): PictureQualityTier =
        when {
            settings.intensity < 0.72f -> PictureQualityTier.ECO
            settings.intensity >= 0.96f -> PictureQualityTier.MAX
            else -> PictureQualityTier.BALANCED
        }

    fun intensityFor(tier: PictureQualityTier): Float =
        when (tier) {
            PictureQualityTier.ECO -> 0.62f
            PictureQualityTier.BALANCED -> 0.90f
            PictureQualityTier.MAX -> 1.00f
        }
}
