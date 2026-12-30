package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PictureReferenceTest {
    @Test fun `source facts use only known values`() {
        assertNull(pictureSourceFacts(PictureSourceQualityProfile.UNKNOWN))
        val p = PictureSourceQualityProfile(PictureSourceResolution.FULL_HD, PictureSourceQuality.MEDIUM,
            PictureSourceScalingNeed.LIGHT, "HEVC", 10, 23.976f, hdr = false, grain = PictureGrain.UNKNOWN)
        assertEquals("1080p · HEVC · 10-bit · 24 fps", pictureSourceFacts(p))
        assertEquals("4K · HDR", pictureSourceFacts(PictureSourceQualityProfile.UNKNOWN.copy(
            resolution = PictureSourceResolution.UHD, hdr = true)))
    }

    @Test fun `profile line is honest about where the answer came from`() {
        assertEquals("Film · Safe fallback", pictureProfileLine(PictureClassification.SAFE_FALLBACK))
        assertEquals("Anime · Manual", pictureProfileLine(PictureClassification.manual(PictureContent.ANIME)))
        assertEquals("Animation · Combined evidence · high", pictureProfileLine(PictureClassification(
            PictureContent.ANIMATION, PictureConfidence.HIGH, PictureEvidenceSource.COMBINED, "x")))
        assertEquals("Anime · Visual analysis · low", pictureProfileLine(PictureClassification(
            PictureContent.ANIME, PictureConfidence.LOW, PictureEvidenceSource.VISUAL, "x")))
    }
}
