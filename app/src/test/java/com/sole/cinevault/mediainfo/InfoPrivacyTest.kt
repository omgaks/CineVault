package com.sole.cinevault.mediainfo

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class InfoPrivacyTest {
    @Test fun hidingDuringSuspendedWritePurgesBeforePublication() = runBlocking {
        val writing = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var visible = true
        var stored = false
        val result = async {
            commitVisibleInfo({ visible }, {
                writing.complete(Unit)
                finish.await()
                stored = true
            }, { stored = false }, { fail("hidden record published") })
        }
        writing.await()
        visible = false
        finish.complete(Unit)
        assertFalse(result.await())
        assertFalse(stored)
        assertFalse(commitVisibleInfo({ false }, { fail() }, { fail() }, { fail() }))
        assertTrue(commitVisibleInfo({ true }, { stored = true }, { fail() }, { assertTrue(stored) }))
    }

    @Test fun cancellationAfterCommitStillPurgesRevokedRow() = runBlocking {
        var visible = true
        var stored = false
        val task = launch(start = CoroutineStart.UNDISPATCHED) {
            commitVisibleInfo({ visible }, {
                stored = true
                awaitCancellation()
            }, {
                yield()
                stored = false
            }, { fail("published after cancellation") })
        }
        assertTrue(stored)
        visible = false
        task.cancelAndJoin()
        assertFalse(stored)
        assertTrue(task.isCancelled)
    }
}
