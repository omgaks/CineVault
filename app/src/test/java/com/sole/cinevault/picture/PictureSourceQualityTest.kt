package com.sole.cinevault.picture

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureSourceQualityTest {
    private fun profile(
        resolution: PictureSourceResolution, quality: PictureSourceQuality = PictureSourceQuality.MEDIUM,
        grain: PictureGrain = PictureGrain.UNKNOWN, hdr: Boolean = false,
    ) = PictureSourceQualityProfile(resolution, quality, PictureSourceIntelligence.classifyScalingNeed(resolution),
        "HEVC", 8, 24f, hdr, grain)

    @Test fun `grain bands come from measured noise`() {
        assertEquals(PictureGrain.UNKNOWN, PictureSourceQualityProfiler.grainFrom(null))
        assertEquals(PictureGrain.NONE, PictureSourceQualityProfiler.grainFrom(0.001f))
        assertEquals(PictureGrain.LIGHT, PictureSourceQualityProfiler.grainFrom(0.005f))
        assertEquals(PictureGrain.HEAVY, PictureSourceQualityProfiler.grainFrom(0.02f))
    }

    @Test fun `profile reads format facts and estimates bitrate when missing`() {
        val format = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H265).setWidth(1920).setHeight(1080)
            .setFrameRate(23.976f)
            .setColorInfo(ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_SDR).setLumaBitdepth(10).build())
            .build()
        val p = PictureSourceQualityProfiler.profile(format, estimatedBitrate = 2_000_000L, medianNoise = 0.012f)
        assertEquals(PictureSourceResolution.FULL_HD, p.resolution)
        assertEquals(PictureSourceQuality.LOW, p.quality)
        assertEquals("HEVC", p.codec)
        assertEquals(10, p.bitDepth)
        assertEquals(PictureGrain.HEAVY, p.grain)
        assertEquals(false, p.hdr)
    }

    @Test fun `high quality 4K film gets restrained detail`() {
        val a = PictureSourceQualityPolicy.adjust(PictureContent.FILM, profile(PictureSourceResolution.UHD, PictureSourceQuality.HIGH))
        assertTrue(a.sharpenScale < 1f)
        assertEquals(0f, a.debandShift, 0f)
    }

    @Test fun `grain-heavy film keeps its grain and is sharpened less`() {
        val a = PictureSourceQualityPolicy.adjust(PictureContent.FILM, profile(PictureSourceResolution.FULL_HD, grain = PictureGrain.HEAVY))
        assertTrue(a.sharpenScale < 1f)
        assertTrue(a.debandShift < 0f)
        assertEquals(0f, a.grainScale, 0f)
    }

    @Test fun `low resolution compressed film gets gentle clean-up`() {
        val a = PictureSourceQualityPolicy.adjust(PictureContent.FILM, profile(PictureSourceResolution.SD, PictureSourceQuality.LOW))
        assertTrue(a.debandShift > 0f)
    }

    @Test fun `CGI animation protects smooth shading and HDR is left alone`() {
        assertTrue(PictureSourceQualityPolicy.adjust(PictureContent.ANIMATION, profile(PictureSourceResolution.FULL_HD)).sharpenScale < 1f)
        assertEquals(PictureSourceQualityPolicy.Adjust.NONE,
            PictureSourceQualityPolicy.adjust(PictureContent.FILM, profile(PictureSourceResolution.UHD, hdr = true)))
    }

    @Test fun `adjusted presets stay inside slider range and default calls are unchanged`() {
        val base = PictureSettings(preset = PicturePreset.SHARP)
        val plain = PictureProfiles.withPreset(base, PicturePreset.SHARP, PictureContent.FILM)
        assertEquals(PictureProfiles.tune(PicturePreset.SHARP, PictureContent.FILM).sharpen, plain.sharpen, 0f)
        val tuned = PictureProfiles.withPreset(base, PicturePreset.SHARP, PictureContent.FILM,
            PictureSourceQualityPolicy.Adjust(0.5f, 0.9f, 0f, "test"))
        assertTrue(tuned.sharpen in 0f..1f && tuned.deband in 0f..1f)
        assertEquals(0f, tuned.grain, 0f)
    }
}
