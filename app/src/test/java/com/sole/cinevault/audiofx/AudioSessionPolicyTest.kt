package com.sole.cinevault.audiofx

import org.junit.Assert.*
import org.junit.Test

class AudioSessionPolicyTest {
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
