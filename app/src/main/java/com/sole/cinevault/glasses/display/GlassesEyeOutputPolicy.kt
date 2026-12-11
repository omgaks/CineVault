package com.sole.cinevault.glasses.display

/** Pure rendering contract. Hardware layout and movie format are independent inputs. */
internal enum class GlassesEyeOutput { SINGLE_FRAME, DUPLICATED_MONO, NATIVE_STEREO }

internal data class GlassesEyeOutputPlan(
    val video: GlassesEyeOutput,
    val interfaceLayer: GlassesEyeOutput,
)

internal object GlassesEyeOutputPolicy {
    fun resolve(hardware3d: Boolean, filmActive: Boolean, nativeStereoFilm: Boolean): GlassesEyeOutputPlan {
        val mono = if (hardware3d) GlassesEyeOutput.DUPLICATED_MONO else GlassesEyeOutput.SINGLE_FRAME
        return GlassesEyeOutputPlan(
            video = if (hardware3d && filmActive && nativeStereoFilm) GlassesEyeOutput.NATIVE_STEREO else mono,
            interfaceLayer = mono,
        )
    }
}
