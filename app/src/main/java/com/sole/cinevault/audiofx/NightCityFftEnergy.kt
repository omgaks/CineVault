package com.sole.cinevault.audiofx

import kotlin.math.sqrt

/**
 * Android Visualizer FFT uses signed interleaved real/imaginary bytes.
 * The first two entries represent DC and Nyquist, followed by complex pairs.
 * A zero-filled or absent FFT should produce no illumination boost.
 */
internal object NightCityFftEnergy {
    fun at(fft: ByteArray, buildingIndex: Int, buildingCount: Int): Float {
        if (fft.size < 4 || buildingCount <= 0) return 0f
        val complexBins = (fft.size - 2) / 2
        if (complexBins <= 0) return 0f
        val index = (buildingIndex.coerceAtLeast(0).toLong() * complexBins /
            buildingCount).toInt().coerceIn(0, complexBins - 1)
        val offset = 2 + index * 2
        val real = fft[offset].toInt().toFloat()
        val imaginary = fft[offset + 1].toInt().toFloat()
        // Each signed component ranges from -128 to 127.
        return (sqrt(real * real + imaginary * imaginary) / 181.02f).coerceIn(0f, 1f)
    }

    /**
     * Energy of one of [bands] log-spaced bands (music lives mostly in the low bins, so a linear
     * split left most bars silent). RMS of the band's bins, 0..1, before any normalisation.
     */
    fun band(fft: ByteArray, band: Int, bands: Int): Float {
        if (fft.size < 4 || bands <= 0) return 0f
        val bins = (fft.size - 2) / 2
        if (bins <= 1) return 0f
        val (from, to) = bandRange(band.coerceIn(0, bands - 1), bands, bins)
        var sum = 0f
        for (index in from until to) {
            val offset = 2 + index * 2
            val real = fft[offset].toFloat()
            val imaginary = fft[offset + 1].toFloat()
            sum += (real * real + imaginary * imaginary) / (181.02f * 181.02f)
        }
        return sqrt(sum / (to - from)).coerceIn(0f, 1f)
    }

    /** Bin range [from, to) for a log-spaced band, skipping DC; always at least one bin. */
    fun bandRange(band: Int, bands: Int, bins: Int): Pair<Int, Int> {
        val lowest = 1.0
        val ratio = bins.toDouble() / lowest
        val from = (lowest * Math.pow(ratio, band.toDouble() / bands)).toInt().coerceIn(1, bins - 1)
        val to = (lowest * Math.pow(ratio, (band + 1).toDouble() / bands)).toInt().coerceIn(from + 1, bins)
        return from to to
    }
}

/**
 * Adaptive range for the spectrum bars: tracks a slowly falling recent peak so quiet scenes still
 * move clearly and loud scenes do not pin every bar. Below [floor] nothing lights (silence stays
 * dark, no invented activity).
 */
internal class AdaptiveSpectrumRange(private val floor: Float = 0.012f, private val decay: Float = 0.985f) {
    var peak = 0f
        private set

    /** Updates the peak with this frame's loudest band and returns [value] scaled to 0..1. */
    fun scale(value: Float, frameMax: Float): Float {
        peak = maxOf(frameMax, peak * decay, floor * 4f)
        if (value <= floor) return 0f
        return ((value - floor) / (peak - floor)).coerceIn(0f, 1f)
    }
}
