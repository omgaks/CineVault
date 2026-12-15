package com.sole.cinevault.glasses.display

/** A window can stop before dismissal or as part of it. Neither permits a late
 * start or stop to revive a window that has already relinquished its owners. */
internal class PresentationLifetime {
    var closing = false
        private set

    fun beginDismiss(): Boolean {
        if (closing) return false
        closing = true
        return true
    }

    fun canStart(destroyed: Boolean) = !closing && !destroyed
    fun canStop(destroyed: Boolean) = !destroyed
}
