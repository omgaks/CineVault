package com.sole.cinevault.audiofx

import org.junit.Assert.*
import org.junit.Test

class AudioSessionPolicyTest {
    @Test fun partialActivationRollsBackAndRouteChangesCannotReactivate() {
        val guard = EffectGuard()
        val attached = mutableListOf<String>()
        var rollbacks = 0
        guard.initialize({
            attached.add("EQ")
            error("vendor message")
        }) { reason ->
            assertEquals("IllegalStateException", reason)
            attached.clear()
            rollbacks++
        }
        assertTrue(attached.isEmpty())
        guard.initialize({ fail() }) { fail() }
        assertFalse(guard.canAttach(true, 42))
        assertEquals(1, rollbacks)
        guard.reset()
        assertFalse(guard.canAttach(false, 42))
        assertFalse(guard.canAttach(true, 0))
        assertTrue(guard.canAttach(true, 42))
    }

    @Test fun failedWriteReleasesEffectsBeforeOneLocalRetry() {
        val guard = EffectGuard()
        val budget = com.sole.cinevault.SinkRepair()
        var retries = 0
        repeat(4) {
            guard.reject()
            if (budget.claim(true, true, false)) {
                assertFalse(guard.canAttach(true, 9))
                retries++
            }
        }
        assertEquals(1, retries)
    }

    @Test fun neverAttachToGlobalMixOrDuplicateSession() {
        assertEquals(SessionAction.RELEASE, sessionAction(4, 0))
        assertEquals(SessionAction.RELEASE, sessionAction(0, -1))
        assertEquals(SessionAction.KEEP, sessionAction(4, 4))
        assertEquals(SessionAction.BIND, sessionAction(4, 7))
        assertEquals(SessionAction.BIND, sessionAction(0, 4))
    }

    @Test fun attachmentAloneIsNotEvidenceOfProcessing() {
        assertTrue(audioPath(true, 4, 3, false).contains("bypass"))
        assertTrue(audioPath(true, 4, 0, true).contains("No controllable"))
        assertTrue(audioPath(true, 4, 3, true).contains("PCM received"))
    }
}
