package com.sole.cinevault.audiofx

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** B12-07: b11 trace line 1544, main thread blocked 2 s in MediaExtractor.seekTo. */
class LoudnessAnalysisGateTest {
    private val ioPool = Executors.newFixedThreadPool(2) { Thread(it, "fake-io") }
    private val io = ioPool.asCoroutineDispatcher()
    private val compute = Executors.newSingleThreadExecutor { Thread(it, "fake-compute") }.asCoroutineDispatcher()

    @After fun tearDown() { io.close(); compute.close() }

    @Test
    fun extractionAndMeasurementNeverRunOnTheCallerThread() = runBlocking {
        val caller = Thread.currentThread()
        var extractThread: Thread? = null
        var measureThread: Thread? = null
        var applyThread: Thread? = null
        val outcome = runLoudnessAnalysis(io, compute,
            extract = { extractThread = Thread.currentThread(); floatArrayOf(0.1f) },
            measure = { measureThread = Thread.currentThread(); -18.0 },
            stillCurrent = { true },
            apply = { applyThread = Thread.currentThread() })
        assertEquals(LoudnessOutcome.APPLIED, outcome)
        assertNotEquals(caller, extractThread)
        assertNotEquals(caller, measureThread)
        assertEquals(caller, applyThread) // gain and player calls stay on the caller (main)
    }

    @Test
    fun aBlockingExtractorDoesNotBlockTheCaller() = runBlocking {
        val release = CountDownLatch(1)
        val job = async {
            runLoudnessAnalysis(io, compute,
                extract = { release.await(5, TimeUnit.SECONDS); floatArrayOf(0f) },
                measure = { -20.0 }, stillCurrent = { true }, apply = {})
        }
        // The caller keeps running while the "native" call is stuck.
        var ticks = 0
        repeat(5) { kotlinx.coroutines.delay(10); ticks++ }
        assertEquals(5, ticks)
        release.countDown()
        assertEquals(LoudnessOutcome.APPLIED, withTimeout(5_000) { job.await() })
    }

    @Test
    fun aReplacedRequestNeverAppliesGainToTheNewPlayer() = runBlocking {
        val gate = LoudnessAnalysisGate()
        val oldPlayer = Any()
        val newPlayer = Any()
        val old = gate.begin("a.mkv", oldPlayer)!!
        var owner: Any = oldPlayer
        var applied = 0
        val running = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val job = async {
            runLoudnessAnalysis(io, compute,
                extract = { running.complete(Unit); release.await(5, TimeUnit.SECONDS); floatArrayOf(0f) },
                measure = { -30.0 },
                stillCurrent = { gate.isCurrent(old, "a.mkv", owner) },
                apply = { applied++ })
        }
        running.await()
        // The player is replaced while the old extraction is still inside native code.
        gate.invalidate()
        owner = newPlayer
        val fresh = gate.begin("a.mkv", newPlayer)
        assertNotNull(fresh)
        release.countDown()
        assertEquals(LoudnessOutcome.STALE, job.await())
        assertEquals(0, applied)
        assertFalse(gate.finish(old))
        assertTrue(gate.finish(fresh!!))
    }

    @Test
    fun aFileChangeMakesTheOldResultStale() {
        val gate = LoudnessAnalysisGate()
        val player = Any()
        val ticket = gate.begin("first.mkv", player)!!
        assertTrue(gate.isCurrent(ticket, "first.mkv", player))
        assertFalse(gate.isCurrent(ticket, "second.mkv", player))
    }

    @Test
    fun theSameFileAndPlayerDoNotStartASecondRequest() {
        val gate = LoudnessAnalysisGate()
        val player = Any()
        assertNotNull(gate.begin("a.mkv", player))
        assertNull(gate.begin("a.mkv", player))
        assertNotNull(gate.begin("b.mkv", player)) // a different file supersedes it
    }

    @Test
    fun fastTogglesLeaveAtMostOneCurrentRequest() {
        val gate = LoudnessAnalysisGate()
        val player = Any()
        val tickets = (1..20).map { i -> gate.invalidate(); gate.begin("f$i.mkv", player)!! }
        assertEquals(1, tickets.count { gate.isCurrent(it, it.path, player) })
        assertTrue(gate.running)
    }

    @Test
    fun noAudioAndFailuresApplyNothing() = runBlocking {
        var applied = 0
        assertEquals(LoudnessOutcome.NO_AUDIO, runLoudnessAnalysis<FloatArray, Double>(io, compute,
            extract = { null }, measure = { -20.0 }, stillCurrent = { true }, apply = { applied++ }))
        assertEquals(LoudnessOutcome.FAILED, runLoudnessAnalysis<FloatArray, Double>(io, compute,
            extract = { throw java.io.IOException("unreadable") }, measure = { -20.0 },
            stillCurrent = { true }, apply = { applied++ }))
        assertEquals(LoudnessOutcome.NOT_MEASURABLE, runLoudnessAnalysis(io, compute,
            extract = { floatArrayOf(0f) }, measure = { null }, stillCurrent = { true }, apply = { _: Double -> applied++ }))
        assertEquals(0, applied)
    }

    @Test
    fun cancellationIsNotReportedAsAFailure() = runBlocking {
        val job = async {
            runLoudnessAnalysis(io, compute,
                extract = { kotlinx.coroutines.delay(10_000); floatArrayOf(0f) },
                measure = { -20.0 }, stillCurrent = { true }, apply = {})
        }
        kotlinx.coroutines.delay(50)
        job.cancel()
        assertTrue(runCatching { job.await() }.exceptionOrNull() is kotlinx.coroutines.CancellationException)
    }
}
