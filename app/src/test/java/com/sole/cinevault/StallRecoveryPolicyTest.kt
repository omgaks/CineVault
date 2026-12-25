package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Test

/** b10 T2 lines 2759-2795: Promare at 111002 ms, buffered 111540 ms, frozen, intent true. */
class StallRecoveryPolicyTest {
    private val position = 111_002L
    private val buffered = 111_540L

    private fun StallRecoveryPolicy.at(stuckMs: Long, pos: Long = position, buf: Long = buffered,
                                       intent: Boolean = true, retried: Boolean = false) =
        decide(stuckMs, position, pos, buffered, buf, intent, retried)

    @Test
    fun waitsUntilFifteenSecondsWithoutProgress() =
        assertEquals(StallAction.WAIT, StallRecoveryPolicy().at(14_000))

    @Test
    fun oneAutomaticRetryThenRecoveryOffered() {
        val policy = StallRecoveryPolicy()
        assertEquals(StallAction.AUTO_RETRY, policy.at(15_000))
        policy.recordAutoRetry(position)
        // Same incident, still frozen after the retry: stop and ask, never a second automatic try.
        assertEquals(StallAction.OFFER_RECOVERY, policy.at(16_000, retried = true))
    }

    @Test
    fun aNewStallAtTheSameSpotGetsNoSecondAutomaticRetry() {
        val policy = StallRecoveryPolicy()
        policy.recordAutoRetry(position)
        // The retry's own re-prepare starts a new buffering episode at the same spot.
        assertEquals(StallAction.OFFER_RECOVERY, policy.at(15_000))
    }

    @Test
    fun aStallElsewhereInTheFilmGetsItsOwnRetry() {
        val policy = StallRecoveryPolicy()
        policy.recordAutoRetry(10_000)
        assertEquals(StallAction.AUTO_RETRY, policy.at(15_000))
    }

    @Test
    fun pauseSeekAndProgressCancel() {
        val policy = StallRecoveryPolicy()
        assertEquals(StallAction.CANCEL, policy.at(20_000, intent = false))
        assertEquals(StallAction.CANCEL, policy.at(20_000, pos = position + 5_000))
        assertEquals(StallAction.WAIT, policy.at(20_000, buf = buffered + 2_000)) // still loading, slowly
    }

    @Test
    fun alwaysStopsByThirtySeconds() =
        assertEquals(StallAction.OFFER_RECOVERY, StallRecoveryPolicy().at(30_000))
}
