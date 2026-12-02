package com.sole.cinevault.picture

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureHdrRoutingTest {
    private fun format(transfer: Int, mime: String = MimeTypes.VIDEO_H264): Format =
        Format.Builder().setSampleMimeType(mime)
            .setColorInfo(ColorInfo.Builder().setColorTransfer(transfer).build()).build()

    @Test fun `SDR video retains enhancement`() {
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(format(C.COLOR_TRANSFER_SDR)).route)
    }

    @Test fun `PQ video bypasses SDR shader`() {
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(format(C.COLOR_TRANSFER_ST2084)).route)
    }

    @Test fun `HLG video bypasses SDR shader`() {
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(format(C.COLOR_TRANSFER_HLG)).route)
    }

    @Test fun `Dolby Vision bypasses even with SDR metadata`() {
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(format(C.COLOR_TRANSFER_SDR, MimeTypes.VIDEO_DOLBY_VISION)).route)
    }

    @Test fun `BT709 AVC without transfer can use SDR enhancement`() {
        val input = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264)
            .setColorInfo(ColorInfo.Builder().setColorSpace(C.COLOR_SPACE_BT709).build()).build()
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(input).route)
    }

    @Test fun `BT709 HEVC without transfer remains protected`() {
        val input = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H265)
            .setColorInfo(ColorInfo.Builder().setColorSpace(C.COLOR_SPACE_BT709).build()).build()
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(input).route)
    }

    @Test fun `missing transfer metadata protects unknown HDR`() {
        val input = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(input).route)
    }

    private fun withCodecs(mime: String, codecs: String): Format =
        Format.Builder().setSampleMimeType(mime).setCodecs(codecs).build()

    @Test fun `untagged 8-bit HEVC Main is treated as SDR`() {
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_H265, "hvc1.1.6.L120.90")).route)
    }

    @Test fun `HEVC Main10 without a tag stays protected`() {
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_H265, "hvc1.2.4.L150.B0")).route)
    }

    @Test fun `container reported 8-bit makes an untagged file SDR`() {
        val input = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H265)
            .setColorInfo(ColorInfo.Builder().setLumaBitdepth(8).setChromaBitdepth(8).build()).build()
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT, PictureHdrRouting.decide(input).route)
    }

    @Test fun `8-bit with HDR static metadata stays protected`() {
        val input = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H265)
            .setColorInfo(
                ColorInfo.Builder().setLumaBitdepth(8).setChromaBitdepth(8)
                    .setHdrStaticInfo(byteArrayOf(1, 2, 3)).build()
            ).build()
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH, PictureHdrRouting.decide(input).route)
    }

    @Test fun `AVC High10 and 8-bit VP9 and AV1 are classified by their codec string`() {
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_H264, "avc1.6E0028")).route)
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_H264, "avc1.640028")).route)
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_VP9, "vp09.00.40.08")).route)
        assertEquals(PictureHdrPolicy.Route.HDR_PASSTHROUGH,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_VP9, "vp09.02.40.10")).route)
        assertEquals(PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            PictureHdrRouting.decide(withCodecs(MimeTypes.VIDEO_AV1, "av01.0.08M.08")).route)
    }
}
