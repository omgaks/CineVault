package com.sole.cinevault.network

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class RenderingControlTest {
    private class Fake : RenderingControl {
        var level = 20
        var silent = false
        var calls = 0
        var writes = 0
        var accept = true
        var apply = true
        var pause: suspend (Int) -> Unit = {}
        override suspend fun volume(): Int { pause(++calls); return level }
        override suspend fun muted(): Boolean { pause(++calls); return silent }
        private suspend fun write(change: () -> Unit): DlnaCommandResult {
            writes++
            pause(++calls)
            if (apply) change()
            return if (accept) DlnaCommandResult.ACCEPTED else DlnaCommandResult.UNREACHABLE
        }
        override suspend fun setVolume(volume: Int) = write { level = volume }
        override suspend fun setMute(muted: Boolean) = write { silent = muted }
    }

    @Test fun replacementOrCancellationAtEveryBoundary() = runBlocking {
        for (toggle in listOf(false, true)) for (boundary in 1..4) for (cancel in listOf(false, true)) {
            val tv = Fake()
            val gate = CompletableDeferred<Unit>()
            var current = true
            tv.pause = { if (it == boundary) withContext(NonCancellable) { gate.await() } }
            val result = async(start = CoroutineStart.UNDISPATCHED) {
                tv.readChangeVerify(if (toggle) 0 else 5, toggle, false) { current }
            }
            if (cancel) result.cancel() else current = false
            gate.complete(Unit)
            result.join()
            if (cancel) assertTrue(result.isCancelled) else assertNull(result.await())
            assertEquals(boundary, tv.calls)
            assertEquals(if (boundary < 3) 0 else 1, tv.writes)
        }
    }

    @Test fun bothAcknowledgementAndFreshValueRequired() = runBlocking {
        for (toggle in listOf(false, true)) for (ack in listOf(false, true)) for (apply in listOf(false, true)) {
            val tv = Fake()
            tv.apply = apply
            tv.accept = ack
            val result = tv.readChangeVerify(if (toggle) 0 else 5, toggle, false) { true }
            assertEquals(ack && apply, result?.confirmed)
            assertEquals(1, tv.writes)
            val recovered = tv.readChangeVerify(0, false, null) { true }
            assertEquals(tv.level, recovered?.volume)
            assertEquals(tv.silent, recovered?.muted)
            assertEquals(1, tv.writes)
        }
    }

    @Test fun staleMuteAndMixedCommandCannotWrite() = runBlocking {
        val tv = Fake()
        assertFalse(tv.readChangeVerify(0, true, true) { true }!!.confirmed)
        assertNull(tv.readChangeVerify(5, true, false) { true })
        assertEquals(0, tv.writes)
    }
}
