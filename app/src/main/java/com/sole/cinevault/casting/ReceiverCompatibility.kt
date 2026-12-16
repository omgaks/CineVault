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
        ". Decoding, HDR and tracks depend on the TV.$stereo")
}
