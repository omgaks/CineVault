package com.sole.cinevault.glasses.halo

import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** Only determines whether a stationary press needs DOWN. Normal Compose dispatch still hit-tests it. */
internal object CompareBounds {
    private val targets = mutableMapOf<Any, Pair<View, Rect>>()
    fun update(token: Any, view: View, rect: Rect) { targets[token] = view to rect }
    fun remove(token: Any) { targets.remove(token) }
    fun contains(view: View, x: Float, y: Float) =
        targets.values.any { (root, bounds) -> root === view && bounds.contains(Offset(x, y)) }
}
