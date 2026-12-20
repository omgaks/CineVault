package com.sole.cinevault.picture

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureEyeCopyGateTest {
    private fun hevc(codecs: String? = "hvc1.2.4.L120.B0", colorInfo: ColorInfo? = null): Format =
        Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H265).setCodecs(codecs)
            .setColorInfo(colorInfo).build()

    @Test fun `untagged 10-bit x265 may use the eye copy but not enhancement`() {
        val format = hevc()
        // Enhancement keeps its strict rule.
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH, PictureHdrRouting.decide(format).route)
        // The colour-neutral eye copy no longer blacks it out.
        assertTrue(PictureHdrRouting.eyeCopySafe(format))
    }

    @Test fun `verified SDR is always eye-copy safe`() {
        assertTrue(PictureHdrRouting.eyeCopySafe(
            hevc(colorInfo = ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_SDR).build())))
    }

    @Test fun `PQ and HLG stay protected`() {
        assertFalse(PictureHdrRouting.eyeCopySafe(
            hevc(colorInfo = ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_ST2084).build())))
        assertFalse(PictureHdrRouting.eyeCopySafe(
            hevc(colorInfo = ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_HLG).build())))
    }

    @Test fun `HDR mastering metadata or BT2020 without a transfer stays protected`() {
        assertFalse(PictureHdrRouting.eyeCopySafe(
            hevc(colorInfo = ColorInfo.Builder().setHdrStaticInfo(ByteArray(25)).build())))
        assertFalse(PictureHdrRouting.eyeCopySafe(
            hevc(colorInfo = ColorInfo.Builder().setColorSpace(C.COLOR_SPACE_BT2020).build())))
    }

    @Test fun `Dolby Vision stays protected`() {
        assertFalse(PictureHdrRouting.eyeCopySafe(
            Format.Builder().setSampleMimeType(MimeTypes.VIDEO_DOLBY_VISION).build()))
        assertFalse(PictureHdrRouting.eyeCopySafe(hevc(codecs = "dvh1.08.06")))
    }
}
