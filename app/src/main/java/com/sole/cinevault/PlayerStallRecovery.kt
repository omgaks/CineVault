package com.sole.cinevault

/** What to do about a buffering episode right now. */
internal enum class StallAction { WAIT, CANCEL, AUTO_RETRY, OFFER_RECOVERY }

/**
 * B11-02: bounded recovery for buffering that stops making progress (b10 T2: Promare at 1:51,
 * buffered position frozen for 32 s, no error, ended only when the player was closed).
 *
 * One instance per player and film; the player screen ticks it about once a second while
 * buffering.
 * - Progress is any forward movement of the playback position (>= 200 ms) or of the buffered
 *   position (>= 250 ms). The no-progress timer restarts at the last progress, so a buffer that
 *   moves briefly and then freezes is still caught.
 * - 15 s without progress: one automatic same-position retry for that spot in the film.
 * - The retry gets its own 15 s window. Progress inside it is a recovery; none means Retry / Back.
 *   The window survives the re-prepare starting a new buffering episode.
 * - A spot that already had its automatic retry never gets another one: the next stall there
 *   goes straight to Retry / Back after 15 s without progress. Never a loop.
 * - Pause, a seek, remote playback or a replaced player owner cancel at once. Closing or a new
 *   film ends the instance itself.
 * It never skips content and never touches watched state.
 */
internal class StallRecoveryPolicy(
    private val noProgressMs: Long = 15_000,
    private val retryWindowMs: Long = 15_000,
    private val sameSpotMs: Long = 3_000,
) {
    private var lastProgressAtMs = 0L
    private var lastPositionMs = 0L
    private var lastBufferedMs = 0L

    /** Spot (film position) and clock time of the automatic retry; one per spot per film. */
    var autoRetryPositionMs: Long? = null
        private set
    private var autoRetryAtMs: Long? = null

    /** Starts a buffering episode (also the one the retry's own re-prepare starts). */
    fun begin(nowMs: Long, positionMs: Long, bufferedMs: Long) {
        // The episode started by the retry's own re-prepare keeps the retry's clock, so that
        // episode is bounded by the retry window rather than restarting the 15 s.
        if (!retryWindowOpen(nowMs, positionMs)) lastProgressAtMs = nowMs
        lastPositionMs = positionMs
        lastBufferedMs = bufferedMs
    }

    private fun atRetriedSpot(positionMs: Long) =
        autoRetryPositionMs?.let { kotlin.math.abs(it - positionMs) <= sameSpotMs } == true

    /** True while the automatic retry's own window is still open for this spot. */
    fun retryWindowOpen(nowMs: Long, positionMs: Long): Boolean {
        val at = autoRetryAtMs ?: return false
        return atRetriedSpot(positionMs) && nowMs - at < retryWindowMs
    }

    fun tick(
        nowMs: Long,
        positionMs: Long,
        bufferedMs: Long,
        playIntent: Boolean,
        remote: Boolean,
        currentOwner: Boolean,
    ): StallAction {
        if (!playIntent || remote || !currentOwner) return StallAction.CANCEL
        // A user seek: a backward jump, or a forward jump beyond what real-time play could cover
        // since the last progress (plus 2 s slack).
        val jump = positionMs - lastPositionMs
        if (jump < -1_000 || jump > 2_000 + (nowMs - lastProgressAtMs)) return StallAction.CANCEL
        if (positionMs - lastPositionMs >= 200 || bufferedMs - lastBufferedMs >= 250) {
            lastProgressAtMs = nowMs
            lastPositionMs = maxOf(lastPositionMs, positionMs)
            lastBufferedMs = maxOf(lastBufferedMs, bufferedMs)
            return StallAction.WAIT
        }
        val retryAt = autoRetryAtMs
        if (retryAt != null && atRetriedSpot(positionMs)) {
            // The retry's window: measured from the retry itself (or later progress), never from
            // the original stall.
            val quietSince = maxOf(retryAt, lastProgressAtMs)
            return if (nowMs - quietSince >= retryWindowMs) StallAction.OFFER_RECOVERY else StallAction.WAIT
        }
        if (nowMs - lastProgressAtMs < noProgressMs) return StallAction.WAIT
        return StallAction.AUTO_RETRY
    }

    /** Records the automatic retry; its window starts now. */
    fun recordAutoRetry(nowMs: Long, positionMs: Long) {
        autoRetryPositionMs = positionMs
        autoRetryAtMs = nowMs
        lastProgressAtMs = nowMs
    }
}
