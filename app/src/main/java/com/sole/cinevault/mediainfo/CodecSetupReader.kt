package com.sole.cinevault.mediainfo

/**
 * What an H.264 or HEVC track states in its own setup data (the sequence parameter set) and Media3
 * doesn't pass on: colour detail, scan type, tier and the crop between coded and visible frame.
 */
internal data class CodecSetup(
    val chroma: String? = null, val bitDepth: Int? = null, val scan: String? = null, val tier: String? = null,
    val codedWidth: Int? = null, val codedHeight: Int? = null,
    /** Left, top, right and bottom pixels that are coded but never shown; null when there are none. */
    val crop: List<Int>? = null,
)

/** 3D layout written inside the picture stream itself, which the container often doesn't repeat. */
internal data class StreamStereo(val code: String, val rightEyeFirst: Boolean? = null)

internal object CodecSetupReader {
    /**
     * B12-16: looks for a frame-packing message (SEI 45, what x264 writes with --frame-packing) or a
     * second MVC view in the first coded picture. [sample] is Annex B, as Android's extractor gives it.
     */
    fun streamStereo(mime: String?, sample: ByteArray): StreamStereo? {
        val hevc = when (mime) { "video/hevc" -> true; "video/avc" -> false; else -> return null }
        var found: StreamStereo? = null
        try {
            for (nal in nalUnits(sample)) {
                if (nal.size < 3) continue
                val type = if (hevc) nal[0].toInt() shr 1 and 0x3F else nal[0].toInt() and 0x1F
                if (!hevc && (type == 15 || type == 20)) return StreamStereo("mvc")
                if (type == (if (hevc) 39 else 6)) found = framePacking(Bits(nal, if (hevc) 2 else 1)) ?: found
            }
        } catch (_: IndexOutOfBoundsException) {
        } catch (_: IllegalArgumentException) {
        }
        return found
    }

    private fun framePacking(b: Bits): StreamStereo? {
        fun number(): Int { var v = 0; while (true) { val n = b.u(8); v += n; if (n != 255) return v } }
        while (b.left > 16) {
            val type = number(); val size = number(); val end = b.at + size * 8
            if (type == 45) {
                b.ue(); if (b.bit() == 1) return null // Cancelled: no packing from here on.
                val layout = b.u(7); b.skip(1); val first = b.u(6)
                return StreamStereo(when (layout) { 3 -> "sbs"; 4 -> "tb"; 5 -> "frames"; else -> "interleaved" },
                    when (first) { 1 -> false; 2 -> true; else -> null })
            }
            b.at = end
        }
        return null
    }


    /** [setup] is Media3's initialization data: NAL units with start codes. Null when nothing usable is there. */
    fun read(mime: String?, setup: List<ByteArray>): CodecSetup? {
        val hevc = when (mime) { "video/hevc" -> true; "video/avc" -> false; else -> return null }
        return try {
            setup.asSequence().flatMap(::nalUnits).firstOrNull { nal ->
                nal.size > 4 && if (hevc) (nal[0].toInt() shr 1 and 0x3F) == 33 else (nal[0].toInt() and 0x1F) == 7
            }?.let { if (hevc) hevcSps(Bits(it, 2)) else avcSps(Bits(it, 1)) }
        } catch (_: IndexOutOfBoundsException) {
            null // Cut short or damaged: say nothing rather than half of it.
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun nalUnits(data: ByteArray): Sequence<ByteArray> = sequence {
        val starts = (0..data.size - 3).filter { data[it] == 0.toByte() && data[it + 1] == 0.toByte() && data[it + 2] == 1.toByte() }
        if (starts.isEmpty()) yield(data)
        starts.forEachIndexed { i, at -> yield(data.copyOfRange(at + 3, starts.getOrElse(i + 1) { data.size })) }
    }

    /** Bit reader that drops the 0x03 bytes a NAL unit inserts after two zeros. */
    private class Bits(nal: ByteArray, header: Int) {
        private val data: ByteArray
        var at = 0
        val left get() = data.size * 8 - at
        init {
            val out = java.io.ByteArrayOutputStream(nal.size); var zeros = 0
            for (i in header until nal.size) {
                val b = nal[i].toInt()
                if (zeros >= 2 && b == 3) { zeros = 0; continue }
                zeros = if (b == 0) zeros + 1 else 0
                out.write(b)
            }
            data = out.toByteArray()
        }
        fun bit(): Int = (data[at shr 3].toInt() shr (7 - (at and 7)) and 1).also { at++ }
        fun u(n: Int): Int { var v = 0; repeat(n) { v = v shl 1 or bit() }; return v }
        fun skip(n: Int) { at += n }
        fun ue(): Int { var zeros = 0; while (bit() == 0) { zeros++; require(zeros <= 31) }; return (1 shl zeros) - 1 + u(zeros) }
        fun se(): Int { val k = ue(); return if (k and 1 == 1) (k + 1) / 2 else -(k / 2) }
    }

    private fun chromaLabel(idc: Int) = listOf("4:0:0", "4:2:0", "4:2:2", "4:4:4").getOrNull(idc)

    private fun setup(chroma: Int, depth: Int, scan: String?, tier: String?, w: Int, h: Int, window: List<Int>, unitX: Int, unitY: Int): CodecSetup {
        require(w in 1..16_384 && h in 1..16_384 && depth in 8..16 && window.all { it in 0..8_192 })
        val crop = listOf(window[0] * unitX, window[2] * unitY, window[1] * unitX, window[3] * unitY)
        return CodecSetup(chromaLabel(chroma), depth, scan, tier, w, h, crop.takeIf { c -> c.any { it > 0 } })
    }

    private val HIGH_PROFILES = setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)

    private fun avcSps(b: Bits): CodecSetup {
        val profile = b.u(8); b.skip(16); b.ue()
        var chroma = 1; var depth = 8; var planes = false
        if (profile in HIGH_PROFILES) {
            chroma = b.ue(); if (chroma == 3) planes = b.bit() == 1
            depth = 8 + b.ue(); b.ue(); b.bit()
            if (b.bit() == 1) repeat(if (chroma == 3) 12 else 8) { i ->
                if (b.bit() == 1) { var last = 8; var next = 8
                    repeat(if (i < 6) 16 else 64) { if (next != 0) next = (last + b.se() + 256) % 256; if (next != 0) last = next } }
            }
        }
        b.ue()
        when (b.ue()) { 0 -> b.ue(); 1 -> { b.bit(); b.se(); b.se(); repeat(b.ue().also { require(it <= 255) }) { b.se() } } }
        b.ue(); b.bit()
        val w = (b.ue() + 1) * 16; val units = b.ue() + 1
        val framesOnly = b.bit() == 1
        if (!framesOnly) b.bit()
        b.bit()
        val window = if (b.bit() == 1) List(4) { b.ue() } else listOf(0, 0, 0, 0)
        val field = if (framesOnly) 1 else 2
        val sub = if (planes) 0 else chroma
        return setup(chroma, depth, if (framesOnly) "Progressive" else "Interlaced coding allowed", null, w, units * 16 * field, window,
            if (sub == 1 || sub == 2) 2 else 1, (if (sub == 1) 2 else 1) * field)
    }

    private fun hevcSps(b: Bits): CodecSetup {
        b.skip(4); val layers = b.u(3); b.skip(1)
        b.skip(2); val high = b.bit() == 1; b.skip(5 + 32)
        val progressive = b.bit() == 1; val interlaced = b.bit() == 1; b.skip(46 + 8)
        val flags = List(layers) { b.bit() to b.bit() }
        if (layers > 0) b.skip(2 * (8 - layers))
        flags.forEach { (p, l) -> if (p == 1) b.skip(88); if (l == 1) b.skip(8) }
        b.ue(); val chroma = b.ue(); val planes = chroma == 3 && b.bit() == 1
        val w = b.ue(); val h = b.ue()
        val window = if (b.bit() == 1) List(4) { b.ue() } else listOf(0, 0, 0, 0)
        val depth = 8 + b.ue()
        val scan = when { progressive && !interlaced -> "Progressive"; interlaced && !progressive -> "Interlaced"; else -> null }
        return setup(chroma, depth, scan, if (high) "High" else "Main", w, h, window,
            if (!planes && (chroma == 1 || chroma == 2)) 2 else 1, if (!planes && chroma == 1) 2 else 1)
    }
}
