package com.sole.cinevault.picture.stereo.research
import org.junit.Assert.*; import org.junit.Test
class StereoAdaptiveTest {
    private val p = WorkLevel.entries
    /** A made-up device: [full] = rebuild and picture ms at FULL, reports every 2 s. Returns the levels over time. */
    private fun play(a: StereoAdaptive, seconds: Int, fps: Float, heat: (Int) -> Int = { 0 }, scale: (Int) -> Float = { 1f }, clock: Boolean = true, rebuild: Float = 3.22f, picture: Float = 18.8f): List<WorkLevel> =
        (0 until seconds step 2).map { t -> val l = a.choice.level; val f = 1000f / fps; val x = rebuild * l.rebuildShare * scale(t); val y = picture * l.pictureShare * scale(t); val over = (x + y) / f
            a.report(WorkReading(2000, f, if (over > 1f) 1 - 1 / over else 0f, heat(t), x.takeIf { clock }, y.takeIf { clock })); a.choice.level }
    private fun changes(l: List<WorkLevel>) = l.zipWithNext().count { it.first != it.second }
    @Test fun theOwnersFilmStaysAtTheBestLevel() { assertTrue(play(StereoAdaptive(), 7200, 24f).all { it == WorkLevel.FULL }) }
    @Test fun aFastFilmEasesThePictureBeforeTheRebuildAndThenRests() { val l = play(StereoAdaptive(), 7200, 60f); assertEquals(WorkLevel.EASED, l.first { it != WorkLevel.FULL }); assertEquals(WorkLevel.LIGHT, l.last()); assertEquals(2, changes(l)) }
    @Test fun oneShortHitchChangesNothing() { val l = play(StereoAdaptive(), 600, 24f, scale = { if (it in 100..104) 3f else 1f }); assertEquals(0, changes(l)) }
    @Test fun warmEasesAndCoolReturns() { val l = play(StereoAdaptive(), 3600, 24f, heat = { if (it in 600..1200) 2 else 0 }); assertEquals(WorkLevel.LIGHT, l[590]); assertEquals(WorkLevel.FULL, l.last()); assertEquals(4, changes(l)) }
    @Test fun swingingHeatCantMakeItFlap() { val l = play(StereoAdaptive(), 7200, 24f, heat = { if ((it / 90) % 2 == 0) 2 else 0 }); assertTrue("${changes(l)}", changes(l) <= 8); assertEquals(WorkLevel.LIGHT, l.last()) }
    @Test fun loadBetweenTheTwoLimitsCantMakeItFlap() { val l = play(StereoAdaptive(), 7200, 24f, scale = { 1.3f + .15f * kotlin.math.sin(it / 20f) }); assertTrue("${changes(l)}", changes(l) <= 1) }
    @Test fun withoutAGpuClockItOnlyEases() { val l = play(StereoAdaptive(), 3600, 24f, heat = { if (it in 600..660) 2 else 0 }, clock = false); assertTrue(l.zipWithNext().all { it.second >= it.first }) }
    @Test fun itNeverGoesAboveWhatProtectionAllows() { assertTrue(play(StereoAdaptive(WorkLevel.LIGHT), 3600, 24f).all { it == WorkLevel.LIGHT }) }
    @Test fun everyChangeIsAtLeastSixteenSecondsAfterTheLast() { val l = play(StereoAdaptive(), 7200, 24f, heat = { if ((it / 30) % 2 == 0) 2 else 0 }); val at = l.zipWithNext().mapIndexedNotNull { i, x -> i.takeIf { x.first != x.second } }; assertTrue(at.zipWithNext().all { (a, b) -> (b - a) * 2 >= 14 }) }
}
