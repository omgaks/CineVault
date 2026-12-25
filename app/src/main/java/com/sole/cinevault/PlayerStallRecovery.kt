package com.sole.cinevault

/** What to do about a buffering episode right now. */
internal enum class StallAction { WAIT, CANCEL, AUTO_RETRY, OFFER_RECOVERY }

/**
 * B11-02: bounded recovery for a buffering episode that makes no progress (b10 T2: Promare at
 * 1:51, buffered position frozen for 32 s, no error, ended only when the player was closed).
 *
 * - No progress means neither the playback position nor the buffered position moved.
 * - After 15 s without progress: one automatic same-position retry for that incident.
 * - After 15 s more (or if this spot already had its retry): stop and offer Retry / Back.
 * - The user's pause, a seek, real progress, closing or a new film cancel it.
 * Never skips content, never retries in a loop.
 */
internal class StallRecoveryPolicy(
    private val retryAfterMs: Long = 15_000,
    private val offerAfterMs: Long = 30_000,
    private val sameSpotMs: Long = 3_000,
) {
    /** Position of the last automatic retry for this film; one per spot. */
    var lastAutoRetryAtMs: Long? = null
        private set

    fun decide(
        stuckForMs: Long,
        startPositionMs: Long,
        positionMs: Long,
        startBufferedMs: Long,
        bufferedMs: Long,
        playIntent: Boolean,
        retriedThisIncident: Boolean,
    ): StallAction {
        if (!playIntent) return StallAction.CANCEL
        if (kotlin.math.abs(positionMs - startPositionMs) > 1_000) return StallAction.CANCEL
        if (bufferedMs > startBufferedMs + 250) return StallAction.WAIT // still loading: slow, not stuck
        val spotRetried = lastAutoRetryAtMs?.let { kotlin.math.abs(it - positionMs) <= sameSpotMs } == true
        return when {
            stuckForMs >= offerAfterMs -> StallAction.OFFER_RECOVERY
            stuckForMs >= retryAfterMs && (retriedThisIncident || spotRetried) -> StallAction.OFFER_RECOVERY
            stuckForMs >= retryAfterMs -> StallAction.AUTO_RETRY
            else -> StallAction.WAIT
        }
    }

    fun recordAutoRetry(positionMs: Long) { lastAutoRetryAtMs = positionMs }
}
