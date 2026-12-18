package com.sole.cinevault

import com.sole.cinevault.casting.CastPlaybackCoordinator.Phase
import com.sole.cinevault.casting.CastSessionOwner
import com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus
import com.sole.cinevault.network.*
import com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus as Status
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ReceiverOrchestrationTest {
    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val cast = CastSessionOwner({ error("Unexpected Android binding") }, {}, scope())
    private val poll = Channel<Unit>(Channel.UNLIMITED)
    private var now = 0L
    private val dlna = DlnaForegroundOwner({ error("Unexpected binding") }, scope(), {}, { now }) { poll.receive() }
    private val tv = FakeRenderer()
    private val transport = ReceiverTransport({ error("Local decoder touched") }, cast, dlna) { emptyList() }
    private val one = CastSessionOwner.MovieIdentity("1", "first", "/first")
    private val two = CastSessionOwner.MovieIdentity("2", "second", "/second")
    private val paused = CastSessionOwner.ReceiverState(ReceiverStatus.PAUSED, 42000L, 90000L, null, null)

    @After fun release() {
        dlna.close()
        cast.close()
        poll.close()
    }

    @Test fun bindingTimeoutRejectsDelayedServiceAndItsFailureAfterReplacement() {
        val clock = CompletableDeferred<Unit>()
        lateinit var connected: (String) -> Unit
        lateinit var failed: () -> Unit
        val initial = cast.sessionRevision
        cast.awaitBinding<String>(initial, { clock.await() }, { ready, failure ->
            connected = ready
            failed = failure
        }) { fail("Expired service claimed playback") }
        clock.complete(Unit)
        assertEquals(CastSessionOwner.Phase.FAILED, cast.state.value)
        cast.acceptInitialPhase(cast.sessionRevision, two, Phase.PAUSED)
        connected("late")
        failed()
        assertEquals(two, cast.activeMovie.value)
    }

    @Test fun readyIsConsumedOnceAndBindingDeathPreservesCheckpoint() {
        val ticket = cast.sessionRevision
        val clock = CompletableDeferred<Unit>()
        var loads = 0
        lateinit var died: () -> Unit
        cast.awaitBinding<Int>(ticket, { clock.await() }, { ready, fail ->
            died = fail
            ready(1)
            ready(2)
        }) { loads++ }
        assertEquals(1, loads)
        clock.complete(Unit)
        cast.acceptInitialPhase(ticket, one, Phase.PAUSED)
        cast.acceptSample(ticket, one, paused, false)
        died()
        died()
        assertEquals(42000L, cast.recoveryCheckpoint.value?.positionMs)
        assertFalse(transport.remote)
    }

    @Test fun briefRecoveryResetsLossTimerEvenBetweenTwoWatchdogTicks() {
        val ticket = cast.sessionRevision
        cast.acceptInitialPhase(ticket, one, Phase.PLAYING)
        assertFalse(cast.expireMissingMedia(ticket, 0))
        cast.acceptSample(ticket, one, paused, false)
        cast.acceptSample(ticket, one, null, false)
        assertFalse(cast.expireMissingMedia(ticket, 31000))
        assertTrue(cast.expireMissingMedia(ticket, 61000))
    }

    @Test fun closeWhileBindingInvalidatesBothCallbacks() {
        lateinit var connected: (Int) -> Unit
        lateinit var failed: () -> Unit
        cast.awaitBinding<Int>(cast.sessionRevision, connect = { ready, failure ->
            connected = ready
            failed = failure
        }) { fail("Closed service accepted") }
        cast.close()
        connected(1)
        failed()
        assertEquals(CastSessionOwner.Phase.IDLE, cast.state.value)
    }

    @Test fun connectionAndLoadingCannotClaimPlayback() {
        val ticket = cast.sessionRevision
        for (phase in listOf(Phase.LOADING, Phase.CONFIRMING, Phase.FAILED)) {
            cast.acceptInitialPhase(ticket, one, phase)
            assertFalse(transport.dispatch({ fail() }, { fail() }))
        }
        cast.acceptInitialPhase(ticket, one, Phase.PLAYING)
        assertNull(cast.activeMovie.value)
        assertEquals(CastSessionOwner.Phase.FAILED, cast.state.value)
    }

    @Test fun switchedReceiverIgnoresLateCompletionAndDuplicateConfirmation() {
        val old = cast.sessionRevision
        cast.acceptInitialPhase(old, one, Phase.PLAYING)
        cast.acceptInitialPhase(old, two, Phase.PAUSED)
        assertEquals(one, cast.activeMovie.value)
        cast.stop()
        val ticket = cast.sessionRevision
        cast.acceptInitialPhase(ticket, two, Phase.PAUSED)
        cast.acceptSample(ticket, two, paused, false)
        cast.acceptSample(old, one, paused.copy(status = ReceiverStatus.IDLE), true)
        cast.acceptSample(ticket, one, paused.copy(status = ReceiverStatus.PLAYING), false)
        assertNull(cast.finishedMovie.value)
        assertFalse(transport.playing)
        assertEquals(42000L, transport.positionMs)
        assertEquals(90000L, transport.durationMs)
        cast.stop(CastSessionOwner.Phase.DISCONNECTED)
        assertEquals(CastSessionOwner.RecoveryCheckpoint(two, 42000L, false), cast.recoveryCheckpoint.value)
    }

    @Test fun missingReceiverMediaHasBoundedGraceAndKeepsLastConfirmedPosition() {
        val ticket = cast.sessionRevision
        cast.acceptInitialPhase(ticket, one, Phase.PLAYING)
        assertFalse(cast.expireMissingMedia(ticket, 0))
        cast.acceptSample(ticket, one, paused.copy(status = ReceiverStatus.PLAYING), false)
        assertFalse(cast.expireMissingMedia(ticket, 30000))
        cast.acceptSample(ticket, one, null, false)
        assertFalse(cast.expireMissingMedia(ticket, 31000))
        assertFalse(cast.expireMissingMedia(ticket, 60999))
        assertTrue(cast.expireMissingMedia(ticket, 61000))
        assertFalse(cast.expireMissingMedia(ticket, 62000))
        assertTrue(cast.recoveryCheckpoint.value!!.wasPlaying)
        assertFalse(transport.remote)
    }

    @Test fun onlyFinishedClearsRecoveryAndDuplicateIdleDoesNotCreateProgress() {
        val ticket = cast.sessionRevision
        cast.acceptInitialPhase(ticket, one, Phase.PLAYING)
        cast.acceptSample(ticket, one, paused, false)
        val idle = paused.copy(status = ReceiverStatus.IDLE)
        cast.acceptSample(ticket, one, idle, false)
        assertNull(cast.finishedMovie.value)
        repeat(2) { cast.acceptSample(ticket, one, idle, true) }
        assertEquals(one, cast.finishedMovie.value)
        cast.acceptSample(ticket, one, paused, false)
        cast.stop(CastSessionOwner.Phase.DISCONNECTED)
        assertNull(cast.recoveryCheckpoint.value)
    }

    @Test fun displayChurnAndConflictCannotLeakCommandsToLocalPlayback() {
        cast.acceptInitialPhase(cast.sessionRevision, one, Phase.PLAYING)
        val lease = DestinationLease()
        val original = lease.bind(transport.destination, one.path)
        var commands = 0
        repeat(5) {
            val window = com.sole.cinevault.glasses.display.PresentationLifetime()
            assertTrue(window.canStart(false))
            for ((connected, tablet) in listOf(false to false, true to false, true to true, false to false, true to false)) {
                val navigation = com.sole.cinevault.glasses.TabletNavigation(true, connected, tablet)
                assertEquals(connected && tablet, navigation.offerPadReturn)
                if (!connected) window.beginDismiss()
                assertEquals(original, lease.bind(transport.destination, one.path))
                assertTrue(transport.dispatch({ commands++ }, { fail() }))
            }
            assertFalse(window.beginDismiss())
            assertFalse(window.canStart(false))
            assertFalse(window.canStop(true))
        }
        assertEquals(25, commands)
        assertTrue(start())
        assertEquals(PlaybackDestination.CONFLICT, transport.destination)
        assertTrue(transport.dispatch({ fail() }, { fail() }))
        cast.stop()
        lease.bind(transport.destination, one.path)
        assertFalse(lease.accepts(original, one.path))
        assertTrue(transport.playing)
    }

    private fun start(play: Boolean = true, confirmed: Boolean = true) =
        dlna.handover(15000L, play, { tv }, { confirmed })

    @Test fun pausedHandoverAndConfirmedReturn() {
        assertTrue(start(false))
        assertFalse(start())
        assertFalse(transport.playing)
        assertEquals(15000L, transport.positionMs)
        assertEquals(60000L, transport.durationMs)
        assertTrue(transport.seek(30000))
        assertEquals(30000L, transport.positionMs)
        assertTrue(transport.skip(-50000))
        assertEquals(0L, transport.positionMs)
        assertTrue(transport.mute(true))
        assertTrue(tv.muted)
        var returned = false
        dlna.returnToDevice { returned = it }
        assertTrue(returned)
        assertFalse(transport.remote)
        assertEquals(1, tv.stops)
        assertFalse(mayResumeAfterStop(returned, false, 0, true))
    }

    @Test fun deniedConfirmationAndFailedAlignmentReleaseRenderer() {
        start(confirmed = false)
        assertFalse(transport.remote)
        tv.seekable = false
        start()
        assertEquals(DlnaSessionOwner.Phase.FAILED, dlna.phase.value)
        assertEquals(2, tv.stops)
        assertFalse(transport.play())
    }

    @Test fun cancellationWhileConfirmingPreventsDelayedTakeover() {
        val gate = CompletableDeferred<Boolean>()
        dlna.handover(0, true, { tv }, { gate.await() })
        assertFalse(transport.remote)
        dlna.stop()
        gate.complete(true)
        assertFalse(transport.remote)
        assertEquals(1, tv.stops)
        assertEquals(DlnaSessionOwner.Phase.IDLE, dlna.phase.value)
    }

    @Test fun seekThenNetworkLossPreservesConfirmedSampleDuringGrace() {
        start()
        transport.seek(38000L)
        tv.status = Status.UNKNOWN
        poll.trySend(Unit)
        now = 29999L
        poll.trySend(Unit)
        assertEquals(38000L, transport.positionMs)
        assertTrue(transport.remote)
        now++
        poll.trySend(Unit)
        assertFalse(transport.remote)
        assertEquals(DlnaSessionOwner.Phase.FAILED, dlna.phase.value)
        assertEquals(1, tv.stops)
    }

    @Test fun stoppedIsNotCompletionAndUnconfirmedStopCannotResume() {
        start()
        assertTrue(transport.pause())
        poll.trySend(Unit)
        assertFalse(transport.playing)
        assertTrue(transport.play())
        tv.status = Status.STOPPED
        poll.trySend(Unit)
        assertFalse(transport.playing)
        assertEquals(15000L, transport.positionMs)
        tv.stopAccepted = false
        var result: Boolean? = null
        dlna.returnToDevice { result = it }
        assertEquals(false, result)
        assertFalse(mayResumeAfterStop(result == true, true, 15000, true))
    }

    @Test fun stopTimeoutDoesNotReturnLocallyOrAcceptLateSuccess() {
        cast.acceptInitialPhase(0, one, Phase.PAUSED)
        cast.acceptSample(0, one, paused, false)
        val clock = CompletableDeferred<Unit>()
        val results = mutableListOf<CastSessionOwner.ReceiverState?>()
        lateinit var reply: (Boolean) -> Unit
        cast.requestReturn({ results += it }, { clock.await() }) { reply = it }
        clock.complete(Unit)
        reply(true)
        assertEquals(1, results.size)
        assertNull(results.single())
        assertTrue(transport.remote)
        cast.requestReturn({ results += it }) { it(false) }
        assertTrue(transport.remote)
        cast.requestReturn({ results += it }) { it(true); it(true) }
        assertEquals(3, results.size)
        assertEquals(paused, results.last())
        assertFalse(transport.remote)
    }

    @Test fun stopFromOldReceiverCannotRestoreOverNewSession() {
        cast.acceptInitialPhase(0, one, Phase.PLAYING)
        cast.acceptSample(0, one, paused, false)
        lateinit var reply: (Boolean) -> Unit
        cast.requestReturn({ fail("stale return") }) { reply = it }
        cast.stop(CastSessionOwner.Phase.DISCONNECTED)
        cast.acceptInitialPhase(cast.sessionRevision, two, Phase.PLAYING)
        reply(true)
        assertEquals(two, cast.activeMovie.value)
    }

    @Test fun receiverErrorReturnsPausedAtLastGoodSampleButFinishedResets() {
        for (finished in listOf(false, true)) {
            val revision = cast.sessionRevision
            cast.acceptInitialPhase(revision, one, Phase.PLAYING)
            cast.acceptSample(revision, one, paused.copy(status = ReceiverStatus.PLAYING), false)
            cast.acceptSample(revision, one, paused.copy(status = ReceiverStatus.IDLE, positionMs = 0), finished)
            var result: CastSessionOwner.ReceiverState? = null
            cast.requestReturn({ result = it }) { it(true) }
            assertEquals(if (finished) 0L else 42000L, result!!.positionMs)
            assertEquals(ReceiverStatus.PAUSED, result!!.status)
        }
    }

    @Test fun cancelledAudioAndSeekCannotPublishAfterReplacement() {
        for (command in 0..2) {
            val old = FakeRenderer()
            assertTrue(dlna.handover(0, true, { old }, { true }))
            val gate = CompletableDeferred<Unit>()
            old.beforeWrite = { withContext(NonCancellable) { gate.await() } }
            var calls = 0
            val callback: (Boolean) -> Unit = { calls++ }
            assertTrue(when (command) {
                0 -> dlna.setVolume(75, callback)
                1 -> dlna.setMute(true, callback)
                else -> dlna.seek(40000, callback)
            })
            assertFalse(dlna.play(callback))
            dlna.stop()
            assertFalse(start())
            gate.complete(Unit)
            assertTrue(start())
            assertEquals(0, calls)
            assertEquals(15000L, transport.positionMs)
            dlna.stop()
        }
    }

    @Test fun failedSeekDoesNotReplaceLastSampleOrBlockRetry() {
        assertTrue(start())
        tv.beforeWrite = { throw java.io.IOException() }
        val replies = mutableListOf<Boolean>()
        assertTrue(dlna.seek(33000) { replies.add(it) })
        assertEquals(15000L, transport.positionMs)
        tv.beforeWrite = {}
        assertTrue(dlna.seek(32000) { replies.add(it) })
        assertEquals(listOf(false, true), replies)
        assertEquals(32000L, transport.positionMs)
    }

    private class FakeRenderer : RendererControl {
        var status = Status.PLAYING
        var position = 0L
        var muted = false
        var beforeWrite: suspend () -> Unit = {}
        var seekable = true
        var stops = 0
        var stopAccepted = true
        override suspend fun receiverStatus() = status
        override suspend fun receiverPosition() = DlnaPlaybackSession.ReceiverPosition(position, 60000)
        override suspend fun receiverAudio() = DlnaPlaybackSession.ReceiverAudio(25, muted)
        override suspend fun setMute(muted: Boolean): Boolean { beforeWrite(); this.muted = muted; return true }
        override suspend fun setVolume(volume: Int): Boolean { beforeWrite(); return false }
        override suspend fun play(): Boolean { status = Status.PLAYING; return true }
        override suspend fun pause(): Boolean { status = Status.PAUSED; return true }
        override suspend fun seek(positionMs: Long): Boolean {
            beforeWrite()
            if (seekable) position = positionMs
            return seekable
        }
        override suspend fun stop(confirm: Boolean): Boolean { stops++; return stopAccepted }
    }
}
