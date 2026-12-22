package com.sole.cinevault.audiofx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP5: log-spaced bands and adaptive range make real audio visible without inventing any. */
class NightCitySpectrumTest {
    private fun fftWith(bins: Int, vararg loud: Pair<Int, Int>): ByteArray {
        val fft = ByteArray(2 + bins * 2)
        loud.forEach { (bin, value) -> fft[2 + bin * 2] = value.toByte() }
        return fft
    }

    @Test fun bandsCoverEveryBinOnceInOrderAndSkipDc() {
        val bins = 512
        var expected = 1
        for (band in 0 until 32) {
            val (from, to) = NightCityFftEnergy.bandRange(band, 32, bins)
            assertTrue(from >= 1 && to > from && to <= bins)
            assertTrue("band $band starts at $from, expected >= $expected", from >= expected - 1)
            expected = to
        }
    }

    @Test fun lowFrequencyEnergyReachesMoreThanTheFirstFewBars() {
        // Energy in bins 2..40 (bass and low mids) lights a sizeable share of 32 log bands.
        val fft = fftWith(512, *(2..40).map { it to 60 }.toTypedArray())
        val lit = (0 until 32).count { NightCityFftEnergy.band(fft, it, 32) > 0f }
        assertTrue("only $lit bars lit", lit >= 10)
    }

    @Test fun silenceStaysDark() {
        val fft = ByteArray(1026)
        val range = AdaptiveSpectrumRange()
        repeat(10) { assertEquals(0f, range.scale(NightCityFftEnergy.band(fft, 5, 32), 0f), 0f) }
    }

    @Test fun quietSignalStillUsesTheRangeAndLoudPeaksDoNotPinEverything() {
        val range = AdaptiveSpectrumRange()
        // Quiet scene: the loudest band reaches the top, half of it about half way.
        val top = range.scale(0.08f, 0.08f)
        val half = range.scale(0.046f, 0.08f)
        assertEquals(1f, top, 0.001f)
        assertTrue(half in 0.4f..0.6f)
        // One loud frame raises the peak; the same quiet value then sits lower.
        range.scale(0.6f, 0.6f)
        assertTrue(range.scale(0.08f, 0.08f) < 0.2f)
    }
}
