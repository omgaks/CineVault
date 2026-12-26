package com.sole.cinevault.glasses

import android.os.SystemClock

internal enum class TapZone { LEFT, MIDDLE, RIGHT }

/** The film's double-tap zones: outer 35% on each side skip, the middle plays or pauses. */
internal fun tapZone(xFraction: Float): TapZone = when {
    xFraction < 0.35f -> TapZone.LEFT
    xFraction > 0.65f -> TapZone.RIGHT
    else -> TapZone.MIDDLE
}

/**
 * B13-05: where the finger really tapped on the tablet pad.
 *
 * A pad tap reaches the film as a click at the Halo pointer, which stays where it was left. A double
 * tap on the film is about the side of the tablet, not about the pointer: with the pointer resting
 * on the right, tapping the left side skipped forward. Buttons, sliders and panels still get the
 * click at the pointer; only the film's own double tap asks here first.
 */
internal object PadTapSide {
    private const val FRESH_MS = 700L
    private var x = 0.5f
    private var at = Long.MIN_VALUE / 2

    fun record(xFraction: Float, nowMs: Long = SystemClock.uptimeMillis()) {
        x = xFraction.coerceIn(0f, 1f); at = nowMs
    }

    /** The pad's tap position, or null when the last tap wasn't made on the pad just now. */
    fun recent(nowMs: Long = SystemClock.uptimeMillis()): Float? = x.takeIf { nowMs - at in 0..FRESH_MS }

    fun clear() { at = Long.MIN_VALUE / 2 }
}
