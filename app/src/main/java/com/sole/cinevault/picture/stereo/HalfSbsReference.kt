package com.sole.cinevault.picture.stereo

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The rebuild in plain Kotlin, for small pictures only: the answer a GPU has to give before it is trusted
 * with a film ([StereoRebuildCheck]), and the truth for the tests. Pixels are 0xRRGGBB, rows top to bottom.
 */
internal object HalfSbsReference {
    private val NUMBER = Regex("-?\\d+\\.\\d+")
    private fun numbers(text: String) = NUMBER.findAll(text).map { it.value.toFloat() }.toList()

    /** [map] is the decoded [HalfSbsTable.BASE64]. Returns a picture twice as wide. */
    fun rebuild(film: IntArray, width: Int, height: Int, tier: StereoTier, map: ByteArray): IntArray =
        if (tier == StereoTier.LITE) lite(film, width, height) else balanced(film, width, height, map)

    /** Calls [pixel] with the film's column offsets (far to near) and row offsets for every output pixel. */
    private inline fun each(film: IntArray, width: Int, height: Int, pixel: (at: (Int, Int) -> Int) -> Int): IntArray {
        val eye = width / 2
        return IntArray(width * 2 * height) { n ->
            val x = n % (width * 2)
            val y = n / (width * 2)
            val first = if (x < width) 0 else eye
            val way = if (x % 2 == 0) 1 else -1
            pixel { i, j -> film[(y + j).coerceIn(0, height - 1) * width + (x / 2 + way * i).coerceIn(first, first + eye - 1)] }
        }
    }

    private fun lite(film: IntArray, width: Int, height: Int): IntArray {
        val w = numbers(HalfSbsTable.LITE).filterIndexed { i, _ -> i !in listOf(0, 6) }   // without the -3.0 and 2.0 of film(...)
        return each(film, width, height) { at ->
            var out = 0
            for (shift in intArrayOf(16, 8, 0)) {
                val p = FloatArray(6) { (at(it - 3, 0) shr shift and 255) / 255f }
                val low = min(p[2], p[3])
                val high = max(p[2], p[3])
                val spare = .15f * (max(high, max(p[1], p[4])) - min(low, min(p[1], p[4])))
                var v = 0f
                for (i in 0..5) v += p[i] * w[i]
                out = out or (level(v.coerceIn(low - spare, high + spare)) shl shift)
            }
            out
        }
    }

    private fun balanced(film: IntArray, width: Int, height: Int, map: ByteArray): IntArray {
        // Per filter: four columns of the row above, four of the row below, six of the row itself.
        val filters = numbers(HalfSbsTable.FILTERS).chunked(14)
        val scale = numbers(HalfSbsTable.SCALE)
        val steps = listOf(HalfSbsTable.STEP0, HalfSbsTable.STEP1, HalfSbsTable.STEP2, HalfSbsTable.STEP3).map { it.toFloat() }
        return each(film, width, height) { at ->
            val p = Array(3) { j -> FloatArray(6) { i -> (luma(at(i - 3, j - 1)) * 255f + .5f).toInt() / 255f } }
            val m = p[1]
            val plain = -.0234375f * m[1] + .2265625f * m[2] + .8671875f * m[3] - .0703125f * m[4]
            var xx = 0f
            var yy = 0f
            var xy = 0f
            for (i in 2..3) {
                val across = (m[i + 1] - m[i - 1]) * 4f
                val down = (p[2][i] - p[0][i]) * 8f
                val share = (i - 1) / 3f
                xx += share * across * across
                yy += share * down * down
                xy += share * across * down
            }
            val energy = xx + yy
            var v = plain
            if (energy >= steps[0]) {
                val slice = steps.drop(1).count { energy >= it }
                val u = (xx - yy) / energy * 2f + 2f
                val t = 2f * xy / energy * 2f + 2f
                val a = min(u.toInt(), 3)
                val b = min(t.toInt(), 3)
                for (k in 0..2) {
                    fun node(i: Int, j: Int) = (map[((slice * 5 + b + j) * 5 + a + i) * 4 + k].toInt() and 255) - 128
                    val need = (node(0, 0) * (1 - u + a) + node(1, 0) * (u - a)) * (1 - t + b) + (node(0, 1) * (1 - u + a) + node(1, 1) * (u - a)) * (t - b)
                    var sum = 0f
                    for (i in 0..3) sum += filters[k][i] * (p[0][i + 1] - plain) + filters[k][4 + i] * (p[2][i + 1] - plain)
                    for (i in 0..5) sum += filters[k][8 + i] * (m[i] - plain)
                    v += need * scale[k] * sum
                }
            }
            var least = 1f
            var most = 0f
            for (j in 0..2) for (i in 2..3) { least = min(least, p[j][i]); most = max(most, p[j][i]) }
            val spare = .15f * (most - least)
            v = v.coerceIn(least - spare, most + spare)
            val far = at(-1, 0)
            val near = at(0, 0)
            val f = .25f / (abs(m[2] - v) + .02f)
            val n = .75f / (abs(m[3] - v) + .02f)
            fun mix(shift: Int) = ((far shr shift and 255) * f + (near shr shift and 255) * n) / (f + n) / 255f
            val lift = v - (.2126f * mix(16) + .7152f * mix(8) + .0722f * mix(0))
            (level(mix(16) + lift) shl 16) or (level(mix(8) + lift) shl 8) or level(mix(0) + lift)
        }
    }

    private fun level(v: Float) = (v.coerceIn(0f, 1f) * 255f + .5f).toInt()

    private fun luma(c: Int) = (.2126f * (c shr 16 and 255) + .7152f * (c shr 8 and 255) + .0722f * (c and 255)) / 255f

    /**
     * A small packed 3D test picture: slopes, a curve, colour edges, a flat part and dark detail, with the
     * right eye shifted, and very different borders at the seam so that a leak between the eyes shows.
     */
    fun testPicture(width: Int, height: Int): IntArray = IntArray(width * height) { n ->
        val y = n / width
        val eye = width / 2
        val right = n % width >= eye
        val x = n % width % eye + if (right) 3 else 0
        val edge = n % width == eye - 1 || n % width == eye
        when {
            edge -> if (right) 0xF0F0F0 else 0x101010
            y < height / 4 -> if ((x + y) % 7 < 3) 0xE04020 else 0x2040C0
            y < height / 2 -> { val d = (x - eye / 2) * (x - eye / 2) * 4 + (y - height / 3) * (y - height / 3); if (d / 40 % 3 == 0) 0x202428 else 0xC8B090 }
            y < height * 3 / 4 -> { val g = (x * 9 + y * 5) % 256; (g shl 16) or ((255 - g) shl 8) or 0x60 }
            x < eye / 2 -> 0x506070
            else -> { val g = 12 + (x * 7 + y * 3) % 11; (g shl 16) or (g shl 8) or g }
        }
    }
}
