package com.sole.cinevault.picture

/** Only the most recently bound view may clear the layout. A disposed controller
 * is terminal even if a Presentation still has a queued effect. */
internal class StereoSurfaceLease {
    private var owner: Any? = null
    private var released = false
    fun bind(token: Any): Boolean {
        if (released) return false
        owner = token
        return true
    }
    fun unbind(token: Any): Boolean {
        if (owner !== token) return false
        owner = null
        return true
    }
    fun release() {
        owner = null
        released = true
    }
}

/** Native packed SDR and plain SDR share the single picture pass. The mono
 * duplication and top/bottom conversion stages have different effect lists. The pass is only
 * reused when its output shape is unchanged: the native SBS pass outputs the dual-eye surface
 * shape, plain SDR the source shape, and Media3 sizes a pass only when it is installed. */
internal fun reusePicturePass(
    installed: Boolean, upscaling: Boolean, oldConversion: Boolean, newConversion: Boolean,
    oldPackedShape: Boolean = false, newPackedShape: Boolean = false,
): Boolean = installed && !upscaling && !oldConversion && !newConversion && oldPackedShape == newPackedShape
