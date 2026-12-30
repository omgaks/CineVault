package com.sole.cinevault.picture.stereo

import com.sole.cinevault.picture.PictureShaderParams

/**
 * The five pictures of the fair comparison, all drawn from one frozen film frame. [COMBINED] and [PLAYER] differ
 * only in sharpening: the player halves it for films once the columns are rebuilt. For drawn films, or a look
 * without sharpening, these two are the same picture and the report says so.
 */
internal enum class StereoArm(val label: String, val rebuilt: Boolean, private val look: Int) {
    ORIGINAL("Original", false, 0),
    ENHANCED("Look only", false, 1),
    REBUILT("StereoVision only", true, 0),
    COMBINED("StereoVision and look, full sharpening", true, 1),
    PLAYER("StereoVision and look, as the player sends them", true, 2);

    /** [alone] is the look without the rebuild, [together] the same look as the player sends it with the rebuild on. */
    fun params(alone: PictureShaderParams, together: PictureShaderParams) = when (look) {
        0 -> PictureShaderParams.OFF
        1 -> alone
        else -> together
    }
}
