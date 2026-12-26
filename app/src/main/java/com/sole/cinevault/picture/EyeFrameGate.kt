package com.sole.cinevault.picture

/** A playback-thread fence is queued between stop and prepare. Neither an old
 * disable event nor elapsed time proves that a frame belongs to the new output. */
internal class EyeFrameGate {
    var pending = false
        private set
    private var epoch = 0L
    private var armed = false
    private var since = 0L

    fun restarted(nowMs: Long): Long {
        pending = true
        armed = false
        since = nowMs
        return ++epoch
    }

    fun stoppedThrough(ticket: Long, timeMs: Long) {
        if (pending && ticket == epoch) {
            armed = true
            since = maxOf(since, timeMs)
        }
    }

    fun frameShown(renderedAtMs: Long, output: Any, bound: Any?): Boolean {
        if (!pending || !armed || output !== bound || renderedAtMs < since) return false
        pending = false
        return true
    }

    fun abandon() { pending = false; epoch++ }
}
