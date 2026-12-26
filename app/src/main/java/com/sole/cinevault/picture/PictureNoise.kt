package com.sole.cinevault.picture

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * PRISM-05 (F5): the one noise source for dither and film grain. The old `fract(sin(dot()))` hash
 * depends on how each GPU computes sin(): with the error mobile GPUs are allowed, it repeats in
 * visible patterns (tools/prism/grain_hash_harness.py, spike 54 -> 868; white noise is about 14).
 * This one is built from two permutation polynomials, (a*v+1)*v mod m, whose intermediate values
 * are whole numbers below 2^24, so every 32-bit GPU gives the same grain (spike 25). It is one
 * evaluation per pixel instead of two or three.
 */
internal object PictureNoise {
    /** Frame index range; also the first polynomial's period. */
    const val PERIOD = 529
    private const val PERIOD_B = 361

    fun frameIndex(presentationTimeUs: Long): Float = Math.floorMod(presentationTimeUs / 1000L, PERIOD.toLong()).toFloat()

    /** Needs `uniform float uFrame;`. Uniform 0..1 per pixel, then a triangular -1..1 from the same value. */
    const val GLSL = """
const vec2 NOISE_M=vec2(529.0,361.0);
vec2 noiseMod(vec2 v){return v-floor(v/NOISE_M)*NOISE_M;}
vec2 noisePerm(vec2 v){
 vec2 r=noiseMod((vec2(46.0,38.0)*v+1.0)*v);
 r+=NOISE_M*(1.0-step(0.0,r));
 return r-NOISE_M*step(NOISE_M,r);
}
float noise01(vec2 pixel){
 vec2 p=floor(pixel);
 vec2 h=noisePerm(noiseMod(vec2(p.x)));
 h=noisePerm(noiseMod(h+noiseMod(vec2(p.y))));
 h=noisePerm(noiseMod(h+noiseMod(vec2(uFrame))));
 return fract(dot((h+0.5)/NOISE_M,vec2(1.0)));
}
float triangular(float u){float v=2.0*u-1.0;return sign(v)*(1.0-sqrt(1.0-abs(v)));}
"""

    // The same arithmetic in Kotlin, for the CI harness.
    private fun mod(v: Float, m: Int) = v - floor(v / m) * m
    private fun perm(v: Float, a: Int, m: Int): Float {
        val r = mod((a * v + 1f) * v, m)
        return if (r < 0f) r + m else if (r >= m) r - m else r
    }
    private fun part(x: Float, y: Float, frame: Float, a: Int, m: Int): Float {
        var h = perm(mod(x, m), a, m)
        h = perm(mod(h + mod(y, m), m), a, m)
        h = perm(mod(h + mod(frame, m), m), a, m)
        return (h + 0.5f) / m
    }
    fun noise01(x: Int, y: Int, frame: Float): Float {
        val sum = part(x.toFloat(), y.toFloat(), frame, 46, PERIOD) + part(x.toFloat(), y.toFloat(), frame, 38, PERIOD_B)
        return sum - floor(sum)
    }
    fun triangular(u: Float): Float {
        val v = 2f * u - 1f
        val t = 1f - sqrt(1f - kotlin.math.abs(v))
        return if (v < 0f) -t else t
    }
}
