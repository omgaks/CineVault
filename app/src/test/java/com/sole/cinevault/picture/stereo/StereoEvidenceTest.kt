package com.sole.cinevault.picture.stereo

import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.picture.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Milestone 5: what the Xiaomi Pad 7 reported with b17 (29 Dec 2026) is what the rules say, and stays so. */
class StereoEvidenceTest {
    private val pad = StereoGpu(true, null, listOf(
        StereoTiming(StereoTier.BALANCED, 6.1f, 6.366068f, 9.4f, 1.5f, .6f, 4.5f, 12), StereoTiming(StereoTier.LITE, 2.1f, 2.5689323f, 3.3f, .7f, .1f, 1.4f, 12)))
    private fun film(w: Int, h: Int, fps: Float, choice: PackingChoice? = PackingChoice.HALF_SBS) =
        StereoRebuildSource(w, h, frameRate = fps, verifiedSdr = true, confirmed = choice)
    private fun plan(s: StereoRebuildSource, side: Boolean = true) = StereoRebuildPolicy.plan(true, side, s, pad, false, null)
    private fun one(v: Float?) = "%.1f".format(java.util.Locale.US, v)

    @Test fun tenMillisecondsMeansThatTheFileStatesNoFrameRate() {
        for (unknown in listOf(0f, -1f, Float.NaN, 1000f)) assertEquals(10f, StereoRebuildPolicy.limit(film(1920, 1080, unknown)), 1e-3f)
        assertEquals(12.5f, StereoRebuildPolicy.limit(film(1920, 1080, 24f)), 1e-3f)
        assertEquals("12.5", one(StereoRebuildPolicy.limit(film(1920, 1080, 23.976f))))
        assertEquals("a real 30 has the same limit", 10f, StereoRebuildPolicy.limit(film(1920, 1080, 30f)), 1e-3f)
        assertEquals(5f, StereoRebuildPolicy.limit(film(1920, 1080, 60f)), 1e-3f)
    }

    @Test fun theThreeLongRunsWereAdmittedAsBalanced() {
        for ((s, cost) in listOf(film(1920, 1080, 0f) to "6.4", film(1916, 1078, 23.976f) to "6.3", film(1920, 800, 23.976f) to "4.7")) {
            assertEquals(StereoTier.BALANCED, plan(s).tier)
            assertEquals(cost, one(StereoRebuildPolicy.cost(s, pad, StereoTier.BALANCED)))
        }
    }

    @Test fun theFiveRefusalsWereRight() {
        assertEquals(StereoRebuildPolicy.CONFIRM, plan(film(1920, 1080, 0f, null)).reason)
        assertEquals("a remembered Auto is no confirmation", StereoRebuildPolicy.CONFIRM, plan(film(1920, 1080, 0f, PackingChoice.AUTO)).reason)
        assertEquals("only for side-by-side 3D films on 3D glasses", plan(film(1920, 1080, 24f, null), side = false).reason)
        // At 60 frames a second the Pad is too slow for Balanced, not for Lite.
        assertEquals(StereoTier.LITE, plan(film(1920, 1080, 60f)).tier)
    }

    private fun report(look: PicturePreset, content: PictureContent, eye: PictureEyeSource?, rebuilt: Boolean): Map<String, String> {
        val p = PictureProfiles.toShaderParams(PictureProfiles.withPreset(PictureSettings(), look, content, eye = eye), false, true,
            detectedContent = content, stereo = eye != null, eye = eye, rebuilt = rebuilt)
        return PictureStereoLooks.report(look, p, eye, rebuilt)
    }

    @Test fun theLooksReachedTheTabletAsWritten() {
        fun eye(rows: Int, q: PictureSourceQuality, columns: Int = 960) = PictureEyeSource(columns, rows, PictureEyeSource.Squeeze.COLUMNS, q)
        fun check(r: Map<String, String>, vararg want: Pair<String, String>) = want.forEach { (k, v) -> assertEquals(k, v, r[k]) }
        val medium = report(PicturePreset.ADAPTIVE, PictureContent.FILM, eye(1080, PictureSourceQuality.MEDIUM), true)
        check(medium, "clarity" to "0.75", "deband" to "0.50", "colour" to "0.15", "contrast" to "0.10", "sharpen.halvedForRebuild" to "true", "strength" to "0.90")
        assertEquals(.175f, medium.getValue("sharpen").toFloat(), .006f)
        val high = report(PicturePreset.ADAPTIVE, PictureContent.FILM, eye(1080, PictureSourceQuality.HIGH), false)
        check(high, "sharpen" to "0.35", "clarity" to "1.00", "deband" to "0.45", "contrast" to "0.15", "sharpen.halvedForRebuild" to "false")
        val crystal = report(PicturePreset.SHARP, PictureContent.FILM, eye(800, PictureSourceQuality.LOW), true)
        check(crystal, "sharpen" to "0.25", "deband" to "0.55", "colour" to "0.12", "contrast" to "0.00")
        assertEquals(.975f, crystal.getValue("clarity").toFloat(), .006f)
        // A flat film gets no part of a 3D look.
        check(report(PicturePreset.ADAPTIVE, PictureContent.FILM, null, false), "look.recipe" to "2D", "sharpen" to "0.50", "deband" to "0.50", "clarity" to "0.00", "colour" to "0.15", "contrast" to "0.00")
    }

    @Test fun theFiveArmsDifferOnlyInWhatTheySay() {
        val eye = PictureEyeSource(960, 1080, PictureEyeSource.Squeeze.COLUMNS, PictureSourceQuality.HIGH)
        fun params(c: PictureContent, rebuilt: Boolean) = PictureProfiles.toShaderParams(PictureProfiles.withPreset(PictureSettings(), PicturePreset.SHARP, c, eye = eye),
            false, true, detectedContent = c, stereo = true, eye = eye, rebuilt = rebuilt)
        val alone = params(PictureContent.FILM, false); val together = params(PictureContent.FILM, true)
        fun arm(a: StereoArm) = a.params(alone, together)
        assertEquals(PictureShaderParams.OFF, arm(StereoArm.ORIGINAL)); assertEquals(PictureShaderParams.OFF, arm(StereoArm.REBUILT))
        assertEquals("the same look, with and without the columns", arm(StereoArm.ENHANCED), arm(StereoArm.COMBINED))
        assertEquals(arm(StereoArm.COMBINED).copy(sharpen = arm(StereoArm.COMBINED).sharpen / 2), arm(StereoArm.PLAYER))
        assertNotEquals(arm(StereoArm.COMBINED), arm(StereoArm.PLAYER))
        assertEquals(listOf(false, false, true, true, true), StereoArm.entries.map { it.rebuilt })
        assertEquals("drawn films keep their sharpening", params(PictureContent.ANIME, false), params(PictureContent.ANIME, true))
    }

    @After fun stop() = LiveGpuTiming.stop()

    @Test fun liveTimesAreOnlyGivenWhenReallyMeasured() {
        val part = LiveGpuTiming.Part.PICTURE
        LiveGpuTiming.stop(); LiveGpuTiming.add(part, 5f)
        LiveGpuTiming.start()
        assertNull(LiveGpuTiming.read(part))
        repeat(7) { LiveGpuTiming.add(part, 5f) }
        for (bad in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, 5_000f)) LiveGpuTiming.add(part, bad)
        assertNull("seven frames are no measurement", LiveGpuTiming.read(part))
        repeat(3) { LiveGpuTiming.add(part, 9f) }
        assertEquals(LiveGpuTiming.Reading(5f, 9f, 10), LiveGpuTiming.read(part))
        assertEquals("not measured", LiveGpuTiming.report()["live.rebuild.gpuTypicalMs"]); assertEquals("5.00", LiveGpuTiming.report()["live.picture.gpuTypicalMs"])
        repeat(500) { LiveGpuTiming.add(part, 2f) }
        assertEquals(LiveGpuTiming.Reading(2f, 2f, 240), LiveGpuTiming.read(part))
        LiveGpuTiming.start(); LiveGpuTiming.supported = false
        assertEquals("no graphics clock on this device", LiveGpuTiming.report()["live.picture.gpuTypicalMs"])
        assertFalse(LiveGpuTiming.report().keys.any { "total" in it }); assertTrue(LiveGpuTiming.wanted)
    }
}
