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
 * duplication and top/bottom conversion stages have different effect lists. */
internal fun reusePicturePass(
    installed: Boolean, upscaling: Boolean, oldConversion: Boolean, newConversion: Boolean,
): Boolean = installed && !upscaling && !oldConversion && !newConversion
