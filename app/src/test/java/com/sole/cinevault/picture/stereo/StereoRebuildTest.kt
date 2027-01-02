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
    private fun timing(tier: StereoTier, slow: Float, typical: Float = slow * .9f, samples: Int = 12) = StereoTiming(tier, typical, slow, 40f, 25f, .3f, null, samples)
    private fun gpu(balanced: Float?, lite: Float?) = StereoGpu(true, null, listOfNotNull(balanced?.let { timing(StereoTier.BALANCED, it) }, lite?.let { timing(StereoTier.LITE, it) }))
    private val fast = gpu(4f, 2f)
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

    @Test fun onlyYourHalfChoiceForThisFileCounts() {
        fun layout(confirmed: PackingChoice?, w: Int = 1920, h: Int = 1080, par: Float = 1f, local: Boolean = true) =
            StereoRebuildPolicy.layout(StereoRebuildSource(w, h, par, confirmed = confirmed, local = local))
        // A shape that can only be Half is still a guess without your word.
        for (none in listOf(null, PackingChoice.AUTO)) assertEquals(StereoLayoutProof.PENDING, layout(none))
        assertEquals(StereoLayoutProof.CONFIRMED_HALF, layout(PackingChoice.HALF_SBS))
        assertEquals("your word settles 2.70, which could be either", StereoLayoutProof.CONFIRMED_HALF, layout(PackingChoice.HALF_SBS, 1836, 680))
        assertEquals("square pixels not assumed", StereoLayoutProof.CONFIRMED_HALF, layout(PackingChoice.HALF_SBS, 1440, 1080, 4f / 3f))
        assertEquals("but not against the shape", StereoLayoutProof.MISMATCH, layout(PackingChoice.HALF_SBS, 1920, 540))
        assertEquals(StereoLayoutProof.MISMATCH, layout(PackingChoice.HALF_SBS, 1000, 1080))
        assertEquals(StereoLayoutProof.FULL, layout(PackingChoice.FULL_SBS))
        for (c in listOf(PackingChoice.MONO, PackingChoice.HALF_TB, PackingChoice.FULL_TB)) assertEquals(StereoLayoutProof.OTHER, layout(c))
        assertEquals("no format yet", StereoLayoutProof.WAITING, layout(PackingChoice.HALF_SBS, 0, 0))
        assertEquals("another file's choice", StereoLayoutProof.NOT_LOCAL, layout(PackingChoice.HALF_SBS, local = false))
        assertEquals(StereoRebuildPolicy.CONFIRM, plan(film.copy(confirmed = null)).reason)
        assertTrue("the reason says what to do", "3D Cinema" in StereoRebuildPolicy.CONFIRM)
        refused(plan(film.copy(confirmed = null)), plan(film.copy(local = false)), plan(film.copy(height = 540)), plan(film.copy(confirmed = PackingChoice.FULL_SBS)))
    }

    @Test fun theGpuMustProveItselfAndBeFastEnough() {
        assertEquals(StereoRebuildPolicy.PAUSE, plan(gpu = null).reason)
        assertTrue("the reason says what to do", "pause" in StereoRebuildPolicy.PAUSE)
        assertEquals(StereoRebuildPolicy.CHECKING, StereoRebuildPolicy.plan(true, true, film, null, false, null, checking = true).reason)
        refused(*StereoGpu.Fault.entries.map { plan(gpu = StereoGpu(false, it)) }.toTypedArray())
        assertFalse("works, but no time", plan(gpu = StereoGpu(true, null)).runs)
        assertFalse("60 frames a second leave 5 ms", plan(film.copy(frameRate = 60f), gpu = gpu(9f, 6f)).runs)
        assertTrue("a smaller film costs less", plan(film.copy(width = 1280, height = 720, frameRate = 60f), gpu = gpu(6f, 3f)).runs)
        assertFalse("unknown rate counts as 30", plan(film.copy(frameRate = 0f), gpu = gpu(11f, null)).runs)
    }

    @Test fun theBestTierThatFitsIsChosenAndTheLimitHasNotMoved() {
        fun tier(g: StereoGpu, ceiling: StereoTier = StereoTier.BALANCED) = StereoRebuildPolicy.plan(true, true, film, g, false, null, ceiling = ceiling).tier
        assertEquals(12.5f, StereoRebuildPolicy.limit(film), 0.001f)
        assertEquals(StereoTier.BALANCED, tier(gpu(12f, 5f)))
        assertEquals("13.8 ms is still too slow, but Lite fits", StereoTier.LITE, tier(gpu(13.8f, 5f)))
        assertEquals(null, tier(gpu(13.8f, 12.6f)))
        assertEquals("Balanced drew the test picture wrong", StereoTier.LITE, tier(gpu(null, 5f)))
        assertEquals("eased earlier in this film", StereoTier.LITE, tier(gpu(6f, 3f), StereoTier.LITE))
        assertEquals("the slow time decides, not the typical one", StereoTier.LITE,
            tier(StereoGpu(true, null, listOf(timing(StereoTier.BALANCED, slow = 13f, typical = 10f), timing(StereoTier.LITE, 4f)))))
    }

    @Test fun anUnsteadyTimeIsNoPass() {
        val shaky = timing(StereoTier.BALANCED, slow = 9f, typical = 4f)
        assertFalse(shaky.reliable)
        assertFalse("too few groups", timing(StereoTier.BALANCED, 4f, samples = 7).reliable)
        assertFalse(plan(gpu = StereoGpu(true, null, listOf(shaky))).runs)
        assertEquals("only unsteady times are no answer", null, StereoGpu.read(StereoGpu(true, null, listOf(shaky)).write()))
    }

    @Test fun theStoredCheckSurvivesAndBadTextIsNoAnswer() {
        val clocked = StereoGpu(true, null, listOf(timing(StereoTier.BALANCED, 9.5f).copy(gpuMs = 8.25f), timing(StereoTier.LITE, 4f)))
        for (g in listOf(fast, clocked) + StereoGpu.Fault.entries.map { StereoGpu(false, it) }) assertEquals(g, StereoGpu.read(g.write()))
        for (t in listOf(null, "", "true", "true;;", "true;;BALANCED,1,2", "true;;BALANCED,NaN,2,3,4,5,,12", "true;;TURBO,1,2,3,4,5,,12", "maybe;;", "true;13.8;"))
            assertEquals(t, null, StereoGpu.read(t))
        assertEquals(StereoGpu.Fault.FAILED, StereoGpu.read("false;SOMETHING_NEW;")?.fault)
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

    @Test fun repeatedDropsEaseTheRebuildAndThenEndItForThisFilmOnly() {
        val g = StereoRebuildGuard()
        fun bad(at: Long) = g.dropped(50, 5_000, 24f, at)
        assertFalse("start-up burst", bad(2_000)); assertFalse(bad(7_000)); assertFalse(g.dropped(2, 5_000, 24f, 12_000)); assertFalse(bad(17_000))
        assertTrue(bad(22_000))
        assertEquals("first a lighter tier", StereoTier.LITE, g.ease(StereoTier.BALANCED, "too many dropped frames") { true })
        assertEquals(null, g.stopped); assertEquals(StereoTier.LITE, g.ceiling)
        assertFalse("the new tier gets time to settle", bad(3_000)); assertFalse(bad(8_000)); assertTrue(bad(13_000))
        assertEquals("then the end", null, g.ease(StereoTier.LITE, "too many dropped frames") { true })
        assertEquals("too many dropped frames", g.stopped); assertFalse("reported once", bad(27_000))
        repeat(100) { g.installed() }
        assertEquals("never up again in this film", StereoTier.LITE, g.ceiling)
        g.newFilm(); assertEquals(null, g.stopped); assertEquals(StereoTier.BALANCED, g.ceiling)
        assertEquals("nothing lighter is fast enough", null, g.ease(StereoTier.BALANCED, "the device is hot") { false }); assertEquals("the device is hot", g.stopped)
        val slow = StereoRebuildGuard()
        repeat(5) { assertFalse("50 frames lost over ten minutes is fine", slow.dropped(50, 600_000, 24f, 700_000L * (it + 1))) }
        assertFalse("unknown rate", slow.dropped(50, 5_000, Float.NaN, 9_000_000))
    }

    @Test fun theReferenceKeepsFlatPicturesEyesAndMirrors() {
        val map = java.util.Base64.getDecoder().decode(HalfSbsTable.BASE64)
        val w = 32; val h = 20
        for (tier in StereoTier.entries) {
            fun run(p: IntArray) = HalfSbsReference.rebuild(p, w, h, tier, map)
            assertTrue(run(IntArray(w * h) { 0x336699 }).all { it == 0x336699 })
            run(IntArray(w * h) { if (it % w < w / 2) 0 else 0xFFFFFF }).forEachIndexed { i, c -> assertEquals(if (i % (w * 2) < w) 0 else 0xFFFFFF, c) }
            val p = HalfSbsReference.testPicture(w, h)
            val a = run(p)
            val swapped = run(IntArray(w * h) { p[it / w * w + (it % w + w / 2) % w] })
            a.forEachIndexed { i, c -> assertEquals(c, swapped[i / (w * 2) * w * 2 + (i % (w * 2) + w) % (w * 2)]) }
            val mirrored = run(IntArray(w * h) { p[it / w * w + w - 1 - it % w] })
            a.forEachIndexed { i, c -> assertEquals(c, mirrored[i / (w * 2) * w * 2 + w * 2 - 1 - i % (w * 2)]) }
            assertTrue("the test picture exercises $tier", a.toSet().size > 200)
        }
    }

    private val running = StereoRebuildState(true, true, "running", null, StereoLayoutProof.CONFIRMED_HALF, StereoDeviceCheck.PASSED, "LIGHT",
        3, StereoBenchmark(5f, 4.5f, 12.5f, listOf(timing(StereoTier.BALANCED, 5f), timing(StereoTier.LITE, 2f).copy(gpuMs = 1.5f))), StereoPlayback(100, 4_000_000, 7),
        StereoTier.BALANCED, StereoTier.BALANCED, emptyList(), 3840, 1080)

    @Test fun theTestLabPassesOnlyWhenFramesWereReallyDrawn() {
        val s = running
        val later = s.copy(playback = s.playback.copy(framesRebuilt = 124))
        assertEquals("PASS · +24 frames rebuilt · Balanced", later.labResult(s))
        assertEquals("FAIL · no new frames", s.labResult(s))
        assertEquals("a dropped frame is no rebuilt frame", "FAIL · no new frames", s.copy(playback = s.playback.copy(droppedFrames = 99)).labResult(s))
        assertEquals("BLOCKED · the film isn't proven SDR", s.copy(effective = false, reason = "the film isn't proven SDR").labResult(s))
        assertEquals("SKIP · interrupted", later.copy(generation = 4).labResult(s))
        assertEquals("SKIP · off", later.copy(requested = false).labResult(s))
    }

    @Test fun theReportKeepsTheIsolatedTestApartFromPlayback() {
        val trial = running.copy(temporary = true, requestedTier = StereoTier.LITE,
            benchmarkTier = StereoTier.BALANCED, tier = null, effective = false).report()
        assertEquals("true", trial["temporary"])
        assertEquals("LITE", trial["requestedTier"])
        assertEquals("BALANCED", trial["benchmarkTier"])
        assertEquals("none", trial["tier"])
        val r = running.report()
        assertEquals("5.0", r["isolatedBenchmark.gpuMs"])
        assertEquals("12.5", r["isolatedBenchmark.filmLimitMs"])
        assertEquals("100", r["playback.framesRebuilt"])
        assertEquals("7", r["playback.droppedFramesAnyCause"])
        assertEquals("the isolated time never stands in for playback", "not measured", r["playback.gpuMs"])
        assertEquals("BALANCED", r["tier"]); assertEquals("2.0", r["isolatedBenchmark.lite.slowMs"]); assertEquals("1.5", r["isolatedBenchmark.lite.gpuClockMs"])
        assertEquals("no GPU clock on this driver", "not measured", r["isolatedBenchmark.balanced.gpuClockMs"]); assertEquals("40.0", r["isolatedBenchmark.balanced.firstFrameMs"])
        assertEquals("LIGHT", r["thermal"]); assertEquals("CONFIRMED_HALF", r["layout"]); assertEquals("PASSED", r["deviceCheck"]); assertEquals("no", r["stopped"])
        val bare = running.copy(requested = true, effective = false, reason = StereoRebuildPolicy.CONFIRM, stopped = "the device is hot",
            deviceCheck = StereoDeviceCheck.NOT_CHECKED, thermal = null, benchmark = null, tier = null).report()
        assertEquals("missing values keep their key", r.keys, bare.keys)
        assertEquals("true", bare["requested"]); assertEquals("false", bare["effective"]); assertEquals("the device is hot", bare["stopped"])
        for (k in listOf("thermal", "isolatedBenchmark.gpuMs", "isolatedBenchmark.scaledToFilmMs")) assertEquals("not measured", bare[k])
        assertEquals("every device fault has a word", StereoGpu.Fault.entries.map { it.name }, StereoDeviceCheck.entries.map { it.name }.drop(3))
        assertEquals(listOf("NONE", "SEVERE", "SHUTDOWN", "UNKNOWN"), listOf(0, 3, 6, 99).map { StereoRebuildState.thermalName(it) })
    }

    @Test fun theNumbersAreWholeAndNeutral() {
        val bytes = java.util.Base64.getDecoder().decode(HalfSbsTable.BASE64)
        assertEquals(HalfSbsTable.GRID * HalfSbsTable.GRID * HalfSbsTable.SLICES * 4, bytes.size)
        // -128 is never used, so 128 is a true zero and the range is even.
        assertTrue(bytes.none { it.toInt() == 0 })
        fun numbers(t: String) = Regex("-?\\d+\\.\\d+").findAll(t).map { it.value.toFloat() }.toList()
        assertEquals(3 * 14, numbers(HalfSbsTable.FILTERS).size)
        val lite = numbers(HalfSbsTable.LITE).filterIndexed { i, _ -> i !in listOf(0, 6) }
        assertEquals(6, lite.size)
        assertEquals("a flat picture stays as bright as it was", 1f, lite.sum(), 0.00001f)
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
