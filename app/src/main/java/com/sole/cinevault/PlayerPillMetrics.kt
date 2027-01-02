package com.sole.cinevault

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

/**
 * Shared sizes for the floating player pills so the lock pill, the right-hand
 * pill column and the voice button always line up, in portrait and landscape.
 * Landscape screens are short, so the pills are a little more compact there.
 */
internal object PlayerPillMetrics {
    /** A full touch target on every screen; only the gaps get tighter on short ones. */
    @Suppress("UNUSED_PARAMETER") fun height(landscape: Boolean): Dp = 48.dp
    fun gap(landscape: Boolean): Dp = if (landscape) 6.dp else 5.dp
    fun iconBox(landscape: Boolean): Dp = if (landscape) 26.dp else 28.dp
    fun icon(landscape: Boolean): Dp = if (landscape) 20.dp else 22.dp
    fun top(landscape: Boolean): Dp = if (landscape) 10.dp else 14.dp
    fun voiceSize(landscape: Boolean): Dp = if (landscape) 44.dp else 48.dp
    val end: Dp = 14.dp

    /** Width of the right-hand column, reported by the column so the lock pill can match it. */
    var rightColumnWidth: Dp by mutableStateOf(Dp.Unspecified)

    /** Height of the right-hand column, so floating status pills can stack right under its last pill. */
    var rightColumnHeight: Dp by mutableStateOf(Dp.Unspecified)

    /** Height taken by the auto-sync floating pill when it is showing (0 otherwise), so later pills stack under it. */
    var autoSyncStackHeight: Dp by mutableStateOf(0.dp)

    /** Widths of floating pills that are showing (keyed by pill), so windows can keep clear of them. */
    val floatingWidths = androidx.compose.runtime.mutableStateMapOf<String, Dp>()

    /** Widest floating pill right now, or 0. */
    fun widestFloating(): Dp = floatingWidths.values.maxOfOrNull { it } ?: 0.dp

    /** Top offset for a floating pill that sits under the last right pill. */
    fun floatingTop(landscape: Boolean): Dp =
        top(landscape) + (if (rightColumnHeight.isSpecified) rightColumnHeight else 0.dp) + gap(landscape)
}
