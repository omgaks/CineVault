package com.sole.cinevault.picture.visual

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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
        assertEquals(7, runBoundedNative(scope, 1_000L, AtomicBoolean(false)) { 7 })
    }

    @Test fun decoderFailureBecomesNullWithoutAbandoning() = runBlocking {
        val abandoned = AtomicBoolean(false)
        assertNull(runBoundedNative<Int>(scope, 1_000L, abandoned) { throw IllegalStateException("decoder") })
        assertFalse(abandoned.get())
    }

    @Test fun stuckCallIsAbandonedAndCleanupRunsOnlyAfterIt() = runBlocking {
        val abandoned = AtomicBoolean(false)
        val gate = CountDownLatch(1)
        val stuckFinished = AtomicBoolean(false)
        val result = runBoundedNative(scope, 50L, abandoned) { gate.await(); stuckFinished.set(true); 1 }
        assertNull(result)
        assertTrue(abandoned.get())
        // Nothing more is queued for an abandoned resource.
        assertNull(runBoundedNative(scope, 1_000L, abandoned) { 2 })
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
            runBoundedNative(scope, 10_000L, AtomicBoolean(false)) { gate.await(); 1 }
            completedNormally = true
        }
        delay(50L)
        caller.cancel()
        caller.join()
        assertTrue(caller.isCancelled)
        assertFalse(completedNormally)
        gate.countDown()
    }
}
