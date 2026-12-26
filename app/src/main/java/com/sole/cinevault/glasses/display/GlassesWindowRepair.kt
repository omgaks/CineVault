package com.sole.cinevault.glasses.display

/**
 * One-shot repair for a glasses window that disagrees with its own screen.
 *
 * b4/b5 evidence: at film start the video surface could measure the glasses' full 3840x1080
 * dual-eye screen while the app still treated the output as 2D (packed film fitted as one
 * small frame, crossed eyes, "double" controls). Unlocking the tablet recreated the window and
 * fixed it. [rebuild] does the same on purpose, without ending the glasses session.
 *
 * Bounded: at most once per film per app run, so a mismatch that a fresh window cannot fix
 * can never turn into a rebuild loop.
 */
internal object GlassesWindowRepair {
    /** Set by the attached glasses renderer; null when no glasses window is showing. */
    var handler: ((String) -> Unit)? = null

    private val repaired = mutableSetOf<String>()

    /** True the first time for [filmKey]; false afterwards. */
    @Synchronized
    fun claim(filmKey: String): Boolean = filmKey.isNotEmpty() && repaired.add(filmKey)

    /** Requests a fresh window. Returns false when no window can be rebuilt. */
    fun rebuild(reason: String): Boolean {
        val target = handler ?: return false
        target(reason)
        return true
    }
}

/**
 * The surface owns the truth about the glasses' screen shape: a 3:1-or-wider video surface can
 * only be the glasses' own dual-eye mode. Respects the user's choice to turn automatic
 * detection off.
 */
internal fun surfaceShowsDualEyeScreen(autoDetect: Boolean, widthPx: Int, heightPx: Int): Boolean =
    autoDetect && looksLikeDualEyeDisplay(widthPx, heightPx)

/** The app's 3D state disagrees with a measured dual-eye surface and needs a repair. */
internal fun needsDualEyeRepair(appDualEye: Boolean, surfaceDualEye: Boolean): Boolean =
    surfaceDualEye && !appDualEye
