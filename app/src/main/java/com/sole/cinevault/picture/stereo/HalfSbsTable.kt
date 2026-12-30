package com.sole.cinevault.picture.stereo

/**
 * CineVault's own numbers, written by tools/stereovision/fit.py: don't edit. Least squares, not a neural network
 * and nobody's model. They learned from six textures that are CC0 or NASA public domain (named in fixtures.py);
 * none of their pixels are stored here.
 *
 * [BASE64] is a 5 x 20 RGBA map, one byte each, 128 is zero: how much of each fixed filter a kind of edge needs.
 */
internal object HalfSbsTable {
    const val GRID = 5
    const val SLICES = 4
    /** Strength of the change in brightness, times 256, where the next map starts. Below the first nothing is added. */
    const val STEP0 = "0.001536"
    const val STEP1 = "0.010240"
    const val STEP2 = "0.051200"
    const val STEP3 = "0.256000"
    const val SCALE = "vec3(0.002456, 0.002556, 0.001752)"
    /** The three filters: the row above, the row below, the row itself (six columns). */
    const val FILTERS =
        "dot(a, vec4(-0.177457, 0.090617, 0.541174, -0.295034)) + dot(b, vec4(-0.174919, 0.090766, 0.539912, -0.297496)) + dot(f, vec4(0.119986, 0.035768, -0.066783, 0.000788)) + dot(n, vec2(-0.217392, 0.306827)), " +
        "dot(a, vec4(0.182494, -0.479458, 0.468939, -0.131862)) + dot(b, vec4(-0.186073, 0.478238, -0.468484, 0.128978)) + dot(f, vec4(0.002949, 0.000347, 0.005435, -0.000908)) + dot(n, vec2(0.006193, -0.000492)), " +
        "dot(a, vec4(-0.002635, -0.107313, -0.294365, -0.079568)) + dot(b, vec4(-0.005913, -0.097663, -0.296460, -0.085768)) + dot(f, vec4(0.192085, -0.286738, -0.349510, 0.031128)) + dot(n, vec2(-0.646708, 0.360838))"
    /** Six columns, far to near. Sums to one. */
    const val LITE =
        "film(-3.0) * 0.024803 + a * -0.091122 + b * 0.236223 + c * 0.999856 + d * -0.228271 + film(2.0) * 0.058512"
    const val BASE64 =
        "/4a/gPGRSoDeii2A04xVgPOBwoDnh02A6HgEgN13R4DJgSCAyoZogOl/FIDofziA335bgNF/V4DEgiKA5XlPgOmIAYDgiEaAyHog" +
        "gMh4aoD+eL+A8m1KgN91K4DTblWA833BgPmBxIDUd3SAzGphgNh4a4D3gsKAynRvgLpkYoDLcIuAv29jgMyOY4C7gFiAwX6QgMl/" +
        "lYDIe5KAuH5ZgMqMbYC6nGKAx42OgL6MZoDMc2OA+n3DgNWGc4DMmGKA1oZvgPd+w4DygsGAxFyCgMhWfYDWZ3iA94C3gLdogoC4" +
        "XoqAxG2ggL1kjYDoYnSAsoB6gMCAtoC7f6mAt4GwgMCDhYC4mIGAuKGKgMOToIC8no2A6aF2gO99xIDFpoKAyKl9gNWaeID4freA" +
        "wGTLgLInkYDIK5KA3AptgOxufICkSZmAw1OygL9jvoC4XbKA7QJygLd/qIDSf92AqoDNgJ9+0oDmhZGApbqXgMSrsoDEmLyAuaiy" +
        "gO//b4C/pc2AsdyRgMfXkYDc9G2A6Jt8gA=="
}
