package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Test

class PictureExperienceBridgeTest {

    @Test
    fun selectedFamily_mapsExistingContentWithoutChangingMeaning() {
        assertEquals(
            PictureExperienceFamily.AUTO,
            PictureExperienceBridge.selectedFamily(PictureSettings(content = PictureContent.AUTO)),
        )
        assertEquals(
            PictureExperienceFamily.ANIME,
            PictureExperienceBridge.selectedFamily(PictureSettings(content = PictureContent.ANIME)),
        )
        assertEquals(
            PictureExperienceFamily.ANIMATION,
            PictureExperienceBridge.selectedFamily(PictureSettings(content = PictureContent.ANIMATION)),
        )
        assertEquals(
            PictureExperienceFamily.MOVIE,
            PictureExperienceBridge.selectedFamily(PictureSettings(content = PictureContent.FILM)),
        )
    }

    @Test
    fun qualityTiers_mapToStableExistingIntensityControl() {
        assertEquals(0.62f, PictureExperienceBridge.intensityFor(PictureQualityTier.ECO), 0.0001f)
        assertEquals(0.90f, PictureExperienceBridge.intensityFor(PictureQualityTier.BALANCED), 0.0001f)
        assertEquals(1.00f, PictureExperienceBridge.intensityFor(PictureQualityTier.MAX), 0.0001f)

        assertEquals(
            PictureQualityTier.ECO,
            PictureExperienceBridge.qualityFor(PictureSettings(intensity = 0.62f)),
        )
        assertEquals(
            PictureQualityTier.BALANCED,
            PictureExperienceBridge.qualityFor(PictureSettings(intensity = 0.90f)),
        )
        assertEquals(
            PictureQualityTier.MAX,
            PictureExperienceBridge.qualityFor(PictureSettings(intensity = 1.00f)),
        )
    }
}
