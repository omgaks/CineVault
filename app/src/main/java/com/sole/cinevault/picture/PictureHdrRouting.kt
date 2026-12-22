package com.sole.cinevault.picture

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi

/** Media3 -> P8 policy adapter. Production HDR GPU remains unverified and disabled. */
object PictureHdrRouting {
    @OptIn(UnstableApi::class)
    fun decide(format: Format): PictureHdrPolicy.Decision {
        val colorInfo = format.colorInfo
        // Missing transfer alone is not proof of SDR. However, an 8-bit AVC
        // stream explicitly marked BT.709 with no HDR static metadata is an
        // SDR-compatible case we can handle without guessing from resolution.
        val knownSdrAvc = format.sampleMimeType == MimeTypes.VIDEO_H264 &&
            colorInfo?.colorSpace == C.COLOR_SPACE_BT709 &&
            colorInfo.hdrStaticInfo == null &&
            (format.codecs == null || !format.codecs!!.contains("hvc", ignoreCase = true))
        // Most ordinary downloads (x265/HEVC, VP9, AV1 encodes) carry no colour tag at all. A
        // file that is plainly 8-bit cannot be HDR10/HLG (those need 10 bits), so it is SDR.
        val knownSdr = knownSdrAvc || isPlainEightBit(format)
        val transfer = when (colorInfo?.colorTransfer) {
            C.COLOR_TRANSFER_ST2084 -> PictureHdrPolicy.Transfer.PQ
            C.COLOR_TRANSFER_HLG -> PictureHdrPolicy.Transfer.HLG
            C.COLOR_TRANSFER_SDR -> PictureHdrPolicy.Transfer.SDR
            else -> if (knownSdr) PictureHdrPolicy.Transfer.SDR else PictureHdrPolicy.Transfer.UNKNOWN
        }
        val kind = if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION)
            PictureHdrPolicy.Format.DOLBY_VISION else PictureHdrPolicy.Format.STANDARD

        // P8-S7: The existing PictureController already calls decide() when video tracks change.
        // Route through the S6 playback gate while retaining the original controller contract.
        // No device-verified stage or recovery capability is asserted by this adapter.
        val plan = PictureHdrPlaybackGate.plan(transfer, kind)
        val policy = PictureHdrPolicy.decide(PictureHdrPolicy.Input(transfer, kind))
        return when (plan.action) {
            PictureHdrPlaybackGate.Action.SDR_EFFECT -> policy
            PictureHdrPlaybackGate.Action.HDR_PASSTHROUGH -> policy
            PictureHdrPlaybackGate.Action.HDR_IDENTITY_EFFECT ->
                // Fail closed: controller does not yet support HDR identity effect installation.
                PictureHdrPolicy.Decision(
                    PictureHdrPolicy.Route.HDR_PASSTHROUGH,
                    policy.hdrDetected,
                    "HDR GPU integration pending device verification",
                )
        }
    }

    /**
     * True when the file clearly says it is 8-bit (container bit depth, or the codec string:
     * HEVC Main, AVC 8-bit profiles, VP9 profile 0, AV1 8-bit) and carries no HDR metadata.
     */
    /**
     * The glasses eye stage only moves pixels (copy to both eyes, eye swap, per-eye fit); it
     * never changes colour. It is therefore safe for any file that does not signal HDR: no
     * PQ/HLG transfer, no Dolby Vision, no HDR mastering metadata and no BT.2020 primaries.
     *
     * Untagged 10-bit x265 encodes are the common case this admits. Picture Enhancement keeps
     * the strict [decide] rule; only the colour-neutral eye copy uses this one. Without it, those
     * files showed a black picture with sound while the glasses were in their 3D mode.
     */
    @OptIn(UnstableApi::class)
    fun eyeCopySafe(format: Format): Boolean {
        val decision = decide(format)
        if (decision.route == PictureHdrPolicy.Route.SDR_ENHANCEMENT) return true
        if (decision.hdrDetected) return false
        val colorInfo = format.colorInfo
        return colorInfo?.hdrStaticInfo == null &&
            colorInfo?.colorSpace != C.COLOR_SPACE_BT2020 &&
            format.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION &&
            format.codecs?.lowercase()?.let { it.startsWith("dvh") || it.startsWith("dvav") } != true
    }

    /** Which kind of HDR blocks the eye copy, for the notice and the trace. */
    @OptIn(UnstableApi::class)
    fun hdrKind(format: Format): String = hdrKindLabel(
        dolbyVision = format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION ||
            format.codecs?.lowercase()?.let { it.startsWith("dvh") || it.startsWith("dvav") } == true,
        transfer = format.colorInfo?.colorTransfer,
    )

    @OptIn(UnstableApi::class)
    internal fun isPlainEightBit(format: Format): Boolean {
        val colorInfo = format.colorInfo
        if (colorInfo?.hdrStaticInfo != null) return false
        if (colorInfo?.colorSpace == C.COLOR_SPACE_BT2020) return false
        if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) return false
        if (colorInfo != null && colorInfo.lumaBitdepth == 8) return true
        val codecs = format.codecs?.lowercase() ?: return false
        val parts = codecs.split('.')
        return when {
            codecs.startsWith("hvc1.") || codecs.startsWith("hev1.") -> parts.getOrNull(1) == "1"
            codecs.startsWith("avc1.") || codecs.startsWith("avc3.") -> {
                val profile = parts.getOrNull(1)?.take(2)
                profile != null && profile != "6e" && profile != "7a" && profile != "f4" && profile != "2c"
            }
            codecs.startsWith("vp09.") -> parts.getOrNull(1) == "00" && parts.getOrNull(3).let { it == null || it == "08" }
            codecs.startsWith("av01.") -> parts.getOrNull(3) == "08"
            else -> false
        }
    }
}

@OptIn(UnstableApi::class)
internal fun hdrKindLabel(dolbyVision: Boolean, transfer: Int?): String = when {
    dolbyVision -> "Dolby Vision"
    transfer == C.COLOR_TRANSFER_HLG -> "HLG"
    transfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
    else -> "HDR"
}
