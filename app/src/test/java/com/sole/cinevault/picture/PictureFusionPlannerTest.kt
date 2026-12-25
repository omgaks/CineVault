package com.sole.cinevault.picture

import com.sole.cinevault.picture.PictureAdaptivePerformancePolicy.Load
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRISM-04: the planner must choose exactly what the controller chose before, and explain it. */
class PictureFusionPlannerTest {
    private val on = PictureShaderParams(0.9f, 0.5f, 0.5f, 0.15f, 0f, content = PictureContent.FILM)
    private val hd = PictureFusionPlanner.Source(1920, 1080, verifiedSdr = true, eyeSafe = true)
    private fun input(active: Boolean = true, anime: Boolean = false, source: PictureFusionPlanner.Source? = hd, eye: PictureEyeRequest = PictureEyeRequest.NONE,
                      load: Load = Load.NORMAL, drops: Boolean = false, params: PictureShaderParams = on, w: Int = 3840, h: Int = 2160) =
        PictureFusionPlanner.Input(active, if (anime) PictureContent.ANIME else PictureContent.FILM, anime, source, w, h, eye, load, drops, params)

    /** The controller's branches at bf14db41, copied so any drift shows up here. */
    private fun before(i: PictureFusionPlanner.Input): Pair<List<PicturePass>, Boolean> {
        val monoRequested = i.eye != PictureEyeRequest.NONE
        val sbs = i.eye == PictureEyeRequest.SIDE_BY_SIDE
        val sdr = i.source != null && i.source.verifiedSdr
        val plan = PictureAnime4kPolicy.plan(PictureAnime4kPolicy.Input(
            i.heavyAnimeEligible && i.active && !monoRequested, i.source?.width ?: 0, i.source?.height ?: 0,
            i.outputWidth, i.outputHeight, i.outputWidth > 0 && i.outputHeight > 0, !sdr, i.load == Load.CRITICAL, i.droppingFrames))
        val effects = if (monoRequested && !sbs && !sdr) emptyList()
            else if (plan.mode == PictureAnime4kPolicy.Mode.UPSCALE) listOf(PicturePass.ENHANCE, PicturePass.ENLARGE)
            else listOf(PicturePass.ENHANCE)
        val mono = monoRequested && i.source?.eyeSafe == true && (!sbs || (i.source.width in 2..4096 && i.source.width % 2 == 0))
        val all = if (mono && !sbs) effects + (if (i.eye == PictureEyeRequest.TOP_BOTTOM) PicturePass.EYE_TOP_BOTTOM else PicturePass.EYE_COPY) else effects
        return all to mono
    }

    @Test
    fun everyCombinationMatchesTheOldController() {
        val sources = listOf(null) + listOf(1280 to 720, 1920 to 1080, 1921 to 1080, 3840 to 1080, 5000 to 1080, 0 to 0).flatMap { (w, h) ->
            listOf(true to true, false to true, false to false).map { (sdr, safe) -> PictureFusionPlanner.Source(w, h, sdr, safe) }
        }
        var checked = 0
        for (source in sources) for (active in listOf(true, false)) for (anime in listOf(true, false)) for (eye in PictureEyeRequest.entries)
            for (load in Load.entries) for (drops in listOf(true, false)) for ((w, h) in listOf(0 to 0, 1920 to 1080, 3840 to 2160)) {
                val i = input(active, anime, source, eye, load, drops, on, w, h)
                val plan = PictureFusionPlanner.plan(i)
                assertEquals("$i", before(i), plan.passes to plan.eyeStage)
                assertEquals(PicturePass.ENLARGE in plan.passes, plan.sharpenAfterResample)
                checked++
            }
        assertEquals(19 * 2 * 2 * 4 * 3 * 2 * 3, checked)
    }

    @Test
    fun offIsAnIdentity() {
        assertTrue(PictureFusionPlanner.plan(input(active = false, params = PictureShaderParams.OFF)).identity)
        // On the glasses the pass stays in the chain while Off, and still changes no pixel.
        val glasses = PictureFusionPlanner.plan(input(active = false, eye = PictureEyeRequest.COPY, params = PictureShaderParams.OFF))
        assertTrue(glasses.identity)
        assertEquals(listOf(PicturePass.ENHANCE, PicturePass.EYE_COPY), glasses.passes)
        assertFalse(PictureFusionPlanner.plan(input()).identity)
    }

    @Test
    fun unprovenSdrIsNeverEnhanced() {
        val untagged = hd.copy(verifiedSdr = false)
        val plan = PictureFusionPlanner.plan(input(source = untagged, anime = true, eye = PictureEyeRequest.COPY))
        assertEquals(listOf(PicturePass.EYE_COPY), plan.passes)
        assertTrue(plan.identity)
        assertTrue(PictureFusionPlanner.plan(input(source = null)).identity)
    }

    @Test
    fun everyStageHasOneDecisionWithAReason() {
        for (eye in PictureEyeRequest.entries) for (active in listOf(true, false)) for (source in listOf(null, hd)) {
            val stages = PictureFusionPlanner.plan(input(active = active, eye = eye, source = source, anime = true)).stages
            assertEquals(PictureProcessingStage.entries.toList(), stages.map { it.stage })
            assertTrue(stages.all { it.reason.isNotBlank() })
        }
    }

    @Test
    fun enlargingSaysWhyItIsOff() {
        fun why(i: PictureFusionPlanner.Input) = PictureFusionPlanner.plan(i).stages.first { it.stage == PictureProcessingStage.SCALE }.reason
        assertEquals("only for confirmed Anime", why(input()))
        assertEquals("not used on the glasses' eye output", why(input(anime = true, eye = PictureEyeRequest.COPY)))
        assertEquals("paused while the device is under heavy load", why(input(anime = true, load = Load.CRITICAL)))
        assertEquals("paused while frames are being dropped", why(input(anime = true, drops = true)))
        assertEquals("the film already fills the screen's resolution", why(input(anime = true, w = 1920, h = 1080)))
        assertTrue(why(input(anime = true)).startsWith("enlarged to 3840×2160"))
    }
}
