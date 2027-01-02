package com.sole.cinevault.picture

import org.junit.Assert.*
import org.junit.Test

class PictureSourceIntelligenceTest {
    @Test fun sourceResolution_drivesScalingNeed() {
        assertEquals(PictureSourceScalingNeed.STRONG,
            PictureSourceIntelligence.classifyScalingNeed(PictureSourceResolution.SD))
        assertEquals(PictureSourceScalingNeed.MODERATE,
            PictureSourceIntelligence.classifyScalingNeed(PictureSourceResolution.HD))
        assertEquals(PictureSourceScalingNeed.NONE,
            PictureSourceIntelligence.classifyScalingNeed(PictureSourceResolution.UHD))
    }

    @Test fun bitrateQuality_isResolutionAware() {
        assertEquals(PictureSourceQuality.LOW,
            PictureSourceIntelligence.classifyQuality(PictureSourceResolution.FULL_HD, 2_000_000))
        assertEquals(PictureSourceQuality.HIGH,
            PictureSourceIntelligence.classifyQuality(PictureSourceResolution.FULL_HD, 10_000_000))
    }

    @Test fun uhdRecommendation_remainsConservative() {
        val p = PictureSourceProfile(
            PictureContent.FILM, PictureSourceResolution.UHD,
            PictureSourceQuality.HIGH, PictureSourceScalingNeed.NONE
        )
        assertEquals(PictureQualityTier.ECO,
            PictureExperienceRecommender.recommend(p, PictureQualityTier.MAX).tier)
    }
}
