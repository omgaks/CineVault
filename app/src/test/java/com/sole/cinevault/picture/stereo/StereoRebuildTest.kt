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
    private fun plan(requested: Boolean = true, sbs: Boolean = true, sdr: Boolean = true, w: Int = 1920, h: Int = 1080, par: Float = 1f,
                     aspect: Float = 16f / 9f, pressure: Boolean = false, suspended: Boolean = false) =
        StereoRebuildPolicy.plan(requested, sbs, sdr, w, h, par, aspect, pressure, suspended)
    private val hd = PictureFusionPlanner.Source(1920, 1080, verifiedSdr = true, eyeSafe = true)
    private fun chain(rebuild: StereoRebuildPlan?, eye: PictureEyeRequest = PictureEyeRequest.SIDE_BY_SIDE, source: PictureFusionPlanner.Source = hd) =
        PictureFusionPlanner.plan(PictureFusionPlanner.Input(false, PictureContent.FILM, false, source, 3840, 1080, eye, Load.NORMAL, false, rebuild = rebuild))

    @Test fun halfFilmsRunAndNothingElseDoes() {
        assertTrue(plan().runs)
        assertTrue("Avatar", plan(w = 1916, h = 1078).runs)
        assertTrue("2.40 film", plan(h = 800, aspect = 2.4f).runs)
        assertTrue("shape not known yet", plan(h = 800).runs)
        listOf(plan(requested = false), plan(sbs = false), plan(sdr = false), plan(w = 3840), plan(w = 1920, h = 540), plan(w = 1921),
            plan(w = 0, h = 0), plan(pressure = true), plan(suspended = true)).forEach { assertFalse(it.reason, it.runs); assertTrue(it.reason.isNotBlank()) }
    }

    @Test fun halfAndFullAreToldApartByShape() {
        assertTrue(StereoRebuildPolicy.isHalf(1920, 1080, 1f, 16f / 9f))
        assertFalse(StereoRebuildPolicy.isHalf(3840, 1080, 1f, 16f / 9f))
        assertFalse("2.40 film in Full", StereoRebuildPolicy.isHalf(3840, 800, 1f, 2.4f))
        assertTrue("square pixels not assumed", StereoRebuildPolicy.isHalf(1440, 1080, 4f / 3f, 16f / 9f))
        assertFalse(StereoRebuildPolicy.isHalf(0, 0, 1f, 16f / 9f)); assertFalse(StereoRebuildPolicy.isHalf(1920, 1080, 1f, Float.NaN))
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
        assertTrue(bad(22_000)); assertTrue(g.suspended); assertFalse("reported once", bad(27_000))
        val slow = StereoRebuildGuard()
        repeat(5) { assertFalse("50 frames lost over ten minutes is fine", slow.dropped(50, 600_000, 24f, 700_000L * (it + 1))) }
        assertFalse("unknown rate", slow.dropped(50, 5_000, Float.NaN, 9_000_000))
        g.newFilm(); assertFalse(g.suspended)
    }

    @Test fun theTableIsWholeAndSmall() {
        val bytes = java.util.Base64.getDecoder().decode(HalfSbsTable.BASE64)
        assertEquals(HalfSbsTable.PLACES * HalfSbsTable.WEIGHTS, bytes.size)
        // -128 is never used, so 128 is a true zero and the range is even.
        assertTrue(bytes.none { it.toInt() == 0 })
        assertTrue(HalfSbsTable.SCALE in 0.1f..1f)
    }
}
