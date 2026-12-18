package com.sole.cinevault.casting

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiverRemuxTest {
    private val tracks = listOf("video/avc", "audio/mp4a-latm")

    @Test fun preferOriginalAndRequireExactFallback() {
        assertEquals(TransferPlan.DIRECT, transferPlan(true, false, true, true, tracks, Long.MAX_VALUE))
        assertEquals(TransferPlan.COPY_TO_MP4, transferPlan(true, false, false, true, tracks, MAX_COPY_BYTES))
        for (invalid in listOf(tracks + "text/vtt", tracks + "audio/ac3", tracks.drop(1), emptyList())) {
            assertEquals(TransferPlan.UNSUPPORTED, transferPlan(true, false, false, true, invalid, 100))
        }
        assertEquals(TransferPlan.UNSUPPORTED, transferPlan(true, false, false, true, tracks, MAX_COPY_BYTES + 1))
        assertEquals(TransferPlan.UNSUPPORTED, transferPlan(true, false, false, false, tracks, 100))
    }

    @Test fun noRouteOverridesProtectionOrRevocation() {
        for (direct in listOf(false, true)) {
            assertEquals(TransferPlan.UNSUPPORTED, transferPlan(false, false, direct, true, tracks, 100))
            assertEquals(TransferPlan.UNSUPPORTED, transferPlan(true, true, direct, true, tracks, 100))
        }
    }

    @Test fun productionCopyIsClosedUntilAndroidVerification() {
        assertEquals(TransferPlan.UNSUPPORTED, TransferPlan.COPY_TO_MP4.enabledForPlayback())
        assertEquals(TransferPlan.DIRECT, TransferPlan.DIRECT.enabledForPlayback())
    }
}
