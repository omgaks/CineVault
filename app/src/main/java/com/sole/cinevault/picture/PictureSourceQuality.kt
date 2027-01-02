package com.sole.cinevault.picture

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi

/** Apparent grain, measured only by the (experimental) visual check. */
enum class PictureGrain { NONE, LIGHT, HEAVY, UNKNOWN }

/**
 * What the source is like, kept separate from what kind of content it is: a 4K film and a
 * grainy 1970s film are both Film but need different treatment.
 */
data class PictureSourceQualityProfile(
    val resolution: PictureSourceResolution,
    val quality: PictureSourceQuality,
    val scalingNeed: PictureSourceScalingNeed,
    val codec: String?,
    val bitDepth: Int?,
    val frameRate: Float?,
    val hdr: Boolean,
    val grain: PictureGrain,
    /** What each eye gets, only while a 3D film is on the glasses. */
    val eye: PictureEyeSource? = null,
) {
    companion object {
        val UNKNOWN = PictureSourceQualityProfile(
            PictureSourceResolution.UNKNOWN, PictureSourceQuality.UNKNOWN, PictureSourceScalingNeed.UNKNOWN,
            null, null, null, hdr = false, grain = PictureGrain.UNKNOWN)
    }
}

object PictureSourceQualityProfiler {
    /** Smooth-area noise from the visual check: below this is clean, above HEAVY is film grain. */
    const val LIGHT_GRAIN_NOISE = 0.0035f
    const val HEAVY_GRAIN_NOISE = 0.009f

    fun grainFrom(medianNoise: Float?): PictureGrain = when {
        medianNoise == null || medianNoise.isNaN() -> PictureGrain.UNKNOWN
        medianNoise < LIGHT_GRAIN_NOISE -> PictureGrain.NONE
        medianNoise < HEAVY_GRAIN_NOISE -> PictureGrain.LIGHT
        else -> PictureGrain.HEAVY
    }

    @OptIn(UnstableApi::class) // MimeTypes.VIDEO_MP4V is marked unstable.
    fun codecLabel(sampleMimeType: String?): String? = when (sampleMimeType) {
        MimeTypes.VIDEO_H264 -> "H.264"
        MimeTypes.VIDEO_H265 -> "HEVC"
        MimeTypes.VIDEO_AV1 -> "AV1"
        MimeTypes.VIDEO_VP9 -> "VP9"
        MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
        MimeTypes.VIDEO_MP4V -> "MPEG-4"
        MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
        null -> null
        else -> sampleMimeType.substringAfter('/').uppercase()
    }

    /**
     * [estimatedBitrate] is the container bitrate when the format lacks one (file size over
     * duration, audio included), so it is only an indicator for the quality band.
     */
    @OptIn(UnstableApi::class)
    fun profile(format: Format?, estimatedBitrate: Long?, medianNoise: Float?, stereo: Boolean = false, topBottom: Boolean = false): PictureSourceQualityProfile {
        if (format == null) return PictureSourceQualityProfile.UNKNOWN.copy(grain = grainFrom(medianNoise))
        val resolution = PictureSourceIntelligence.classifyResolution(format.width, format.height)
        val bitrate = listOf(format.averageBitrate, format.bitrate, format.peakBitrate)
            .firstOrNull { it > 0 }?.toLong() ?: estimatedBitrate
        return PictureSourceQualityProfile(
            resolution = resolution,
            quality = PictureSourceIntelligence.classifyQuality(resolution, bitrate),
            scalingNeed = PictureSourceIntelligence.classifyScalingNeed(resolution),
            codec = codecLabel(format.sampleMimeType),
            // PRISM-01: most HEVC files state their depth only in the codec string (Main 10).
            bitDepth = format.colorInfo?.lumaBitdepth?.takeIf { it > 0 }
                ?: com.sole.cinevault.parseVideoCodecDetails(format.sampleMimeType, format.codecs).inferredBitDepth,
            frameRate = format.frameRate.takeIf { it.isFinite() && it > 0f },
            hdr = !PictureHdrRouting.eyeCopySafe(format) ||
                PictureHdrRouting.decide(format).hdrDetected,
            grain = grainFrom(medianNoise),
            eye = if (stereo) PictureEyeSource.of(format.width, format.height, topBottom, bitrate) else null,
        )
    }
}

/**
 * Tunes the existing preset values for the source, reusing the proven engines (no second
 * engine). Applies to presets only: Custom slider values are never changed, and HDR keeps its
 * existing restrictions (enhancement stays unavailable there).
 */
object PictureSourceQualityPolicy {
    data class Adjust(val sharpenScale: Float, val debandShift: Float, val grainScale: Float, val note: String) {
        companion object { val NONE = Adjust(1f, 0f, 1f, "standard") }
    }

    fun adjust(content: PictureContent, profile: PictureSourceQualityProfile): Adjust {
        if (profile.hdr) return Adjust.NONE
        val lowQuality = profile.quality == PictureSourceQuality.LOW ||
            profile.resolution == PictureSourceResolution.SD
        val premium = profile.resolution == PictureSourceResolution.UHD &&
            profile.quality != PictureSourceQuality.LOW
        return when (content) {
            PictureContent.FILM, PictureContent.AUTO -> when {
                // Grain is picture information: keep it, sharpen less, deband less, add none.
                profile.grain == PictureGrain.HEAVY -> Adjust(0.7f, -0.15f, 0f, "grain preserved")
                premium -> Adjust(0.6f, 0f, 1f, "restrained detail for a high-quality source")
                lowQuality -> Adjust(0.85f, 0.15f, 0.5f, "gentle clean-up for a compressed source")
                else -> Adjust.NONE
            }
            PictureContent.ANIME -> when {
                premium -> Adjust(0.8f, 0f, 1f, "line art already clean")
                lowQuality -> Adjust(1f, 0.10f, 1f, "extra gradient repair")
                else -> Adjust.NONE
            }
            PictureContent.ANIMATION -> when {
                lowQuality -> Adjust(0.85f, 0.10f, 1f, "smooth shading protected")
                else -> Adjust(0.85f, 0f, 1f, "smooth shading protected")
            }
        }
    }

    fun apply(tune: PictureProfiles.Tune, adjust: Adjust): PictureProfiles.Tune = PictureProfiles.Tune(
        sharpen = (tune.sharpen * adjust.sharpenScale).coerceIn(0f, 1f),
        deband = (tune.deband + adjust.debandShift).coerceIn(0f, 1f),
        colour = tune.colour,
        grain = (tune.grain * adjust.grainScale).coerceIn(0f, 1f),
        denoise = tune.denoise,
    )
}
