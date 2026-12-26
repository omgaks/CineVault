package com.sole.cinevault.glasses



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
    private var finger: Float? = null

    // publish -> receiver -> target dispatch -> Compose runs synchronously on main.
    // No position survives a cancelled gesture, ignored click or delayed callback.
    fun duringRelease(xFraction: Float?, send: () -> Unit) {
        finger = xFraction?.coerceIn(0f, 1f)
        try { send() } finally { clear() }
    }

    fun consume(): Float? = finger.also { clear() }
    fun clear() { finger = null }
}
