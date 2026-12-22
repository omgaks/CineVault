package com.sole.cinevault.glasses

import com.sole.cinevault.glasses.halo.HaloPlayerGestureGeometry as Geometry
import kotlin.math.abs

internal enum class PadAction { UNDECIDED, BRIGHTNESS, VOLUME, TRANSFORM, CANCELLED }

/** Lock the action once. A trailing finger cannot become a new Halo press. */
internal class PadGesturePolicy(private val startX: Float) {
    private var action = PadAction.UNDECIDED
    fun update(count: Int, dx: Float, dy: Float, spread: Float): PadAction {
        if (count != 2) action = PadAction.CANCELLED
        if (action != PadAction.UNDECIDED) return action
        if (maxOf(abs(dx), abs(dy), abs(spread)) < Geometry.ARM_THRESHOLD_FRACTION) return action
        val vertical = abs(dy) > maxOf(abs(dx), abs(spread)) * Geometry.DIRECTION_DOMINANCE
        action = when {
            vertical && startX <= Geometry.SIDE_FRACTION -> PadAction.BRIGHTNESS
            vertical && startX >= 1 - Geometry.SIDE_FRACTION -> PadAction.VOLUME
            else -> PadAction.TRANSFORM
        }
        return action
    }
}

/** Menus and Studios close by themselves only on the tablet; projected ones stay open while in use. */
internal fun allowMenuTimeout(projected: Boolean) = !projected

/** Player controls may hide after inactivity unless a seek drag, a menu or a glasses panel is active. */
internal fun controlsMayAutoHide(draggingSeekbar: Boolean, menuOpen: Boolean, glassesPanelOpen: Boolean) =
    !draggingSeekbar && !menuOpen && !glassesPanelOpen
