package com.sole.cinevault.playback.seekindex

/** Lets the seek bar ask how much of the playing film the background scan has covered. */
internal object SeekIndexProgress {
    private val active = HashMap<String, LiveIndex>()

    @Synchronized
    fun register(key: String, live: LiveIndex) {
        active[key] = live
    }

    @Synchronized
    fun unregister(live: LiveIndex) {
        val iterator = active.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value === live) iterator.remove()
        }
    }

    /**
     * 0..1 of the film covered by the scan. 1 means "nothing to show": no scan is running for
     * this film (it already has a seek table, or it is fully indexed).
     */
    @Synchronized
    fun scannedFraction(path: String): Float {
        val live = active[SeekIndexStore.keyFor(path)] ?: return 1f
        val duration = live.durationUs
        if (live.complete || duration <= 0L) return 1f
        return (live.lastTimeUs.toFloat() / duration).coerceIn(0f, 1f)
    }
}
