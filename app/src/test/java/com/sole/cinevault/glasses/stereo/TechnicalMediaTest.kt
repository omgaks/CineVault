package com.sole.cinevault.glasses.stereo
import org.junit.Assert.*
import org.junit.Test

class TechnicalMediaTest {
    private val sbs = StereoPlaybackMode.SIDE_BY_SIDE
    private val mono = StereoPlaybackMode.NORMAL_2D
    private val movie = TechnicalMedia(1920,1080,1f,null,null,null,"sample.hsbs.mkv")
    @Test fun autoIgnoresLegacyForceAndConflictingMarkersButRespectsTrackAndManualEvidence() {
        val flat = movie.copy(name = "ordinary.mkv")
        assertEquals(mono, flat.resolved(PackingChoice.AUTO, StereoModeChoice.SIDE_BY_SIDE, true).mode)
        assertEquals(mono, flat.copy(name = "film.hsbs.htab.mkv").resolved(PackingChoice.AUTO, StereoModeChoice.AUTO, true).mode)
        val signalled = flat.copy(declared = sbs)
        assertEquals(sbs, signalled.resolved(PackingChoice.AUTO, StereoModeChoice.AUTO, true).mode)
        assertEquals(mono, signalled.resolved(PackingChoice.MONO, StereoModeChoice.AUTO, true).mode)
        assertEquals(mono, signalled.resolved(PackingChoice.HALF_SBS, StereoModeChoice.AUTO, false).mode)
    }

    @Test fun formatEvidenceAndExplicitOverrides() {
        assertEquals(sbs, movie.decision(null,true).mode)
        assertEquals(mono, movie.decision(null,false).mode)
        val declared = movie.copy(declared = StereoPlaybackMode.TOP_BOTTOM)
        assertEquals(StereoPlaybackMode.TOP_BOTTOM, declared.decision(null,true).mode)
        assertEquals(mono, declared.decision(mono,true).mode)
    }
    @Test fun aspectRespectsPackingAndNonSquarePixels() {
        assertEquals(8f/9, movie.eyeAspect(sbs, PackingChoice.FULL_SBS), .001f)
        assertEquals(16f/9, movie.eyeAspect(sbs), .001f)
        assertEquals(16f/9, movie.copy(width=3840,name="film.fsbs").eyeAspect(sbs), .001f)
        assertEquals(4f/3, movie.copy(width=1056,height=720,pixelRatio=10f/11).eyeAspect(mono), .001f)
    }
    @Test fun startupNeverTreatsNativeAsMonoWhileEffectsInstall() {
        for (ready in listOf(false,true,false,true)) {
            assertTrue(OutputRequest(sbs,true).applied(ready).packed)
            assertEquals(ready,OutputRequest(mono,true).applied(ready).packed)
        }
    }

    @Test fun packedOutputCannotChangeSourceGeometry() {
        val output = SourceGeometry(3840, 1080, 1f)
        val source = SourceGeometry(1920, 800, 1f)
        assertEquals(source, source.oriented(0, output))
        assertEquals(output, output.oriented(0, source))
        assertEquals(source, SourceGeometry(0, 0, 0f).oriented(0, source))
        assertEquals(SourceGeometry(720, 1056, 1.1f),
            SourceGeometry(1056, 720, 10f / 11).oriented(270, output))
    }
}
