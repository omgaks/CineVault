package com.sole.cinevault.picture.stereo

import com.sole.cinevault.picture.PictureAdaptivePerformancePolicy.Load
import com.sole.cinevault.picture.PictureContent
import com.sole.cinevault.picture.PictureEyeRequest
import com.sole.cinevault.picture.PictureFusionPlanner
import com.sole.cinevault.picture.PicturePass
import com.sole.cinevault.picture.PictureProcessingStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StereoRebuildTest {
    private val film = StereoRebuildSource(1920, 1080, frameRate = 24f, verifiedSdr = true, eyeAspect = 16f / 9f)
    private val fast = StereoGpu(true, 4f, null)
    private fun plan(source: StereoRebuildSource? = film, requested: Boolean = true, sbs: Boolean = true, gpu: StereoGpu? = fast,
                     pressure: Boolean = false, stopped: String? = null) = StereoRebuildPolicy.plan(requested, sbs, source, gpu, pressure, stopped)
    private val hd = PictureFusionPlanner.Source(1920, 1080, verifiedSdr = true, eyeSafe = true)
    private fun chain(rebuild: StereoRebuildPlan?, eye: PictureEyeRequest = PictureEyeRequest.SIDE_BY_SIDE, source: PictureFusionPlanner.Source = hd) =
        PictureFusionPlanner.plan(PictureFusionPlanner.Input(false, PictureContent.FILM, false, source, 3840, 1080, eye, Load.NORMAL, false, rebuild = rebuild))

    private fun refused(vararg plans: StereoRebuildPlan) {
        for (p in plans) { assertFalse(p.reason, p.runs); assertTrue(p.reason.isNotBlank()) }
        assertEquals("each case has its own reason", plans.size, plans.map { it.reason }.toSet().size)
    }

    @Test fun halfFilmsRunAndNothingElseDoes() {
        assertTrue(plan().runs)
        assertTrue("Avatar", plan(film.copy(width = 1916, height = 1078)).runs)
        assertTrue("2.40 film", plan(film.copy(height = 800, eyeAspect = 2.4f)).runs)
        assertTrue("2.40 film, eye shape not known", plan(film.copy(height = 800, eyeAspect = 0f)).runs)
        refused(plan(requested = false), plan(sbs = false), plan(null), plan(film.copy(verifiedSdr = false)), plan(film.copy(protectedFilm = true)),
            plan(film.copy(rotation = 90)), plan(film.copy(width = 3840)), plan(film.copy(width = 1921)), plan(film.copy(width = 1000, height = 1080)),
            plan(pressure = true), plan(stopped = "the device is hot"))
        assertFalse("too wide", plan(film.copy(width = 3840, height = 2160)).runs)
    }

    @Test fun halfAndFullAreToldApart() {
        fun packing(w: Int, h: Int, par: Float = 1f, eye: Float = 0f) = StereoRebuildPolicy.packing(StereoRebuildSource(w, h, par, eyeAspect = eye))
        assertEquals(StereoPacking.HALF, packing(1920, 1080))
        assertEquals(StereoPacking.FULL, packing(3840, 1080))
        assertEquals("2.40 film in Full", StereoPacking.FULL, packing(1920, 400))
        assertEquals("small Full film", StereoPacking.FULL, packing(1920, 540))
        assertEquals("square pixels not assumed", StereoPacking.HALF, packing(1440, 1080, 4f / 3f))
        // 2.70 packed: a very wide film in Half or an old narrow one in Full. Only a clear eye shape decides.
        assertEquals(StereoPacking.HALF, packing(1836, 680, eye = 2.7f))
        assertEquals(StereoPacking.FULL, packing(1836, 680, eye = 1.35f))
        assertEquals(StereoPacking.UNSURE, packing(1836, 680))
        assertEquals("halfway", StereoPacking.UNSURE, packing(1836, 680, eye = 1.9f))
        assertEquals("top and bottom, mislabelled", StereoPacking.UNSURE, packing(1080, 1080))
        for ((w, h, par) in listOf(Triple(0, 0, 1f), Triple(1920, 0, 1f))) assertEquals(StereoPacking.UNSURE, packing(w, h, par))
        assertEquals("broken pixel shape is ignored", StereoPacking.HALF, packing(1920, 1080, Float.NaN))
    }

    @Test fun theGpuMustProveItselfAndBeFastEnough() {
        assertEquals("checking this device's graphics", plan(gpu = null).reason)
        refused(*StereoGpu.Fault.entries.map { plan(gpu = StereoGpu(false, null, it)) }.toTypedArray())
        assertTrue("12 ms of a 41.7 ms frame", plan(gpu = StereoGpu(true, 12f, null)).runs)
        assertFalse("13 ms", plan(gpu = StereoGpu(true, 13f, null)).runs)
        assertFalse("60 frames a second leave 5 ms", plan(film.copy(frameRate = 60f), gpu = StereoGpu(true, 6f, null)).runs)
        assertTrue("a smaller film costs less", plan(film.copy(width = 1280, height = 720, frameRate = 60f), gpu = StereoGpu(true, 6f, null)).runs)
        assertFalse("unknown rate counts as 30", plan(film.copy(frameRate = 0f), gpu = StereoGpu(true, 11f, null)).runs)
        assertFalse("works, but no time", plan(gpu = StereoGpu(true, null, null)).runs)
    }

    @Test fun theStoredCheckSurvivesAndBadTextIsNoAnswer() {
        for (g in listOf(fast, StereoGpu(true, 0.4f, null)) + StereoGpu.Fault.entries.map { StereoGpu(false, null, it) }) assertEquals(g, StereoGpu.read(g.write()))
        for (t in listOf(null, "", "true", "true;;", "true;NaN;", "true;-1;", "maybe;3;")) assertEquals(t, null, StereoGpu.read(t))
        assertEquals(StereoGpu.Fault.FAILED, StereoGpu.read("false;;SOMETHING_NEW")?.fault)
    }

    @Test fun offLeavesTheChainExactlyAsItWas() {
        for (eye in PictureEyeRequest.entries) {
            val before = chain(null, eye)
            assertFalse(PicturePass.REBUILD_COLUMNS in before.passes)
            assertEquals(before.passes, chain(StereoRebuildPlan(false, "off"), eye).passes)
        }
        assertTrue(chain(null).identity)
    }

    @Test fun itRunsFirstOnlyOnProvenSdrSideBySide() {
        val on = StereoRebuildPlan(true, "each eye rebuilt")
        assertEquals(listOf(PicturePass.REBUILD_COLUMNS, PicturePass.ENHANCE), chain(on).passes)
        assertFalse(chain(on).identity)
        assertEquals("each eye rebuilt", chain(on).stages.first { it.stage == PictureProcessingStage.SCALE }.reason)
        for (eye in listOf(PictureEyeRequest.NONE, PictureEyeRequest.COPY, PictureEyeRequest.TOP_BOTTOM)) assertFalse(PicturePass.REBUILD_COLUMNS in chain(on, eye).passes)
        assertFalse(PicturePass.REBUILD_COLUMNS in chain(on, source = hd.copy(verifiedSdr = false)).passes)
    }

    @Test fun repeatedDropsStopItForThisFilmOnly() {
        val g = StereoRebuildGuard()
        fun bad(at: Long) = g.dropped(50, 5_000, 24f, at)
        assertFalse("start-up burst", bad(2_000)); assertFalse(bad(7_000)); assertFalse(g.dropped(2, 5_000, 24f, 12_000)); assertFalse(bad(17_000))
        assertTrue(bad(22_000)); assertEquals("too many dropped frames", g.stopped); assertFalse("reported once", bad(27_000))
        val slow = StereoRebuildGuard()
        repeat(5) { assertFalse("50 frames lost over ten minutes is fine", slow.dropped(50, 600_000, 24f, 700_000L * (it + 1))) }
        assertFalse("unknown rate", slow.dropped(50, 5_000, Float.NaN, 9_000_000))
        g.newFilm(); assertEquals(null, g.stopped)
    }

    @Test fun theReferenceKeepsFlatPicturesEyesAndMirrors() {
        val table = java.util.Base64.getDecoder().decode(HalfSbsTable.BASE64)
        val w = 32; val h = 20
        fun run(p: IntArray) = HalfSbsReference.rebuild(p, w, h, table)
        assertTrue(run(IntArray(w * h) { 0x336699 }).all { it == 0x336699 })
        val seam = run(IntArray(w * h) { if (it % w < w / 2) 0 else 0xFFFFFF })
        seam.forEachIndexed { i, c -> assertEquals(if (i % (w * 2) < w) 0 else 0xFFFFFF, c) }
        val p = HalfSbsReference.testPicture(w, h)
        val swapped = run(IntArray(w * h) { p[it / w * w + (it % w + w / 2) % w] })
        val a = run(p)
        a.forEachIndexed { i, c -> assertEquals(c, swapped[i / (w * 2) * w * 2 + (i % (w * 2) + w) % (w * 2)]) }
        assertTrue("the test picture exercises the filters", a.toSet().size > 200)
    }

    @Test fun theTestLabPassesOnlyWhenFramesWereReallyDrawn() {
        val s = StereoRebuildState(true, true, "running", null, 3, 100, 4_000_000, 5f, emptyList(), 3840, 1080)
        assertEquals("PASS · +24 frames rebuilt", s.copy(frames = 124).labResult(s))
        assertEquals("FAIL · no new frames", s.labResult(s))
        assertEquals("BLOCKED · the film isn't proven SDR", s.copy(effective = false, reason = "the film isn't proven SDR").labResult(s))
        assertEquals("SKIP · interrupted", s.copy(generation = 4, frames = 500).labResult(s))
        assertEquals("SKIP · off", s.copy(requested = false, frames = 124).labResult(s))
    }

    @Test fun theTableIsWholeAndSmall() {
        val bytes = java.util.Base64.getDecoder().decode(HalfSbsTable.BASE64)
        assertEquals(HalfSbsTable.PLACES * HalfSbsTable.WEIGHTS, bytes.size)
        // -128 is never used, so 128 is a true zero and the range is even.
        assertTrue(bytes.none { it.toInt() == 0 })
        assertTrue(HalfSbsTable.SCALE in 0.1f..1f)
    }

    @Test fun localConfirmationCannotAuthorizeAnotherMovieOrRemoteSource() {
        val path = "/movies/packed.mp4"
        fun can(playing: String? = path, scheme: String? = "file", drm: Boolean = false, confirmed: Boolean = true) =
            confirmedRebuildSource(path, scheme, playing, drm, confirmed)
        assertTrue(can())
        assertFalse(can(confirmed = false))
        assertFalse(can(playing = "/movies/other.mp4"))
        assertFalse(can(playing = null))
        assertFalse(can(scheme = "https"))
        assertFalse(can(scheme = "content"))
        assertFalse(can(drm = true))
    }
}
