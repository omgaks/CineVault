package com.sole.cinevault.glasses

/** The movie is independent of browse destinations. Switching pads must never
 * pop the movie or invoke the explicit 'end glasses session' action. */
internal data class TabletNavigation(val movie: Boolean, val connected: Boolean, val useTablet: Boolean) {
    val showPlayerRoute get() = movie && !(connected && useTablet)
    val showPad get() = connected && !useTablet
    val offerPadReturn get() = connected && useTablet
}

internal fun nextHoldRate(rate: Int) = when (rate) {
    2 -> 3
    3 -> 5
    else -> 2
}
