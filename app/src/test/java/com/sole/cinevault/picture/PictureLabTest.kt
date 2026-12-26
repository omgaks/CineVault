package com.sole.cinevault.picture

import com.sole.cinevault.picture.PictureAdaptivePerformancePolicy.Budget
import com.sole.cinevault.picture.PictureAdaptivePerformancePolicy.Load
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRISM-09: the Lab may only repeat what the engine measured or decided. */
class PictureLabTest {
    private fun report(source: PictureFusionPlanner.Source? = null, eye: PictureEyeRequest = PictureEyeRequest.NONE, fps: Float? = null,
                       load: Load = Load.NORMAL, budget: Budget = Budget.BALANCED, installed: Boolean = false, intensity: Float = 0.9f): PictureLabReport {
        val plan = PictureFusionPlanner.plan(PictureFusionPlanner.Input(true, PictureContent.FILM, false, source, 0, 0, eye, load, false))
        return pictureLabReport(source, PictureSourceQualityProfile.UNKNOWN, PictureClassification.SAFE_FALLBACK, false, null, plan, intensity,
            PictureAdaptivePerformancePolicy.Plan(budget, load, 1f, 1f, 1f, "High processing load"), fps, installed, 0, 0, eye, null, null)
    }
    private operator fun PictureLabReport.get(label: String) = facts.toMap()[label]

    @Test fun nothingIsInventedBeforeTheFilmIsKnown() {
        val lab = report()
        listOf("Source", "Codec", "Colour", "Visual check", "Output surface", "Processed frames", "GPU time per frame")
            .forEach { assertEquals(it, NOT_AVAILABLE, lab[it]) }
        assertEquals("None", lab["Passes"])
        assertEquals(PictureProcessingStage.entries.size, lab.stages.size)
    }

    @Test fun eachEyeUsesItsOwnSizeNotThePackedOne() {
        val packed = PictureFusionPlanner.Source(1920, 1080, verifiedSdr = true, eyeSafe = true)
        assertEquals("960 × 1080", report(packed, PictureEyeRequest.SIDE_BY_SIDE)["Each eye"])
        assertEquals("1920 × 540", report(packed, PictureEyeRequest.TOP_BOTTOM)["Each eye"])
        assertFalse("Each eye" in report(packed).facts.toMap())
    }

    @Test fun aLoweredTierSaysSo() {
        assertEquals("Max", report(budget = Budget.FULL, intensity = 1f)["Quality"])
        assertTrue(report(load = Load.CRITICAL, budget = Budget.ECONOMY, intensity = 1f)["Quality"]!!.startsWith("Max requested, Eco applied"))
    }

    @Test fun unidentifiedColourIsNotCalledSdrOrHdr() {
        assertEquals("Not identified, left untouched", report(PictureFusionPlanner.Source(1920, 1080, false, true))["Colour"])
        assertEquals(NOT_AVAILABLE, report(fps = Float.POSITIVE_INFINITY)["Processed frames"])
        assertEquals(NOT_AVAILABLE, report(fps = Float.NaN)["Processed frames"])
        assertEquals("24 per second · filter only", report(fps = 24.3f)["Processed frames"])
    }
}
