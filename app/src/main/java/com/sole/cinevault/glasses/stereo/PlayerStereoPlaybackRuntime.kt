package com.sole.cinevault.glasses.stereo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.common.VideoSize

/**
 * Bridges D12 stereo policy to the canonical CineVault Player.
 * No second player, surface or playback timeline is created.
 */
internal data class StereoPlaybackRuntimeSnapshot(
    val decision: StereoPlaybackDecision,
    val sourcePath: String,
    val media: TechnicalMedia,
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun rememberStereoPlaybackRuntime(
    player: Player,
    externalDisplayDestination: Boolean,
): StereoPlaybackRuntimeSnapshot {
    val media = rememberTechnicalMedia(player)
    val uri = player.currentMediaItem?.localConfiguration?.uri
    StereoModePrefs.load(androidx.compose.ui.platform.LocalContext.current)
    val decision = media.decision(StereoModePrefs.packing.mode ?: StereoModePrefs.choice.toOverride(), externalDisplayDestination)
    LaunchedEffect(media, decision, externalDisplayDestination) {
        if (externalDisplayDestination) com.sole.cinevault.glasses.GlassesTrace.event(
            "source=${media.width}x${media.height} par=${media.pixelRatio} mime=${media.codec} transfer=${media.transfer} declared=${media.declared} global=${StereoModePrefs.choice} title=${StereoModePrefs.packing} effective=${decision.mode} reason=${decision.reason}")
    }
    return StereoPlaybackRuntimeSnapshot(decision, uri?.toString().orEmpty(), media)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun rememberTechnicalMedia(player: Player): TechnicalMedia {
    var revision by remember(player) { mutableLongStateOf(0L) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TRACKS_CHANGED,
                        Player.EVENT_VIDEO_SIZE_CHANGED, Player.EVENT_RENDERED_FIRST_FRAME)) revision++
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Re-read one current snapshot. Never restore an earlier URI from a delayed effect.
    val item = player.currentMediaItem
    val uri = item?.localConfiguration?.uri
    val size = player.videoSize
    val format = (player as? androidx.media3.exoplayer.ExoPlayer)?.videoFormat
    val declared = when (format?.stereoMode) {
        androidx.media3.common.C.STEREO_MODE_LEFT_RIGHT -> StereoPlaybackMode.SIDE_BY_SIDE
        androidx.media3.common.C.STEREO_MODE_TOP_BOTTOM -> StereoPlaybackMode.TOP_BOTTOM
        else -> null
    }
    val media = remember(revision, item, format, size) {
        val source = SourceGeometry(format?.width ?: 0, format?.height ?: 0, format?.pixelWidthHeightRatio ?: 1f)
            .oriented(format?.rotationDegrees ?: 0, SourceGeometry(size.width, size.height, size.pixelWidthHeightRatio))
        TechnicalMedia(source.width, source.height, source.par,
            format?.sampleMimeType, format?.colorInfo?.colorTransfer, declared,
            listOfNotNull(uri?.lastPathSegment?.substringAfterLast('/'), item?.mediaMetadata?.title).joinToString(" "))
    }
    return media
}
