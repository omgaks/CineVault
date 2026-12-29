package com.sole.cinevault.glasses.stereo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the current film allows in the glasses' 3D mode, shared by the player surface (which
 * knows the format) and the glasses renderer (which shows the reconnect prompt).
 *
 * Constraint precedence (b10): a film that can't be shown in hardware 3D (HDR without a safe
 * eye copy, protected output) outranks a stale "wanted 3D" from before a disconnect, so the
 * app never asks to return to 3D for it. The guard's pause is remembered per viewing (player
 * instance + film), so a rebuilt surface or window can't pause the same viewing twice.
 */
internal object Blocked3dSession {
    /** True while the film on screen is known to be unplayable in hardware 3D. */
    var incompatibleIn3d by mutableStateOf(false)

    private val paused = ArrayDeque<String>()

    /** True once per viewing: the first time it is blocked. */
    fun claimPause(viewing: String): Boolean {
        if (viewing in paused) return false
        paused.addLast(viewing)
        while (paused.size > 16) paused.removeFirst()
        return true
    }

    internal fun resetForTest() {
        paused.clear()
        incompatibleIn3d = false
    }
}
