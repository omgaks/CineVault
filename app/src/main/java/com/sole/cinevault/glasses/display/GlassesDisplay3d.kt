package com.sole.cinevault.glasses.display

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * "My glasses are in their own 3D display mode."
 *
 * In that mode the glasses send the left half of the screen to the left eye and the right
 * half to the right eye. A 3D film already fits that, but the normal app would look split in
 * two. With this on, the app is drawn once per eye so it looks normal; a 3D film still gets
 * the whole frame. The app cannot press the glasses' own switch, but it can see the screen turn twice as wide, so it follows that by itself; the setting is the manual override.
 */
internal object GlassesDisplay3d {
    private const val PREFS = "cinevault_glasses_pad"
    private const val KEY = "display_3d"
    private const val KEY_AUTO = "display_3d_auto"

    /** The manual switch: always draw the app once per eye. */
    var enabled by mutableStateOf(false)
        private set

    /** Watch the glasses' screen shape and switch by itself (on unless turned off). */
    var autoDetect by mutableStateOf(true)
        private set

    /** The glasses' screen currently looks like two eye views side by side. */
    var wideDetected by mutableStateOf(false)

    /**
     * The glasses were in their own 3D mode when they went away during playback. RayNeo firmware
     * can come back in 2D (1920x1080) after an unplug; the app only notices and asks, it never
     * sends a mode command. Cleared once 3D is seen again or playback ends.
     */
    var wanted3dOnReconnect by mutableStateOf(false)

    /** What the app actually uses: the manual switch, or the glasses' own 3D mode detected. */
    val active: Boolean get() = enabled || (autoDetect && wideDetected)

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY, false)
        autoDetect = prefs.getBoolean(KEY_AUTO, true)
    }

    fun set(context: Context, value: Boolean) {
        com.sole.cinevault.glasses.GlassesTrace.event("manual dual-eye override=$value")
        enabled = value
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY, value).apply()
    }

    fun setAutoDetect(context: Context, value: Boolean) {
        com.sole.cinevault.glasses.GlassesTrace.event("automatic dual-eye detection=$value")
        autoDetect = value
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO, value).apply()
    }
}

/**
 * In the glasses' own 3D mode the screen becomes two eye views side by side (for the RayNeo
 * Air 4 Pro 3840x1080, twice as wide as the normal 16:9 picture). Anything much wider than
 * ~3:1 can only be that.
 */
internal fun looksLikeDualEyeDisplay(widthPx: Int, heightPx: Int): Boolean =
    widthPx > 0 && heightPx > 0 && widthPx.toFloat() / heightPx.toFloat() >= 3f

/** Preserve the last valid detection while Android recreates the display window. */
internal fun resolveDualEyeDisplay(widthPx: Int, heightPx: Int, previous: Boolean): Boolean =
    if (widthPx <= 0 || heightPx <= 0) previous else looksLikeDualEyeDisplay(widthPx, heightPx)

/** A 2D film in the glasses' 3D mode reaches one eye only; worth a note on how to go back. */
internal fun shouldShowReturnTo2dNote(display3dActive: Boolean, filmShown: Boolean, fullFrame3dFilm: Boolean): Boolean =
    display3dActive && filmShown && !fullFrame3dFilm

/** Active output timing can be wide before the Presentation has been remeasured.
 * Neither signal proves a manufacturer's internal optical state. */
internal fun outputLooksStereo(modeWidth: Int, modeHeight: Int, windowWidth: Int, windowHeight: Int,
                               previous: Boolean): Boolean {
    if (looksLikeDualEyeDisplay(modeWidth, modeHeight)) return true
    if (windowWidth > 0 && windowHeight > 0) return looksLikeDualEyeDisplay(windowWidth, windowHeight)
    return resolveDualEyeDisplay(modeWidth, modeHeight, previous)
}

/** Desired 3D (before the unplug) versus the confirmed state now. */
internal fun shouldPromptReturnTo3d(wanted: Boolean, dualNow: Boolean, filmShown: Boolean,
                                    filmIncompatibleIn3d: Boolean = false): Boolean =
    wanted && !dualNow && filmShown && !filmIncompatibleIn3d
