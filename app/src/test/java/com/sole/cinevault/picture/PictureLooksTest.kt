package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRISM-06: looks per kind of film, the grouped controls, and saved choices from older builds. */
class PictureLooksTest {
    private val clean = PictureSourceQualityProfile.UNKNOWN.copy(
        resolution = PictureSourceResolution.FULL_HD, quality = PictureSourceQuality.HIGH)
    private val weak = clean.copy(quality = PictureSourceQuality.LOW)
    private val contents = listOf(PictureContent.FILM, PictureContent.ANIME, PictureContent.ANIMATION)

    @Test fun everyFilmGetsAutoAndFourDistinctLooks() {
        for (content in contents) for (stereo in listOf(false, true)) {
            val looks = PictureLooks.offered(content, stereo, PicturePreset.OFF)
            assertEquals(5, looks.size)
            assertEquals(PicturePreset.ADAPTIVE, looks.first().preset)
            assertEquals(5, looks.map { it.label }.toSet().size)
            // Two names for the same recipe would be a fake choice.
            assertEquals(4, looks.drop(1).map { PictureProfiles.tune(it.preset, content) }.toSet().size)
        }
    }

    @Test fun aSavedLookOutsideTheFourIsStillShown() {
        assertTrue(PictureLooks.offered(PictureContent.FILM, false, PicturePreset.VIVID).any { it.preset == PicturePreset.VIVID })
        assertEquals(5, PictureLooks.offered(PictureContent.FILM, false, PicturePreset.CUSTOM).size)
    }

    @Test fun threeDLooksOnlyInNative3d() {
        contents.forEach { c -> assertFalse(PictureLooks.offered(c, false, PicturePreset.OFF).any { "3D" in it.label }) }
    }

    @Test fun autoNeverSmoothsAFilm() {
        for (q in listOf(clean, weak, PictureSourceQualityProfile.UNKNOWN, weak.copy(resolution = PictureSourceResolution.SD),
            weak.copy(grain = PictureGrain.HEAVY))) {
            val s = PictureProfiles.withPreset(PictureSettings(), PicturePreset.ADAPTIVE, PictureContent.FILM,
                PictureSourceQualityPolicy.adjust(PictureContent.FILM, q), PictureLooks.adaptive(PictureContent.FILM, q).base)
            assertEquals(0f, s.denoise, 0f)
        }
        assertEquals(PicturePreset.RESTORE, PictureLooks.adaptive(PictureContent.ANIME, weak).base)
        assertEquals(PicturePreset.NATURAL, PictureLooks.adaptive(PictureContent.ANIME, clean).base)
    }

    @Test fun autoSaysWhatItUsesInThisFilmsNames() {
        val auto = PictureSettings(preset = PicturePreset.ADAPTIVE)
        val line = PictureLooks.appliedLine(auto, PictureContent.ANIMATION, false, PictureLooks.adaptive(PictureContent.ANIMATION, weak))
        assertTrue(line!!, line.startsWith("Auto uses Smooth Gradients: "))
        assertNull(PictureLooks.appliedLine(PictureSettings(), PictureContent.FILM, false, PictureLooks.adaptive(PictureContent.FILM, clean)))
        assertEquals("With your light and colour changes", PictureLooks.appliedLine(
            PictureSettings(preset = PicturePreset.CINEMA, tone = PictureTone(warmth = .2f)), PictureContent.FILM, false,
            PictureLooks.adaptive(PictureContent.FILM, clean)))
        // 3D offers no restoration look, but Auto may still use it on compressed 3D anime.
        assertTrue(PictureLooks.appliedLine(auto, PictureContent.ANIME, true, PictureLooks.adaptive(PictureContent.ANIME, weak))!!
            .startsWith("Auto uses Restoration"))
    }

    @Test fun oldChoicesReadBackUnchangedAndPlainOnesKeepTheOldFormat() {
        val old = "CINEMA,FILM,0.9,0.4,0.6,0.05,0.15"
        val s = PictureSettingsCodec.decode(old)!!
        assertEquals(PicturePreset.CINEMA, s.preset); assertEquals(0f, s.denoise, 0f); assertTrue(s.tone.neutral)
        assertEquals(old, PictureSettingsCodec.encode(s))
        val full = s.copy(denoise = .5f, tone = PictureTone(.1f, -.2f, .3f, -.4f, .5f, -.6f, .7f))
        assertEquals(full, PictureSettingsCodec.decode(PictureSettingsCodec.encode(full)))
        assertNull(PictureSettingsCodec.decode("$old,0.1"))
        assertNull(PictureSettingsCodec.decode("CINEMA,FILM,NaN,0.4,0.6,0.05,0.15"))
    }

    @Test fun switchingLooksKeepsYourLightAndColour() {
        val tone = PictureTone(brightness = .3f)
        assertEquals(tone, PictureProfiles.withPreset(PictureSettings(tone = tone), PicturePreset.VIVID, PictureContent.ANIME).tone)
    }

    @Test fun eachSectionResetsAloneAndTheLookNameReturnsAtTheEnd() {
        val look = PictureProfiles.withPreset(PictureSettings(), PicturePreset.CINEMA, PictureContent.FILM)
        var s = look.copy(preset = PicturePreset.CUSTOM, sharpen = .9f, grain = .9f, deband = .1f, denoise = .8f, colour = .9f,
            tone = PictureTone(brightness = .5f, warmth = .5f))
        fun reset(g: PictureControlGroup) { s = PictureProfiles.resetGroup(s, g, PictureContent.FILM, PicturePreset.CINEMA) }
        reset(PictureControlGroup.DETAIL)
        assertEquals(look.sharpen, s.sharpen, 0f); assertEquals(.8f, s.denoise, 0f); assertEquals(PicturePreset.CUSTOM, s.preset)
        reset(PictureControlGroup.CLEANUP); assertEquals(.5f, s.tone.warmth, 0f)
        reset(PictureControlGroup.COLOUR)
        assertEquals(PicturePreset.CINEMA, s.preset); assertEquals(.5f, s.tone.brightness, 0f); assertEquals(0f, s.tone.warmth, 0f)
        reset(PictureControlGroup.LIGHT); assertEquals(look, s)
    }

    @Test fun resettingASectionNeverSwitchesPictureOn() {
        PictureControlGroup.entries.forEach {
            assertEquals(PicturePreset.OFF, PictureProfiles.resetGroup(PictureSettings(), it, PictureContent.FILM, PicturePreset.NATURAL).preset)
        }
    }

    @Test fun looksAddNoGrainIn3dButYourOwnSettingStays() {
        val cinema = PictureProfiles.withPreset(PictureSettings(), PicturePreset.CINEMA, PictureContent.FILM)
        fun grain(s: PictureSettings, stereo: Boolean) = PictureProfiles.toShaderParams(s, false, true, stereo = stereo).grain
        assertTrue(grain(cinema, false) > 0f)
        assertEquals(0f, grain(cinema, true), 0f)
        assertEquals(.4f, grain(cinema.copy(preset = PicturePreset.CUSTOM, grain = .4f), true), 0f)
    }

    @Test fun theLabNamesNoiseReductionAndToneOnlyWhenTheyRun() {
        fun stages(p: PictureShaderParams) = PictureFusionPlanner.plan(PictureFusionPlanner.Input(true, PictureContent.FILM, false,
            PictureFusionPlanner.Source(1920, 1080, true, true), 1920, 1080, PictureEyeRequest.NONE,
            PictureAdaptivePerformancePolicy.Load.NORMAL, false, p)).stages.associateBy { it.stage }
        val none = stages(PictureShaderParams(.9f, 0f, 0f, 0f, 0f))
        assertFalse(none.getValue(PictureProcessingStage.ARTIFACT_REPAIR).runs)
        assertFalse(none.getValue(PictureProcessingStage.COLOUR_TONE).runs)
        val some = stages(PictureShaderParams(.9f, 0f, 0f, 0f, 0f, denoise = .5f, tone = PictureTone(contrast = .2f)))
        assertEquals("reduces noise", some.getValue(PictureProcessingStage.ARTIFACT_REPAIR).reason)
        assertEquals("applies your light and colour changes", some.getValue(PictureProcessingStage.COLOUR_TONE).reason)
    }
}
