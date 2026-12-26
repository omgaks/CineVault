package com.sole.cinevault.glasses

/** A request belongs to one live window and profile, even after an away-and-back switch. */
internal data class FilmTicket(val generation: Long, val profileRevision: Long, val issued: Long) {
    fun valid(current: Long, profile: Long, now: Long) =
        current == generation && profile == profileRevision && now - issued in 0L..2500L
}

internal class DoubleNod {
    private var first: Long? = null
    private var blockedUntil = 0L
    fun accept(now: Long): Boolean {
        if (now < blockedUntil) return false
        val previous = first
        if (previous == null || now - previous > 2000L) {
            first = now
            return false
        }
        if (now - previous < 450L) return false
        first = null
        blockedUntil = now + 2000L
        return true
    }
}
