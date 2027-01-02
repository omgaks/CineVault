package com.sole.cinevault

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.glasses.appPadTouch
import com.sole.cinevault.glasses.display.ExternalPlayerCommands
import com.sole.cinevault.glasses.halo.HaloPlayerInputBridge
import com.sole.cinevault.glasses.halo.HaloPlayerLiveBindings
import com.sole.cinevault.glasses.halo.HaloPlayerLiveSessionFactory
import com.sole.cinevault.glasses.halo.haloPlayerLiveDragGestures
import com.sole.cinevault.glasses.halo.HaloSpeedHoldPolicy
import com.sole.cinevault.glasses.halo.haloPlayerSupportGestures
import com.sole.cinevault.glasses.halo.haloSpeedHoldGestures
import com.sole.cinevault.library.VideoThumbnailHelper

/**
 * D5-6: live D5 Halo integration for external-display playback.
 *
 * Canonical Halo owns pointer movement and target activation.
 * Existing playback gestures keep brightness, volume, seek and support gestures.
 * Transient UI keeps priority over background hide/toggle behavior.
 * Local phone/tablet playback remains unchanged.
 */
@Composable
internal fun PlayerPlaybackGestureLayer(
    context: Context,
    activity: Activity?,
    player: ExoPlayer,
    audioManager: AudioManager,
    externalDisplayActive: Boolean,
    currentVideoPath: String,
    episodeList: List<VideoWithMetadata>,
    isLandscape: Boolean,
    canChangeEpisode: Boolean,
    previewFrames: List<VideoThumbnailHelper.PreviewFrame>,
    previewPosition: Long,
    previewBitmap: Bitmap?,
    brightnessPercent: Int,
    volumePercent: Int,
    videoScale: Float,
    videoOffsetX: Float,
    videoOffsetY: Float,
    screenWidthPx: Float,
    screenHeightPx: Float,
    showControls: Boolean,
    transientUi: PlayerTransientUiSnapshot,
    onDismissTransientUi: () -> Unit,
    playbackNavigationCoordinator: PlaybackNavigationCoordinator,
    onDraggingSeekbarChanged: (Boolean) -> Unit,
    onPreviewPositionChanged: (Long) -> Unit,
    onPreviewBitmapChanged: (Bitmap?) -> Unit,
    onPositionChanged: (Long) -> Unit,
    onBrightnessPercentChanged: (Int) -> Unit,
    onVolumePercentChanged: (Int) -> Unit,
    onShowBrightnessCircleChanged: (Boolean) -> Unit,
    onShowVolumeCircleChanged: (Boolean) -> Unit,
    onVideoTransformChanged: (scale: Float, offsetX: Float, offsetY: Float) -> Unit,
    onZoomModeToggle: () -> Unit,
    onShowControlsChanged: (Boolean) -> Unit,
    onShowTopBarChanged: (Boolean) -> Unit,
    onGestureEnd: () -> Unit,
    externalControlsVisible: () -> Boolean,
    externalShowTouchPulse: () -> Unit,
    externalClickPointer: () -> Boolean,
    externalShowControls: () -> Unit,
    externalHideControls: () -> Unit,
    externalShowGestureHud: (title: String, value: String, progress: Int?) -> Unit,
    externalUpdateSeekPreview: (bitmap: Bitmap?, positionMs: Long, visible: Boolean) -> Unit,
    externalMovePointer: (x: Float, y: Float) -> Unit,
    externalApplyViewportTransform: (zoom: Float, panX: Float, panY: Float) -> Unit,
    externalEnterTabletStandby: () -> Unit,
    disableGlassesSession: () -> Unit,
    castOwner: com.sole.cinevault.casting.CastSessionOwner? = null,
    castActive: Boolean = false,
    dlnaActive: Boolean = false,
    onDlnaSeekBy: (Long) -> Unit = {},
    onDlnaToggle: () -> Unit = {},
    dlnaVolume: Int? = null,
    onDlnaVolume: (Int) -> Unit = {},
    castReceiver: com.sole.cinevault.casting.CastSessionOwner.ReceiverState? = null,
) {
    val view = LocalView.current
    PlayerGestureExclusionCleanupEffect(view)

    var livePreviewPosition = previewPosition
    var livePreviewBitmap = previewBitmap
    var liveBrightnessPercent = brightnessPercent
    var liveVolumePercent = volumePercent
    var liveVideoScale = videoScale
    var liveVideoOffsetX = videoOffsetX
    var liveVideoOffsetY = videoOffsetY

    val dlnaControls by rememberUpdatedState(dlnaActive)
    val dlnaSeekBy by rememberUpdatedState(onDlnaSeekBy)
    val dlnaToggle by rememberUpdatedState(onDlnaToggle)
    val dlnaVolumeState by rememberUpdatedState(dlnaVolume)
    val dlnaVolumeCommand by rememberUpdatedState(onDlnaVolume)
    var dlnaVolumeTarget by remember(dlnaActive) { mutableStateOf<Int?>(null) }
    val remoteActive by rememberUpdatedState(castActive)
    val remoteOwner by rememberUpdatedState(castOwner)
    val remoteState by rememberUpdatedState(castReceiver)
    val latestEpisodePaths by rememberUpdatedState(episodeList.map { it.video.path })
    val localEpisodeNavigation by rememberUpdatedState(canChangeEpisode)
    var remoteVolumeTarget by remember(castActive) { mutableStateOf<Int?>(null) }
    val currentShowControls by rememberUpdatedState(showControls)
    val currentTransientUi by rememberUpdatedState(transientUi)

    val haloInputBridge =
        HaloPlayerInputBridge(
            externalDisplayActive = externalDisplayActive,
            externalTargetSurfaceAvailable = externalDisplayActive,
            transientUiVisible = transientUi.anyVisible,
        )

    val haloLiveBindings =
        HaloPlayerLiveBindings(
            bridge = haloInputBridge,
            moveCanonicalPointer = externalMovePointer,
            clickCanonicalTarget = externalClickPointer,
        )

    val pendingHaloSeek = remember(player, currentVideoPath, isLandscape) {
        com.sole.cinevault.glasses.halo.PendingHaloSeek()
    }
    val liveHaloSession =
        remember(pendingHaloSeek) {
            HaloPlayerLiveSessionFactory.create(
                brightnessDrag = { deltaY ->
                    liveBrightnessPercent =
                        adjustPlayerBrightnessPercent(liveBrightnessPercent, deltaY)
                    onBrightnessPercentChanged(liveBrightnessPercent)
                    activity?.window?.attributes =
                        activity?.window?.attributes?.apply {
                            screenBrightness = playerWindowBrightness(liveBrightnessPercent)
                        }
                    onShowBrightnessCircleChanged(true)
                    externalShowGestureHud(
                        "Tablet brightness",
                        "$liveBrightnessPercent%",
                        liveBrightnessPercent,
                    )
                },
                volumeDrag = { deltaY ->
                    liveVolumePercent =
                        adjustPlayerVolumePercent(
                            liveVolumePercent,
                            deltaY,
                            maxPercent = 100,
                        )
                    onVolumePercentChanged(liveVolumePercent)
                    val maxVol =
                        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        playerSystemVolumeIndex(liveVolumePercent, maxVol),
                        0,
                    )
                    onShowVolumeCircleChanged(true)
                    externalShowGestureHud(
                        "Volume",
                        "$liveVolumePercent%",
                        liveVolumePercent,
                    )
                },
                seekTo = { targetMs ->
                    val safeDuration = playerSafeSeekDuration(player.duration)
                    livePreviewPosition =
                        targetMs.coerceIn(0L, safeDuration.coerceAtLeast(0L))
                    onPreviewPositionChanged(livePreviewPosition)
                    livePreviewBitmap =
                        VideoThumbnailHelper.nearestPreviewFrame(
                            previewFrames,
                            livePreviewPosition,
                        )
                    onPreviewBitmapChanged(livePreviewBitmap)
                    onDraggingSeekbarChanged(true)
                    externalUpdateSeekPreview(
                        livePreviewBitmap,
                        livePreviewPosition,
                        true,
                    )
                    pendingHaloSeek.preview(livePreviewPosition)
                },
                userActivity = { externalShowControls() },
            )
        }

    liveHaloSession.projected = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
        com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY
        // Speed the film had before a multi-finger hold, restored when the fingers lift.
    var speedBeforeHold by remember { mutableStateOf<Float?>(null) }

    val playbackGestureModifier =
        if (externalDisplayActive && !dlnaActive && !castActive) {
            Modifier
                .haloPlayerLiveDragGestures(
                    gestureKey = currentVideoPath to isLandscape,
                    playbackPositionMs = { player.currentPosition },
                    durationMs = { playerSafeSeekDuration(player.duration) },
                    liveSession = liveHaloSession,
                    onSeekRelease = { commit ->
                        pendingHaloSeek.finish(commit, player.receiverTransport()?.remote == true)?.let {
                            player.seekTo(it)
                            onPositionChanged(it)
                        }
                        onDraggingSeekbarChanged(false)
                        externalUpdateSeekPreview(null, 0L, false)
                    },
                    onCanonicalPointerMove = { delta ->
                        haloLiveBindings.movePointer(delta.x, delta.y)
                    },
                    onGestureEnd = {
                        onDraggingSeekbarChanged(false)
                        externalUpdateSeekPreview(
                            livePreviewBitmap,
                            livePreviewPosition,
                            false,
                        )
                        onGestureEnd()
                    },
                )
                .haloSpeedHoldGestures(
                    gestureKey = currentVideoPath,
                    onHeldSpeedChanged = { held ->
                        if (held != null) {
                            if (speedBeforeHold == null) speedBeforeHold = player.playbackParameters.speed
                            player.setPlaybackSpeed(held)
                            externalShowGestureHud("Speed", HaloSpeedHoldPolicy.label(held), null)
                        } else {
                            speedBeforeHold?.let { player.setPlaybackSpeed(it) }
                            speedBeforeHold = null
                            externalShowGestureHud("Speed", "NORMAL", null)
                        }
                    },
                )
                .haloPlayerSupportGestures(
                    gestureKey = currentVideoPath to isLandscape,
                    view = view,
                    controlsVisible = externalControlsVisible,
                    clickHaloTarget = { haloLiveBindings.clickTarget() },
                    onShowControls = externalShowControls,
                    onHideControls = {
                        if (haloLiveBindings.backgroundTapMayToggleControls() && !PlayerRailState.close()) {
                            externalHideControls()
                        }
                    },
                    onDoubleTap = {
                        if (player.isPlaying) player.pause() else player.play()
                        externalShowGestureHud(
                            "Playback",
                            if (player.isPlaying) "PLAY" else "PAUSE",
                            null,
                        )
                    },
                    onTouchPulse = externalShowTouchPulse,
                    onPinchZoomPan = { zoom, pan ->
                        externalApplyViewportTransform(zoom, pan.x, pan.y)
                        val zoomHud =
                            calculatePlayerExternalZoomHud(liveVideoScale, zoom)
                        liveVideoScale = zoomHud.scale
                        onVideoTransformChanged(
                            liveVideoScale,
                            liveVideoOffsetX,
                            liveVideoOffsetY,
                        )
                        externalShowGestureHud(
                            "Screen size",
                            "${zoomHud.percent}%",
                            zoomHud.progressPercent,
                        )
                    },
                    onEmergencyReturnToTablet = {
                        liveHaloSession.reset()
                        externalShowGestureHud(
                            "Emergency return",
                            "TABLET",
                            null,
                        )
                        externalEnterTabletStandby()
                        disableGlassesSession()
                        Toast.makeText(
                            context,
                            "Glasses Mode ended — playback returned to tablet",
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                )
        } else {
            Modifier.videoPlaybackGestures(
                view = view,
                videoPathKey = currentVideoPath,
                episodeListKey = episodeList,
                edgeSwipeNextEnabled = { if (dlnaControls) false else if (remoteActive) latestEpisodePaths.size > 1 else localEpisodeNavigation },
                onTap = {
                    when (emptyTap(currentTransientUi.anyVisible, PlayerRailState.anyOpen, currentShowControls)) {
                        EmptyTap.CLOSE_WINDOW -> {
                            onDismissTransientUi()
                            onShowControlsChanged(true)
                            onShowTopBarChanged(true)
                        }
                        EmptyTap.CLOSE_RAIL -> PlayerRailState.close()
                        EmptyTap.HIDE_CONTROLS, EmptyTap.SHOW_CONTROLS -> {
                            val visible = !currentShowControls
                            onShowControlsChanged(visible)
                            onShowTopBarChanged(visible)
                        }
                    }
                },
                onSeekBack = {
                    if (dlnaControls) { dlnaSeekBy(-10000L) } else if (remoteActive) {
                        remoteState?.let { remoteOwner?.remoteSeek(playerSeekBackPosition(it.positionMs)) }
                    } else {
                        player.seekTo(playerSeekBackPosition(player.currentPosition))
                        onPositionChanged(player.currentPosition)
                    }
                },
                onSeekForward = {
                    if (dlnaControls) { dlnaSeekBy(10000L) } else if (remoteActive) {
                        remoteState?.let { remote ->
                            remote.durationMs?.let { remoteOwner?.remoteSeek(playerSeekForwardPosition(remote.positionMs, it)) }
                        }
                    } else {
                        player.seekTo(playerSeekForwardPosition(player.currentPosition, player.duration))
                        onPositionChanged(player.currentPosition)
                    }
                },
                onToggleZoomMode = {
                    onZoomModeToggle()
                    onShowControlsChanged(true)
                    onShowTopBarChanged(true)
                },
                onTogglePlayPause = {
                    if (dlnaControls) { dlnaToggle() } else if (remoteActive) {
                        when (remoteState?.status) {
                            com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PLAYING -> remoteOwner?.remotePause()
                            com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PAUSED -> remoteOwner?.remotePlay()
                            else -> Unit
                        }
                    } else if (player.isPlaying) player.pause() else player.play()
                    onShowControlsChanged(true)
                    onShowTopBarChanged(true)
                },
                onDragSettled = {
                    remoteVolumeTarget = null
                    dlnaVolumeTarget?.let { if (dlnaControls) dlnaVolumeCommand(it) }
                    dlnaVolumeTarget = null
                    onGestureEnd()
                },
                onEdgeSwipeNext = {
                    if (dlnaControls) { Unit } else if (remoteActive) {
                        remoteOwner?.navigateEpisode(latestEpisodePaths, 1) { success ->
                            if (!success) Toast.makeText(context, "Next episode is unavailable in the current Cast sharing scope.", Toast.LENGTH_SHORT).show()
                        }
                    } else playbackNavigationCoordinator.playNext()
                },
                onBrightnessDrag = { deltaY ->
                    liveBrightnessPercent =
                        adjustPlayerBrightnessPercent(liveBrightnessPercent, deltaY)
                    onBrightnessPercentChanged(liveBrightnessPercent)
                    activity?.window?.attributes =
                        activity?.window?.attributes?.apply {
                            screenBrightness = playerWindowBrightness(liveBrightnessPercent)
                        }
                    onShowBrightnessCircleChanged(true)
                },
                onVolumeDrag = { deltaY ->
                    if (dlnaControls) {
                        val initial = dlnaVolumeTarget ?: dlnaVolumeState
                        if (initial != null) dlnaVolumeTarget = adjustPlayerVolumePercent(initial, deltaY, maxPercent = 100)
                    } else if (remoteActive) {
                        val initial = remoteVolumeTarget ?: remoteState?.volume?.let { (it * 100).toInt() }
                        if (initial != null) {
                            val target = adjustPlayerVolumePercent(initial, deltaY, maxPercent = 100)
                            if (remoteOwner?.remoteVolume(target / 100.0) == true) {
                                remoteVolumeTarget = target
                                onShowVolumeCircleChanged(true)
                            }
                        }
                    } else {
                    liveVolumePercent =
                        adjustPlayerVolumePercent(
                            liveVolumePercent,
                            deltaY,
                            maxPercent = 150,
                        )
                    onVolumePercentChanged(liveVolumePercent)
                    val maxVol =
                        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        playerSystemVolumeIndex(liveVolumePercent, maxVol),
                        0,
                    )
                    onShowVolumeCircleChanged(true)
                    }
                },
                onPinchZoomPan = { zoom, pan ->
                    val transform =
                        calculatePlayerZoomPanTransform(
                            currentScale = liveVideoScale,
                            currentOffsetX = liveVideoOffsetX,
                            currentOffsetY = liveVideoOffsetY,
                            zoomFactor = zoom,
                            panX = pan.x,
                            panY = pan.y,
                            screenWidthPx = screenWidthPx,
                            screenHeightPx = screenHeightPx,
                        )
                    liveVideoScale = transform.scale
                    liveVideoOffsetX = transform.offsetX
                    liveVideoOffsetY = transform.offsetY
                    onVideoTransformChanged(
                        liveVideoScale,
                        liveVideoOffsetX,
                        liveVideoOffsetY,
                    )
                },
            )
        }

    // Glasses: while the glasses controls are showing, one finger is a POINTER for those
    // controls (tap presses what the pointer is on, hold-then-drag slides the seek bar);
    // with the controls hidden the film gestures (seek, volume, speed ...) apply as before.
    val glassesPointerMode = externalDisplayActive && !dlnaActive && externalControlsVisible()
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(
                    if (glassesPointerMode) {
                        Modifier.appPadTouch(
                            allowScroll = false,
                            onActivity = { ExternalPlayerCommands.touched() },
                        )
                    } else {
                        playbackGestureModifier
                    }
                )
    )
}
