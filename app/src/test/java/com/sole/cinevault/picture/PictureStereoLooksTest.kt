package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRISM-10: what an eye really gets, and 3D looks that differ in what they do. */
class PictureStereoLooksTest {
    private val squeeze = PictureEyeSource.Squeeze.COLUMNS
    private fun eye(q: PictureSourceQuality = PictureSourceQuality.HIGH) = PictureEyeSource(960, 1080, squeeze, q)
    private val looks = listOf(PicturePreset.ADAPTIVE, PicturePreset.NATURAL, PicturePreset.CINEMA, PicturePreset.SHARP, PicturePreset.COMFORT)
    private val contents = listOf(PictureContent.FILM, PictureContent.ANIME, PictureContent.ANIMATION)
    private fun params(s: PictureSettings, e: PictureEyeSource?, rebuilt: Boolean = false, content: PictureContent = PictureContent.FILM) =
        PictureProfiles.toShaderParams(s, false, true, stereo = e != null, eye = e, rebuilt = rebuilt, detectedContent = content)
    private fun look(p: PicturePreset, e: PictureEyeSource?, c: PictureContent = PictureContent.FILM) =
        PictureProfiles.withPreset(PictureSettings(), p, c, eye = e)

    @Test fun theFilesSizeIsNotWhatOneEyeGets() {
        val half = PictureEyeSource.of(1920, 1080, false, 13_900_000)!!
        assertEquals(960, half.columns); assertEquals(1080, half.rows); assertEquals(squeeze, half.squeeze)
        val scope = PictureEyeSource.of(1916, 800, false, null)!!
        assertEquals(958, scope.columns); assertEquals(squeeze, scope.squeeze); assertEquals(PictureSourceQuality.UNKNOWN, scope.quality)
        val full = PictureEyeSource.of(3840, 1080, false, 20_000_000)!!
        assertEquals(1920, full.columns); assertEquals(PictureEyeSource.Squeeze.NONE, full.squeeze)
        val rows = PictureEyeSource.of(1920, 1080, true, null)!!
        assertEquals(540, rows.rows); assertEquals(PictureEyeSource.Squeeze.ROWS, rows.squeeze)
        assertEquals(PictureEyeSource.Squeeze.NONE, PictureEyeSource.of(1920, 2160, true, null)!!.squeeze)
        assertNull(PictureEyeSource.of(0, 0, false, null))
    }

    @Test fun aSqueezedFilmNeedsMoreBitsForTheSameQuality() {
        fun half(mbps: Double) = PictureEyeSource.of(1920, 1080, false, (mbps * 1e6).toLong())!!.quality
        assertEquals(PictureSourceQuality.LOW, half(5.0))            // the flat rule calls 5 Mbps medium
        assertEquals(PictureSourceQuality.MEDIUM, PictureSourceIntelligence.classifyQuality(PictureSourceResolution.FULL_HD, 5_000_000))
        assertEquals(PictureSourceQuality.MEDIUM, half(13.9)); assertEquals(PictureSourceQuality.HIGH, half(16.0))
        // Full side by side is two 1080p pictures, not a premium 4K film, and not a poor one at 9 Mbps.
        val full = PictureEyeSource.of(3840, 1080, false, 9_000_000)!!
        assertEquals(PictureSourceQuality.MEDIUM, full.quality)
        assertEquals(PictureSourceResolution.UHD, PictureSourceIntelligence.classifyResolution(3840, 1080))
    }

    @Test fun flatFilmsGetExactlyTheOldLooks() {
        for (c in contents) for (p in PicturePreset.entries - PicturePreset.OFF) {
            val s = look(p, null, c); val t = PictureProfiles.tune(if (p == PicturePreset.ADAPTIVE) PicturePreset.NATURAL else p, c)
            assertEquals(listOf(t.sharpen, t.deband, t.colour, t.grain, t.denoise), listOf(s.sharpen, s.deband, s.colour, s.grain, s.denoise))
            val x = params(s, null, content = c)
            assertEquals(0f, x.clarity, 0f); assertTrue(x.light.neutral && x.movieDetail); assertEquals(s.sharpen, x.sharpen, 0f)
        }
    }

    @Test fun everyLookHasAJobOfItsOwn() {
        for (c in contents) for (q in PictureSourceQuality.entries) {
            val r = looks.associateWith { PictureStereoLooks.recipe(it, c, eye(q)) }
            assertEquals(5, r.values.toSet().size)
            val crystal = r.getValue(PicturePreset.SHARP); val natural = r.getValue(PicturePreset.NATURAL)
            val cinema = r.getValue(PicturePreset.CINEMA); val comfort = r.getValue(PicturePreset.COMFORT)
            assertTrue("crystal has the most clarity", r.values.all { it === crystal || it.clarity < crystal.clarity })
            assertTrue("crystal doesn't win by sharpening", crystal.sharpen <= .5f)
            assertTrue("natural changes no light", natural.tone.neutral && natural.clarity == 0f)
            assertTrue("cinema shapes light and colour most", r.values.all { it === cinema || (it.tone.contrast < cinema.tone.contrast && it.colour < cinema.colour) })
            assertTrue("comfort only softens", comfort.clarity == 0f && comfort.sharpen <= .1f && comfort.tone.highlights < 0f)
        }
    }

    @Test fun autoFollowsTheFilm() {
        fun auto(q: PictureSourceQuality, g: PictureGrain = PictureGrain.NONE) = PictureStereoLooks.recipe(PicturePreset.ADAPTIVE, PictureContent.FILM, eye(q), g)
        assertTrue(auto(PictureSourceQuality.HIGH).clarity > auto(PictureSourceQuality.MEDIUM).clarity)
        assertTrue(auto(PictureSourceQuality.MEDIUM).clarity > auto(PictureSourceQuality.LOW).clarity)
        assertTrue(auto(PictureSourceQuality.LOW).deband > auto(PictureSourceQuality.HIGH).deband)
        assertTrue(auto(PictureSourceQuality.HIGH, PictureGrain.HEAVY).clarity < auto(PictureSourceQuality.HIGH).clarity)
        assertEquals("films are never smoothed", 0f, auto(PictureSourceQuality.LOW).denoise, 0f)
        for (q in PictureSourceQuality.entries) for (g in PictureGrain.entries) assertTrue(PictureLooks.appliedLine(
            PictureSettings(preset = PicturePreset.ADAPTIVE), PictureContent.FILM, true, PictureLooks.Adaptive(PicturePreset.NATURAL, ""),
            PictureSourceQualityProfile.UNKNOWN.copy(grain = g, eye = eye(q)))!!.startsWith("Auto: "))
    }

    @Test fun onlySharpeningIsHalvedWhenTheColumnsAreRebuilt() {
        val s = look(PicturePreset.SHARP, eye())
        val off = params(s, eye()); val on = params(s, eye(), rebuilt = true)
        assertEquals(off.sharpen / 2, on.sharpen, 1e-6f)
        assertEquals(off.copy(sharpen = on.sharpen), on)
        val drawn = look(PicturePreset.SHARP, eye(), PictureContent.ANIME)
        assertEquals(params(drawn, eye(), content = PictureContent.ANIME).sharpen, params(drawn, eye(), true, PictureContent.ANIME).sharpen, 0f)
    }

    @Test fun movingASliderKeepsTheLooksClarityAndLight() {
        val crystal = look(PicturePreset.SHARP, eye())
        val mine = crystal.copy(base = crystal.from, preset = PicturePreset.CUSTOM, colour = .3f)
        assertEquals(params(crystal, eye()).copy(colour = .3f), params(mine, eye()))
        val read = PictureSettingsCodec.decode(PictureSettingsCodec.encode(mine))!!
        assertEquals(mine, read)
        // Plain choices keep the old format, so an older build still reads them.
        assertEquals(7, PictureSettingsCodec.encode(crystal.copy(denoise = 0f)).split(",").size)
        assertEquals(PicturePreset.CINEMA, PictureSettingsCodec.decode("CINEMA,FILM,0.9,0.4,0.6,0.05,0.15")!!.from)
        assertEquals(PicturePreset.NATURAL, PictureSettingsCodec.decode("CUSTOM,FILM,0.9,0.4,0.6,0.05,0.15")!!.base)
        assertNull(PictureSettingsCodec.decode(PictureSettingsCodec.encode(mine).replace("SHARP", "NOPE")))
    }

    @Test fun yourOwnLightComesOnTopOfTheLook() {
        val s = look(PicturePreset.CINEMA, eye()).copy(tone = PictureTone(contrast = .9f, warmth = .2f))
        val p = params(s, eye())
        assertEquals(1f, p.light.contrast, 0f); assertEquals(.2f, p.light.warmth, 1e-6f)
        assertEquals(s.tone, p.tone)
    }

    @Test fun theReportShowsWhatIsSentAndNeverAName() {
        val r = PictureStereoLooks.report(PicturePreset.SHARP, params(look(PicturePreset.SHARP, eye()), eye(), true), eye(), true)
        assertEquals("SHARP", r["look"]); assertEquals("960", r["eye.columns"]); assertEquals("COLUMNS", r["eye.squeeze"]); assertEquals("1.50", r["clarity"])
        assertEquals("0.25", r["sharpen"]); assertEquals("true", r["sharpen.halvedForRebuild"])
        val drawn = params(look(PicturePreset.SHARP, eye()).copy(content = PictureContent.ANIME), eye(), true)
        assertEquals("false", PictureStereoLooks.report(PicturePreset.SHARP, drawn, eye(), true)["sharpen.halvedForRebuild"])
        assertEquals("false", PictureStereoLooks.report(PicturePreset.OFF, PictureShaderParams.OFF, eye(), true)["sharpen.halvedForRebuild"])
        assertEquals("2D", PictureStereoLooks.report(PicturePreset.OFF, PictureShaderParams.OFF, null, false)["look.recipe"])
    }

    @Test fun offStaysOff() {
        assertEquals(PictureShaderParams.OFF, params(PictureSettings(), eye(), true))
        assertEquals(0f, PictureProfiles.toShaderParams(look(PicturePreset.SHARP, eye()), true, true, eye = eye()).amount, 0f)
    }
}
