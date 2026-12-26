package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B11-02 final hardening. Based on b10 T2 lines 2759-2795: Promare at 111002 ms, buffered
 * 111540 ms, frozen, play intent true. [Sim] ticks the policy once a second, as the player
 * screen does, and replays what the screen does with each answer.
 */
class StallRecoveryPolicyTest {
    private val start = 111_002L
    private val startBuffered = 111_540L

    private class Sim(var position: Long, var buffered: Long) {
        val policy = StallRecoveryPolicy()
        var now = 1_000_000L
        var intent = true
        var remote = false
        var owner = true
        val actions = mutableListOf<Pair<Long, StallAction>>()
        private var episodeStart = now

        fun begin() { episodeStart = now; policy.begin(now, position, buffered) }

        /** One second passes; [advance] moves the film, the buffer, or both. */
        fun tick(advance: Sim.() -> Unit = {}): StallAction {
            now += 1_000
            advance()
            val action = policy.tick(now, position, buffered, intent, remote, owner)
            actions += (now - episodeStart) to action
            if (action == StallAction.AUTO_RETRY) {
                policy.recordAutoRetry(now, position)
                begin() // stop()/prepare()/seekTo() starts a new buffering episode at the same spot
            }
            return action
        }

        /** Ticks until the screen would stop (anything but WAIT/AUTO_RETRY) or [limit] seconds. */
        fun runUntilStop(limit: Int = 600, advance: Sim.() -> Unit = {}): StallAction {
            repeat(limit) {
                val a = tick(advance)
                if (a == StallAction.CANCEL || a == StallAction.OFFER_RECOVERY) return a
            }
            return StallAction.WAIT
        }

        fun secondsTo(action: StallAction) = actions.indexOfFirst { it.second == action } + 1
        fun count(action: StallAction) = actions.count { it.second == action }
    }

    private fun sim() = Sim(start, startBuffered).also { it.begin() }

    // 1
    @Test
    fun frozenFromTheStartRetriesAtFifteenThenOffersFifteenSecondsAfterTheRetry() {
        val s = sim()
        assertEquals(StallAction.OFFER_RECOVERY, s.runUntilStop())
        assertEquals(15, s.secondsTo(StallAction.AUTO_RETRY))
        assertEquals(30, s.secondsTo(StallAction.OFFER_RECOVERY))
        assertEquals(1, s.count(StallAction.AUTO_RETRY))
    }

    // 2: the b11 reviewer's case. Comparing with the first buffered value would wait forever.
    @Test
    fun briefBufferProgressThenFreezeIsMeasuredFromTheLastProgress() {
        val s = sim()
        var t = 0
        val result = s.runUntilStop { t++; if (t <= 5) buffered += 400 }
        assertEquals(StallAction.OFFER_RECOVERY, result)
        assertEquals(5 + 15, s.secondsTo(StallAction.AUTO_RETRY))
        assertEquals(5 + 15 + 15, s.secondsTo(StallAction.OFFER_RECOVERY))
    }

    @Test
    fun briefPlaybackProgressThenFreezeIsAlsoCaught() {
        val s = sim()
        var t = 0
        s.runUntilStop { t++; if (t <= 8) { position += 300; buffered += 300 } }
        assertEquals(8 + 15, s.secondsTo(StallAction.AUTO_RETRY))
    }

    // 3
    @Test
    fun slowButSteadyProgressNeverRetriesOrOffers() {
        val s = sim()
        assertEquals(StallAction.WAIT, s.runUntilStop(limit = 300) { buffered += 300 })
        assertEquals(0, s.count(StallAction.AUTO_RETRY))
    }

    @Test
    fun aCrawlCountsOnceItAddsUpToAQuarterSecond() {
        // 0.1 s of buffer per second: each step is below the threshold, but they add up to
        // 0.25 s within three ticks, so the loader is alive and nothing is interrupted.
        val s = sim()
        assertEquals(StallAction.WAIT, s.runUntilStop(limit = 120) { buffered += 100 })
        assertEquals(0, s.count(StallAction.AUTO_RETRY))
    }

    @Test
    fun longSteadyPlaybackIsNotMistakenForASeek() {
        val s = sim()
        assertEquals(StallAction.WAIT, s.runUntilStop(limit = 120) { position += 1_000; buffered += 1_000 })
    }

    // 4
    @Test
    fun progressAfterTheRetryIsARecoveryAndNothingIsOffered() {
        val s = sim()
        repeat(15) { s.tick() }
        assertEquals(StallAction.AUTO_RETRY, s.actions.last().second)
        // The re-prepared loader delivers data within its window.
        repeat(4) { assertEquals(StallAction.WAIT, s.tick()) }
        assertEquals(StallAction.WAIT, s.tick { buffered += 2_000 })
        assertEquals(0, s.count(StallAction.OFFER_RECOVERY))
    }

    // 5: and the owner's rule: no Retry / Back the instant the retry starts.
    @Test
    fun failedRetryGetsItsOwnFullWindowBeforeTheOffer() {
        val s = sim()
        repeat(15) { s.tick() }
        repeat(14) { assertEquals(StallAction.WAIT, s.tick()) }
        assertEquals(StallAction.OFFER_RECOVERY, s.tick())
    }

    @Test
    fun theRetryWindowCountsFromTheRetryEvenAfterALongOriginalStall() {
        val s = sim()
        repeat(15) { s.tick() }
        // The original stall is now well past 15 s; the next tick must still be WAIT.
        assertEquals(StallAction.WAIT, s.tick())
    }

    // 6
    @Test
    fun pauseRestartsTheClock() {
        val s = sim()
        repeat(5) { s.tick() }
        s.intent = false
        assertEquals(StallAction.RESTART, s.tick())
    }

    @Test
    fun pauseDuringTheRetryWindowRestartsTheClock() {
        val s = sim()
        repeat(17) { s.tick() }
        s.intent = false
        assertEquals(StallAction.RESTART, s.tick())
    }

    @Test
    fun seekBackOrForwardRestartsTheClock() {
        val back = sim()
        repeat(3) { back.tick() }
        assertEquals(StallAction.RESTART, back.tick { position -= 30_000 })
        val forward = sim()
        repeat(3) { forward.tick() }
        assertEquals(StallAction.RESTART, forward.tick { position += 60_000 })
    }

    @Test
    fun closingOrANewFilmStartsFromAFreshPolicy() {
        // The screen keys the policy on the film (remember(videoPath)) and the effect on the
        // film, so closing drops the instance and a new film gets its own retry.
        val first = sim()
        repeat(15) { first.tick() }
        val next = sim()
        assertEquals(15, next.runUntilStop().let { next.secondsTo(StallAction.AUTO_RETRY) })
    }

    // 7
    @Test
    fun theSameSpotNeverGetsASecondAutomaticRetry() {
        val s = sim()
        repeat(15) { s.tick() }
        repeat(2) { s.tick { buffered += 1_000; position += 1_000 } } // recovers and plays a little
        s.now += 60_000 // later the film stalls again within 3 s of the retried spot
        s.begin()
        assertEquals(StallAction.OFFER_RECOVERY, s.runUntilStop())
        assertEquals(1, s.count(StallAction.AUTO_RETRY))
    }

    @Test
    fun aDifferentSpotInTheSameFilmGetsItsOwnRetry() {
        val s = sim()
        repeat(15) { s.tick() }
        s.position = start + 600_000
        s.buffered = s.position + 500
        s.now += 60_000
        s.begin()
        repeat(15) { s.tick() }
        assertEquals(2, s.count(StallAction.AUTO_RETRY))
    }

    // 8
    @Test
    fun aReplacedPlayerOwnerCancels() {
        val s = sim()
        repeat(10) { s.tick() }
        s.owner = false
        assertEquals(StallAction.CANCEL, s.tick())
    }

    @Test
    fun ownerReplacedDuringTheRetryWindowCancelsWithoutAnOffer() {
        val s = sim()
        repeat(18) { s.tick() }
        s.owner = false
        assertEquals(StallAction.CANCEL, s.runUntilStop())
        assertEquals(0, s.count(StallAction.OFFER_RECOVERY))
    }

    @Test
    fun ownerRuleMatchesTheSessionSlotCheck() {
        val local = Any()
        assertTrue(ownsPlayerSlot(local, local))
        assertTrue(!ownsPlayerSlot(Any(), local))
    }

    // 9
    @Test
    fun remotePlaybackNeverTriggersLocalRecovery() {
        val s = sim()
        s.remote = true
        assertEquals(StallAction.RESTART, s.tick())
        assertEquals(0, s.count(StallAction.AUTO_RETRY))
    }

    @Test
    fun handoverToRemoteDuringTheRetryWindowRestartsTheClock() {
        val s = sim()
        repeat(16) { s.tick() }
        s.remote = true
        assertEquals(StallAction.RESTART, s.tick())
    }

    // 10
    @Test
    fun aPermanentFreezeEndsInAtMostOneRetryAndOneOffer() {
        val s = sim()
        val result = s.runUntilStop(limit = 3_600)
        assertEquals(StallAction.OFFER_RECOVERY, result)
        assertEquals(1, s.count(StallAction.AUTO_RETRY))
        assertTrue(s.actions.size <= 30)
    }

    @Test
    fun bufferingThatFlapsAtTheRetriedSpotStaysBounded() {
        // The re-prepared player keeps flipping between buffering episodes without progress.
        val s = sim()
        repeat(15) { s.tick() }
        var offered = false
        for (i in 1..60) {
            if (i % 3 == 0) s.begin()
            if (s.tick() == StallAction.OFFER_RECOVERY) { offered = true; break }
        }
        assertTrue(offered)
        assertEquals(1, s.count(StallAction.AUTO_RETRY))
        assertTrue(s.actions.size <= 30)
    }

    // B13-01: the watch must outlive a pause or a seek inside one long buffering state.
    @Test
    fun aStallAfterASeekOrPauseIsStillCaught() {
        val seek = sim()
        repeat(5) { seek.tick() }
        assertEquals(StallAction.RESTART, seek.tick { position += 40_000; buffered = position })
        assertEquals("seek", seek.policy.restartReason)
        repeat(14) { assertEquals(StallAction.WAIT, seek.tick()) }
        assertEquals(StallAction.AUTO_RETRY, seek.tick())

        val pause = sim()
        pause.intent = false
        repeat(100) { assertEquals(StallAction.RESTART, pause.tick()) }
        pause.intent = true
        repeat(14) { assertEquals(StallAction.WAIT, pause.tick()) }
        assertEquals(StallAction.AUTO_RETRY, pause.tick())
    }

    /** The screen's own wiring: b12 passed `transport != null`, which is true for local playback. */
    @Test
    fun localPlaybackIsNotReportedAsRemote() {
        val source = java.io.File("src/main/java/com/sole/cinevault/PlayerTimelineEffects.kt").readText()
        assertTrue("receiverTransport()?.remote == true" in source)
        assertTrue("receiverTransport() != null" !in source)
    }
}
