package com.sole.cinevault.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B13-01: the memory-limit deadlock from the b12 Promare traces, replayed with Media3 1.9.0's own rules. */
class LoadFloorTest {
    /**
     * A film at a constant data rate, stepped every 100 ms. The limit is reached after [limitMs] of
     * film; [backMs] of played film stays in memory; the decoder needs [swallowMs] ahead to move.
     * Returns where playback froze, or null if it reached [endMs].
     */
    private fun play(limitMs: Long, backMs: Long, swallowMs: Long, floor: LoadFloor?, endMs: Long = 200_000): Long? {
        var position = 0L; var loaded = 0L; var loading = true; var discarded = 0L; var still = 0; var peak = 0L
        while (position < endMs) {
            discarded = maxOf(discarded, position - backMs)
            val ahead = loaded - position
            fun full() = loaded - discarded >= limitMs
            // DefaultLoadControl.shouldContinueLoading with size before time (what b12 used).
            if (ahead < 15_000) loading = !full() else if (ahead >= 50_000 || full()) loading = false
            var go = floor?.allow(loading, ahead, 1f) ?: loading
            // ExoPlayerImplInternal: below 500 ms the kept data is thrown away and asked again.
            if (!go && ahead < 500) { discarded = position; go = !full() }
            if (go) loaded += 1_000
            if (loaded - position > swallowMs) { position += 100; still = 0 } else if (++still > 100) return position
            peak = maxOf(peak, loaded - discarded)
        }
        lastPeak = peak
        return null
    }
    private var lastPeak = 0L

    @Test fun theOldRuleFreezesLikeTheTraces() {
        // 18 s to the limit, 30 s kept, decoder dry at 600 ms: stops for good one buffer later.
        val frozen = play(18_000, 30_000, 600, floor = null)!!
        assertTrue("$frozen", frozen in 16_000..19_000)
        // A decoder that only runs dry below 500 ms is rescued by Media3 itself, as at 91263 ms.
        assertEquals(null, play(18_000, 30_000, 400, floor = null))
    }

    @Test fun theFloorKeepsEveryCaseMoving() {
        for (limit in listOf(2_000L, 6_000L, 12_000L, 18_000L, 27_000L)) for (swallow in listOf(400L, 600L, 800L, 2_000L)) for (back in listOf(5_000L, 15_000L, 30_000L))
            assertEquals("limit=$limit swallow=$swallow back=$back", null, play(limit, back, swallow, LoadFloor()))
    }

    @Test fun memoryStaysBoundedByWhatIsKeptPlusTheFloor() {
        play(18_000, 15_000, 600, LoadFloor())
        assertTrue("$lastPeak", lastPeak <= 15_000 + 8_000 + 1_000)
    }

    @Test fun itStaysOutOfTheWayAndDoesNotFlicker() {
        val f = LoadFloor()
        assertTrue(f.allow(true, 100, 1f)); assertFalse(f.holding)
        assertFalse(f.allow(false, 4_000, 1f))
        assertTrue(f.allow(false, 3_999, 1f)); assertTrue(f.allow(false, 7_900, 1f)); assertFalse(f.allow(false, 8_000, 1f)); assertFalse(f.allow(false, 5_000, 1f))
        assertEquals(1, f.uses)
        assertTrue("double speed needs twice the film", f.allow(false, 7_000, 2f))
    }
}
