package com.sole.cinevault.picture.stereo

import com.sole.cinevault.glasses.stereo.PackingChoice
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
    private val film = StereoRebuildSource(1920, 1080, frameRate = 24f, verifiedSdr = true, confirmed = PackingChoice.HALF_SBS)
    private val fast = StereoGpu(true, 4f, null)
    private fun plan(source: StereoRebuildSource? = film, requested: Boolean = true, sbs: Boolean = true, gpu: StereoGpu? = fast,
                     pressure: Boolean = false, stopped: String? = null, hot: Boolean = false) =
        StereoRebuildPolicy.plan(requested, sbs, source, gpu, pressure, stopped, hot)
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
        assertTrue("2.40 film", plan(film.copy(height = 800)).runs)
        refused(plan(requested = false), plan(sbs = false), plan(null), plan(film.copy(verifiedSdr = false)), plan(film.copy(protectedFilm = true)),
            plan(film.copy(rotation = 90)), plan(film.copy(confirmed = PackingChoice.FULL_SBS)), plan(film.copy(width = 1921)),
            plan(film.copy(confirmed = null)), plan(film.copy(confirmed = PackingChoice.MONO)), plan(film.copy(width = 3840)),
            plan(pressure = true), plan(hot = true), plan(stopped = "too many dropped frames"))
        assertFalse("too wide", plan(film.copy(width = 3840, height = 2160)).runs)
    }

    @Test fun onlyConfirmedOrSignalledHalfCounts() {
        fun layout(confirmed: PackingChoice?, signalled: Boolean = false, w: Int = 1920, h: Int = 1080, par: Float = 1f) =
            StereoRebuildPolicy.layout(StereoRebuildSource(w, h, par, confirmed = confirmed, signalled = signalled))
        // A shape that can only be Half is still a guess without your word or the file's.
        for (none in listOf(null, PackingChoice.AUTO)) assertEquals(StereoLayoutProof.PENDING, layout(none))
        assertEquals(StereoLayoutProof.CONFIRMED_HALF, layout(PackingChoice.HALF_SBS))
        assertEquals("your word settles 2.70, which could be either", StereoLayoutProof.CONFIRMED_HALF, layout(PackingChoice.HALF_SBS, w = 1836, h = 680))
        assertEquals("but not against the shape", StereoLayoutProof.MISMATCH, layout(PackingChoice.HALF_SBS, w = 1920, h = 540))
        assertEquals(StereoLayoutProof.MISMATCH, layout(PackingChoice.HALF_SBS, w = 1000, h = 1080))
        assertEquals("your Full wins over the file's signal", StereoLayoutProof.FULL, layout(PackingChoice.FULL_SBS, signalled = true))
        for (c in listOf(PackingChoice.MONO, PackingChoice.HALF_TB, PackingChoice.FULL_TB)) assertEquals(StereoLayoutProof.OTHER, layout(c, signalled = true))
        assertEquals(StereoLayoutProof.SIGNALLED_HALF, layout(null, signalled = true))
        assertEquals("square pixels not assumed", StereoLayoutProof.SIGNALLED_HALF, layout(null, true, 1440, 1080, 4f / 3f))
        assertEquals(StereoLayoutProof.FULL, layout(null, true, 3840, 1080))
        assertEquals("signalled, but could be Half or Full", StereoLayoutProof.PENDING, layout(null, true, 1836, 680))
        assertEquals(StereoLayoutProof.PENDING, layout(null, true, 1080, 1080))
        assertEquals("no format yet", StereoLayoutProof.PENDING, layout(PackingChoice.HALF_SBS, w = 0, h = 0))
        assertTrue("signalled runs", plan(film.copy(confirmed = null, signalled = true)).runs)
        assertEquals(StereoRebuildPolicy.CONFIRM, plan(film.copy(confirmed = null)).reason)
        assertTrue("the reason says what to do", "3D Cinema" in StereoRebuildPolicy.CONFIRM)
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

    private val running = StereoRebuildState(true, true, "running", null, StereoLayoutProof.CONFIRMED_HALF, StereoDeviceCheck.PASSED, "LIGHT",
        3, StereoBenchmark(5f, 4.5f, 12.5f), StereoPlayback(100, 4_000_000, 7), emptyList(), 3840, 1080)

    @Test fun theTestLabPassesOnlyWhenFramesWereReallyDrawn() {
        val s = running
        val later = s.copy(playback = s.playback.copy(framesRebuilt = 124))
        assertEquals("PASS · +24 frames rebuilt", later.labResult(s))
        assertEquals("FAIL · no new frames", s.labResult(s))
        assertEquals("a dropped frame is no rebuilt frame", "FAIL · no new frames", s.copy(playback = s.playback.copy(droppedFrames = 99)).labResult(s))
        assertEquals("BLOCKED · the film isn't proven SDR", s.copy(effective = false, reason = "the film isn't proven SDR").labResult(s))
        assertEquals("SKIP · interrupted", later.copy(generation = 4).labResult(s))
        assertEquals("SKIP · off", later.copy(requested = false).labResult(s))
    }

    @Test fun theReportKeepsTheIsolatedTestApartFromPlayback() {
        val r = running.report()
        assertEquals("5.0", r["isolatedBenchmark.gpuMs"])
        assertEquals("12.5", r["isolatedBenchmark.filmLimitMs"])
        assertEquals("100", r["playback.framesRebuilt"])
        assertEquals("7", r["playback.droppedFramesAnyCause"])
        assertEquals("the isolated time never stands in for playback", "not measured", r["playback.gpuMs"])
        assertEquals("LIGHT", r["thermal"]); assertEquals("CONFIRMED_HALF", r["layout"]); assertEquals("PASSED", r["deviceCheck"]); assertEquals("no", r["stopped"])
        val bare = running.copy(requested = true, effective = false, reason = StereoRebuildPolicy.CONFIRM, stopped = "the device is hot",
            deviceCheck = StereoDeviceCheck.NOT_CHECKED, thermal = null, benchmark = null).report()
        assertEquals("missing values keep their key", r.keys, bare.keys)
        assertEquals("true", bare["requested"]); assertEquals("false", bare["effective"]); assertEquals("the device is hot", bare["stopped"])
        for (k in listOf("thermal", "isolatedBenchmark.gpuMs", "isolatedBenchmark.scaledToFilmMs")) assertEquals("not measured", bare[k])
        assertEquals("every device fault has a word", StereoGpu.Fault.entries.map { it.name }, StereoDeviceCheck.entries.map { it.name }.drop(3))
        assertEquals(listOf("NONE", "SEVERE", "SHUTDOWN", "UNKNOWN"), listOf(0, 3, 6, 99).map { StereoRebuildState.thermalName(it) })
    }

    @Test fun theTableIsWholeAndSmall() {
        val bytes = java.util.Base64.getDecoder().decode(HalfSbsTable.BASE64)
        assertEquals(HalfSbsTable.PLACES * HalfSbsTable.WEIGHTS, bytes.size)
        // -128 is never used, so 128 is a true zero and the range is even.
        assertTrue(bytes.none { it.toInt() == 0 })
        assertTrue(HalfSbsTable.SCALE in 0.1f..1f)
    }
}
