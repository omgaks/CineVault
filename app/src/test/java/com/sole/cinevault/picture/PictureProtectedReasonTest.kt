package com.sole.cinevault.picture

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-12: Picture unavailable must say which guard applies; the guard itself is unchanged. */
class PictureProtectedReasonTest {
    private fun hevc(colour: ColorInfo? = null, codecs: String? = null) = Format.Builder()
        .setSampleMimeType(MimeTypes.VIDEO_H265).setCodecs(codecs).setColorInfo(colour)
        .setWidth(1920).setHeight(1080).build()

    @Test
    fun untaggedHevcWithUnknownBitDepthIsStillProtectedButNamedAsUnknown() {
        // b11 trace: "codec=HEVC bits=null hdr=false" on owner films.
        val format = hevc()
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH, PictureHdrRouting.decide(format).route)
        assertTrue(protectedPlaybackReason(format).startsWith("Colour format not identified"))
        assertEquals("unavailable reason=unknown-colour", availabilityTraceLabel(protectedPlaybackReason(format)))
    }

    @Test
    fun realHdrIsNamedHdr() {
        val pq = ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_ST2084)
            .setColorSpace(C.COLOR_SPACE_BT2020).setColorRange(C.COLOR_RANGE_LIMITED).build()
        assertTrue(protectedPlaybackReason(hevc(pq)).startsWith("HDR source"))
        val dv = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_DOLBY_VISION).build()
        assertTrue(protectedPlaybackReason(dv).startsWith("HDR source"))
    }

    @Test
    fun knownEightBitHevcIsNotBlocked() {
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(hevc(codecs = "hvc1.1.6.L120.90")).route)
    }

    @Test
    fun traceLabelsUseFixedWordsOnly() {
        assertEquals("available", availabilityTraceLabel(null))
        assertEquals("unavailable reason=resolution", availabilityTraceLabel("Enhancement unavailable at this resolution"))
        assertEquals("unavailable reason=locked", availabilityTraceLabel("Some other reason"))
    }
}
