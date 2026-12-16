package com.sole.cinevault.casting

import com.sole.cinevault.glasses.stereo.StereoPlaybackMode
import com.sole.cinevault.glasses.stereo.TechnicalMedia
import org.junit.Assert.*
import org.junit.Test

class ReceiverCompatibilityTest {
    private val movie = TechnicalMedia(3840, 2160, 1f, "video/hevc", 6,
        StereoPlaybackMode.SIDE_BY_SIDE, "private-title.mkv")

    @Test fun protectedOrInaccessibleFilesFailClosed() {
        assertFalse(receiverCompatibility(movie, true, true, null, null, null, null).eligible)
        assertFalse(receiverCompatibility(movie, false, false, null, null, null, null).eligible)
        assertFalse(receiverCompatibility(movie.copy(name = "x.abc"), true, false, null, null, null, null).eligible)
    }

    @Test fun technicalEvidenceDoesNotClaimReceiverSupportOrExposeTitle() {
        val result = receiverCompatibility(movie, true, false, "audio/ac3","text/vtt","hvc1",10)
        assertTrue(result.eligible)
        listOf("10-bit","PQ","3840×2160","SBS","ac3","vtt","depend").forEach {
            assertTrue(result.message, it in result.message)
        }
        assertFalse(result.message.contains("private-title"))
    }
}
