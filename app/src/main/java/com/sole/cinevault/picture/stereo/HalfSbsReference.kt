package com.sole.cinevault.picture.stereo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The rebuild in plain Kotlin, for small pictures only: the answer a GPU has to give before it is trusted
 * with a film ([StereoRebuildCheck]), and the truth for the tests. Pixels are 0xRRGGBB, rows top to bottom.
 */
internal object HalfSbsReference {
    /** [bytes] is the decoded table. Returns a picture twice as wide. */
    fun rebuild(film: IntArray, width: Int, height: Int, bytes: ByteArray): IntArray {
        val eye = width / 2
        val out = IntArray(width * 2 * height)
        val p = Array(5) { FloatArray(4) }
        for (y in 0 until height) for (x in 0 until width * 2) {
            val column = x / 2
            val first = if (x < width) 0 else eye
            val way = if (x % 2 == 0) 1 else -1
            fun at(i: Int, j: Int) = film[(y + j).coerceIn(0, height - 1) * width + (column + way * i).coerceIn(first, first + eye - 1)]
            for (j in 0..4) for (i in 0..3) p[j][i] = floor(luma(at(i - 2, j - 2)) * 255f + .5f) / 255f
            val plain = -.0234375f * p[2][0] + .2265625f * p[2][1] + .8671875f * p[2][2] - .0703125f * p[2][3]
            var xx = 0f
            var yy = 0f
            var xy = 0f
            for (j in 1..3) for (i in 1..2) {
                val gx = (p[j][i + 1] - p[j][i - 1]) * .25f
                val gy = (p[j + 1][i] - p[j - 1][i]) * .5f
                val w = (if (j == 2) 2f else 1f) * i / 16f
                xx += w * gx * gx
                yy += w * gy * gy
                xy += w * gx * gy
            }
            val gap = sqrt((xx - yy) * (xx - yy) + 4 * xy * xy)
            val l1 = sqrt((xx + yy + gap) / 2)
            var v = plain
            if (l1 >= .0025f) {
                val l2 = sqrt(max((xx + yy - gap) / 2, 0f))
                val turn = if (gap > 0f) .5f * atan2(2 * xy, xx - yy) / PI.toFloat() else 0f
                val nudged = turn * 12f + .01f
                val angle = min((nudged - 12f * floor(nudged / 12f)).toInt(), 11)
                val clear = (l1 - l2) / (l1 + l2 + 1e-6f)
                val strength = 1 + (if (l1 >= .008f) 1 else 0) + (if (l1 >= .025f) 1 else 0)
                val place = angle * 12 + 3 * strength + (if (clear >= .25f) 1 else 0) + (if (clear >= .5f) 1 else 0)
                for (j in 0..4) for (i in 0..3)
                    v += ((bytes[place * HalfSbsTable.WEIGHTS + j * 4 + i].toInt() and 255) - 128) * (p[j][i] - plain) * HalfSbsTable.SCALE / 127f
            }
            var least = 1f
            var most = 0f
            for (j in 1..3) for (i in 1..2) { least = min(least, p[j][i]); most = max(most, p[j][i]) }
            val spare = .15f * (most - least)
            v = v.coerceIn(least - spare, most + spare)
            val b = at(-1, 0)
            val c = at(0, 0)
            val fb = .25f / (abs(p[2][1] - v) + .02f)
            val fc = .75f / (abs(p[2][2] - v) + .02f)
            fun mix(shift: Int) = ((b shr shift and 255) * fb + (c shr shift and 255) * fc) / (fb + fc) / 255f
            val lift = v - (.2126f * mix(16) + .7152f * mix(8) + .0722f * mix(0))
            fun level(shift: Int) = ((mix(shift) + lift).coerceIn(0f, 1f) * 255f + .5f).toInt()
            out[y * width * 2 + x] = (level(16) shl 16) or (level(8) shl 8) or level(0)
        }
        return out
    }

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
