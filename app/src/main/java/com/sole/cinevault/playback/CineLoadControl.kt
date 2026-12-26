package com.sole.cinevault.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.sole.cinevault.DeviceBudget

/**
 * B13-01: keeps a film loading when played-out data fills the memory limit.
 *
 * Media3 stops loading at its size limit. Data kept for rewinding counts towards that limit and is
 * only given up once less than 0.5 s is left ahead. A decoder can run dry above that line, and then
 * the position stands still, nothing is given up and loading never resumes. In the b12 traces every
 * Promare stall froze with 504 to 782 ms ahead; the one that fell to 494 ms recovered in 0.1 s.
 */
@OptIn(UnstableApi::class)
internal class CineLoadControl(
    budget: DeviceBudget,
    private val memory: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
) : DefaultLoadControl(
    memory,
    MIN_MS, MIN_MS, budget.maxBufferMs, budget.maxBufferMs,
    START_MS, START_MS, RESTART_MS, RESTART_MS,
    if (budget.compact) 32 * 1024 * 1024 else C.LENGTH_UNSET,
    false, false,
    budget.backBufferMs, true,
) {
    private val floor = LoadFloor()
    private val refill = EmergencyRefill(budget.compact)
    private val heap = Runtime.getRuntime()

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val allowed = super.shouldContinueLoading(parameters)
        PlaybackIo.bufferBytes = memory.totalBytesAllocated
        val wasHolding = floor.holding
        val ahead = parameters.bufferedDurationUs / 1_000
        val request = floor.allow(allowed, ahead, parameters.playbackSpeed)
        val blocked = refill.exhausted
        val emergency = refill.permit(!allowed && request, ahead, parameters.playbackPositionUs / 1_000,
            memory.totalBytesAllocated, if (!allowed && request && !blocked)
                heap.maxMemory() - heap.totalMemory() + heap.freeMemory() else 0L,
            android.os.SystemClock.elapsedRealtime())
        if (!blocked && refill.exhausted) com.sole.cinevault.glasses.GlassesTrace.event(
            "refill stopped aheadMs=$ahead allocatedKiB=${memory.totalBytesAllocated / 1024}")
        val result = allowed || emergency
        if (emergency && floor.holding && !wasHolding && floor.uses <= 20) com.sole.cinevault.glasses.GlassesTrace.event(
            "loading kept alive under time floor aheadMs=${parameters.bufferedDurationUs / 1_000} bufferKb=${PlaybackIo.bufferBytes / 1024} use=${floor.uses}")
        return result
    }

    private companion object {
        const val MIN_MS = 15_000
        const val START_MS = 1_500
        const val RESTART_MS = 3_000
    }
}

/** Request emergency loading below [lowMs] ahead, whatever the memory use, and carry on to [highMs]. */
internal class LoadFloor(private val lowMs: Long = 4_000, private val highMs: Long = 8_000) {
    var holding = false
        private set
    var uses = 0
        private set

    fun allow(allowedBySize: Boolean, aheadMs: Long, speed: Float): Boolean {
        val needed = speed.coerceAtLeast(1f)
        if (allowedBySize || aheadMs >= highMs * needed) holding = false
        else if (!holding && aheadMs < lowMs * needed) { holding = true; uses++ }
        return allowedBySize || holding
    }
}

/** A parent refusal can only be overridden for one short refill. An exhausted refill
 * cannot re-arm through jitter around the threshold or an ordinary loader callback. */
internal class EmergencyRefill(compact: Boolean) {
    private val extra = (if (compact) 4 else 12) * 1024 * 1024
    private val ceiling = if (compact) 36 * 1024 * 1024 else 160 * 1024 * 1024
    private var started = -1L
    private var lastAdvance = 0L
    private var bestEnd = 0L
    private var limit = 0
    var exhausted = false
        private set

    fun permit(request: Boolean, ahead: Long, position: Long, bytes: Int, headroom: Long, now: Long): Boolean {
        if (ahead >= 8_000) {
            started = -1L
            exhausted = false
            return false
        }
        if (!request || exhausted) return false
        val end = position + ahead
        if (started < 0) {
            started = now
            lastAdvance = now
            bestEnd = end
            limit = minOf(ceiling, bytes.coerceAtMost(ceiling) + extra)
        }
        if (end >= bestEnd + 100) {
            bestEnd = end
            lastAdvance = now
        }
        exhausted = bytes >= limit || headroom < 16L * 1024 * 1024 ||
            now - started >= 8_000 || now - lastAdvance >= 2_000
        return !exhausted
    }
}
