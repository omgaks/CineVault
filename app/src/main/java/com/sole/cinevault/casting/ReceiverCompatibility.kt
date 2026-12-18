package com.sole.cinevault.casting

import com.sole.cinevault.glasses.stereo.StereoPlaybackMode
import com.sole.cinevault.glasses.stereo.TechnicalMedia

/** Sender evidence only. A MIME match never proves a TV can decode the file. */
internal data class ReceiverCompatibility(val eligible: Boolean, val message: String)

internal fun receiverCompatibility(
    media: TechnicalMedia,
    accessible: Boolean,
    protectedContent: Boolean,
    audio: String?,
    subtitle: String?,
    profile: String?,
    bitDepth: Int?,
): ReceiverCompatibility {
    if (protectedContent) return ReceiverCompatibility(false, "Protected tracks cannot be shared.")
    if (!accessible) return ReceiverCompatibility(false, "Choose an eligible local library file for TV playback.")
    val container = castMediaMimeType(media.name)
        ?: return ReceiverCompatibility(false, "Unsupported TV container.")
    val risks = buildList {
        if (container !in setOf("video/mp4", "video/webm")) add("container")
        if (media.codec == null) add("unknown video codec")
        if (media.codec in setOf("video/hevc", "video/dolby-vision", "video/av01") ||
            (bitDepth ?: 0) > 8 || media.transfer == 6 || media.transfer == 7) add("decoder or HDR")
        if (audio in setOf("audio/ac3", "audio/eac3", "audio/vnd.dts", "audio/true-hd")) add("audio decoder")
        if (subtitle != null) add("subtitle support")
    }
    val guidance = if (risks.isEmpty()) "" else
        " Check " + risks.joinToString() + " on the receiver. Original file only, no conversion."
    val details = listOfNotNull(
        container.removePrefix("video/"),
        media.codec?.removePrefix("video/"),
        profile?.substringBefore(',')?.take(32),
        bitDepth?.takeIf { it > 0 }?.let { "$it-bit" },
        if (media.width > 0 && media.height > 0) "${media.width}×${media.height}" else null,
        when (media.transfer) {
            6 -> "PQ"
            7 -> "HLG"
            else -> null
        },
        audio?.removePrefix("audio/"), subtitle,
    )
    val stereo = when (media.decision(null, true).mode) {
        StereoPlaybackMode.NORMAL_2D -> ""
        StereoPlaybackMode.SIDE_BY_SIDE -> " SBS requires TV stereo support."
        StereoPlaybackMode.TOP_BOTTOM -> " Top/bottom requires TV stereo support."
    }
    return ReceiverCompatibility(true, details.joinToString(" · ") +
        ". Decoding, HDR and tracks depend on the TV.$stereo$guidance")
}
