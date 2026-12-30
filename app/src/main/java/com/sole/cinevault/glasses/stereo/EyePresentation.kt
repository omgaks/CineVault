package com.sole.cinevault.glasses.stereo

/** Preserve existing absolute-file keys. Only local document URIs join
 * this namespace, so URLs containing transient credentials are excluded. */
internal fun swapPreferenceKey(path: String?): String? {
    val identifier = path?.takeIf { it.startsWith("/") ||
        (it.startsWith("content://", ignoreCase = true) && it.length > 10) } ?: return null
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(identifier.toByteArray())
    return "swap_" + digest.take(16).joinToString("") { b -> "%02x".format(b) }
}

internal data class EyePresentation(
    val mode: StereoPlaybackMode,
    val dual: Boolean,
    val effectMatches: Boolean,
) {
    val packed get() = dual && (mode == StereoPlaybackMode.SIDE_BY_SIDE || effectMatches)
    val maskSingleEye get() = dual && !packed
    val canSwap get() = dual && mode != StereoPlaybackMode.NORMAL_2D && effectMatches
    fun sourceEye(width: Int, height: Int): Pair<Int, Int> = when (mode) {
        StereoPlaybackMode.SIDE_BY_SIDE -> width / 2 to height
        StereoPlaybackMode.TOP_BOTTOM -> width to height / 2
        StereoPlaybackMode.NORMAL_2D -> width to height
    }
}

/** Main-thread changes invalidate in-flight copies even if the setting toggles back. */
internal class EyeOrder {
    private var swapped = false
    var revision = 0L
        private set

    fun update(value: Boolean) {
        if (value == swapped) return
        swapped = value
        revision++
    }
}

/** Browsing duplicates the UI. A projected player owns its own packing and masking. */
internal fun ownsPackedWindow(dual: Boolean, projected: Boolean, film: Boolean, packed: Boolean) =
    dual && (projected || (film && packed))
