package com.sole.cinevault.picture.visual

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A blocking stand-in for a native frame call that will not respond to cancellation. */
class BoundedNativeCallTest {
    private val executor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())

    @After fun close() { executor.shutdownNow() }

    @Test fun normalCallReturnsItsResult() = runBlocking {
        assertEquals(7, runBoundedNative(scope, 1_000L, AtomicBoolean(false), AtomicInteger()) { 7 })
    }

    @Test fun decoderFailureBecomesNullWithoutAbandoning() = runBlocking {
        val abandoned = AtomicBoolean(false)
        assertNull(runBoundedNative<Int>(scope, 1_000L, abandoned, AtomicInteger()) { throw IllegalStateException("decoder") })
        assertFalse(abandoned.get())
    }

    @Test fun stuckCallIsAbandonedAndCleanupRunsOnlyAfterIt() = runBlocking {
        val abandoned = AtomicBoolean(false)
        val gate = CountDownLatch(1)
        val stuckFinished = AtomicBoolean(false)
        val outstanding = AtomicInteger()
        val result = runBoundedNative(scope, 50L, abandoned, outstanding) { gate.await(); stuckFinished.set(true); 1 }
        assertNull(result)
        assertTrue(abandoned.get())
        // Nothing more is queued for an abandoned resource.
        assertNull(runBoundedNative(scope, 1_000L, abandoned, outstanding) { 2 })
        // Cleanup queued on the same thread waits for the stuck call, so it is never skipped.
        val released = CompletableDeferred<Boolean>()
        scope.launch { released.complete(stuckFinished.get()) }
        gate.countDown()
        assertTrue(withTimeout(2_000L) { released.await() })
    }

    @Test fun callerCancellationPropagatesInsteadOfBeingSwallowed() = runBlocking {
        val gate = CountDownLatch(1)
        var completedNormally = false
        val caller = launch {
            runBoundedNative(scope, 10_000L, AtomicBoolean(false), AtomicInteger()) { gate.await(); 1 }
            completedNormally = true
        }
        delay(50L)
        caller.cancel()
        caller.join()
        assertTrue(caller.isCancelled)
        assertFalse(completedNormally)
        gate.countDown()
    }

    @Test fun busyWorkerRefusesNewWorkSoNothingQueuesBehindAStuckCall() = runBlocking {
        val outstanding = AtomicInteger()
        val gate = CountDownLatch(1)
        // First resource gets stuck and is abandoned; its job still occupies the worker.
        assertNull(runBoundedNative(scope, 50L, AtomicBoolean(false), outstanding) { gate.await(); 1 })
        assertEquals(1, outstanding.get())
        // A new resource (next film) is refused at once: nothing is submitted, nothing runs later.
        val ran = AtomicBoolean(false)
        val next = AtomicBoolean(false)
        repeat(5) { assertNull(runBoundedNative(scope, 1_000L, next, outstanding) { ran.set(true); 2 }) }
        assertTrue(next.get())
        assertEquals("no stale work accumulated", 1, outstanding.get())
        gate.countDown()
        withTimeout(2_000L) { while (outstanding.get() != 0) delay(10L) }
        assertFalse(ran.get())
    }

    @Test fun cancelledCallerRemovesItsQueuedJob() = runBlocking {
        val gate = CountDownLatch(1)
        // Something else holds the worker thread.
        scope.launch { gate.await() }
        val outstanding = AtomicInteger()
        val abandoned = AtomicBoolean(false)
        val ran = AtomicBoolean(false)
        val caller = launch { runBoundedNative(scope, 10_000L, abandoned, outstanding) { ran.set(true); 1 } }
        delay(50L)
        assertEquals(1, outstanding.get())
        caller.cancel()
        caller.join()
        assertTrue(abandoned.get())
        // Until the worker reaches it, the cancelled job still counts, so new work stays refused.
        assertNull(runBoundedNative(scope, 1_000L, AtomicBoolean(false), outstanding) { ran.set(true); 2 })
        gate.countDown()
        // When the worker frees, the cancelled job completes without running its body.
        withTimeout(2_000L) { while (outstanding.get() != 0) delay(10L) }
        assertFalse("a cancelled caller's queued work never runs", ran.get())
    }
}
