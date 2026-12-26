package com.sole.cinevault

/** Owned by a single player and title. READY is not evidence of a healthy audio sink. */
internal class SinkRepair {
    private var used = false
    fun claim(writeFailure: Boolean, hasItem: Boolean, remote: Boolean): Boolean {
        if (used || !writeFailure || !hasItem || remote) return false
        used = true
        return true
    }
}

internal fun mayResumeProjection(wasPlaying: Boolean, sameItem: Boolean, unlocked: Boolean,
                                 external: Boolean, remote: Boolean) =
    wasPlaying && sameItem && unlocked && external && !remote
