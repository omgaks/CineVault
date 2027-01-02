package com.sole.cinevault

import androidx.compose.runtime.collectAsState

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Dp
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.library.LivePreviewFrames
import com.sole.cinevault.library.VideoThumbnailHelper
import com.sole.cinevault.segments.SegmentType
import com.sole.cinevault.segments.seekMarkersFor
import com.sole.cinevault.segments.SmartSegment
import com.sole.cinevault.segments.SmartSegmentResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Slice 58: owns the primary transport/seek presentation cluster plus
 * smart-playback overlays. No player state is owned here; all mutations are
 * routed back through callbacks or existing coordinators.
 */
private const val NOTICE_LEAD_MS = 120_000L

@Composable
internal fun BoxScope.PlayerTransportAndSmartControls(
    transportVisible: Boolean,
    screenFit: com.sole.cinevault.glasses.display.ScreenFit,
    onScreenFit: (com.sole.cinevault.glasses.display.ScreenFit) -> Unit,
    onDockTop: (Int) -> Unit,
    context: Context,
    player: ExoPlayer,
    haptics: HapticFeedback,
    currentVideoPath: String,
    isStreamMedia: Boolean,
    isCurrentTvShow: Boolean,
    isLandscape: Boolean,
    subtitleOverlayActive: Boolean,
    showAudioSelector: Boolean,
    showSpeedMenu: Boolean,
    showSleepMenu: Boolean,
    showSrtBrowser: Boolean,
    showSeekPreview: Boolean,
    isDraggingSeekbar: Boolean,
    isDraggingSeekbarNow: () -> Boolean,
    showNextEpisodeOverlay: Boolean,
    pendingNextEpisode: VideoWithMetadata?,
    nextEpisodeCountdown: Int,
    activeSmartSegment: SmartSegment?,
    exactSceneSegment: SmartSegment?,
    creditsSegment: SmartSegment?,
    smartSegmentResult: SmartSegmentResult,
    position: Long,
    duration: Long,
    previewBitmap: Bitmap?,
    previewPosition: Long,
    getPreviewPosition: () -> Long,
    isSeekPreviewLarge: Boolean,
    previewFrames: List<VideoThumbnailHelper.PreviewFrame>,
    sidePadding: Dp,
    bottomDockPadding: Dp,
    seekBottomPadding: Dp,
    scale: Float,
    smallButton: Dp,
    playButton: Dp,
    isPlaying: Boolean,
    isVideoEnded: Boolean,
    showPrevNextButtons: Boolean,
    hasNextVideo: Boolean,
    autoPlayEnabled: Boolean,
    showSubtitleActive: Boolean,
    onBack: () -> Unit,
    playbackNavigationCoordinator: PlaybackNavigationCoordinator,
    playerMenuCloseCoordinator: PlayerMenuCloseCoordinator,
    onPlayNextEpisode: (VideoWithMetadata) -> Unit,
    onCancelNextEpisode: () -> Unit,
    onPositionChanged: (Long) -> Unit,
    onShowControlsChanged: (Boolean) -> Unit,
    onShowTopBarChanged: (Boolean) -> Unit,
    onVideoEndedChanged: (Boolean) -> Unit,
    onAutoPlayEnabledChanged: (Boolean) -> Unit,
    onShowAudioSelectorChanged: (Boolean) -> Unit,
    onMenuTouch: () -> Unit,
    onAudioCenterMeasured: (Float) -> Unit,
    onAudioFxClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onSubtitleLongClick: () -> Unit,
    onSubtitleCenterMeasured: (Float) -> Unit,
    onDraggingSeekbarChanged: (Boolean) -> Unit,
    onShowSeekPreviewChanged: (Boolean) -> Unit,
    onPreviewPositionChanged: (Long) -> Unit,
    onPreviewBitmapChanged: (Bitmap?) -> Unit,
    castOwner: com.sole.cinevault.casting.CastSessionOwner? = null,
    castActive: Boolean = false,
    onCastNext: () -> Unit = {},
    hasCastPrevious: Boolean = false,
    onCastPrevious: () -> Unit = {},
    onDlnaPlayPause: (() -> Unit)? = null,
    onDlnaSeek: ((Long) -> Unit)? = null,
) {
    val dlnaActive = onDlnaPlayPause != null
    fun seek(positionMs: Long) {
        if (dlnaActive) return
        if (castActive) castOwner?.remoteSeek(positionMs) else player.seekTo(positionMs)
    }
    val anyMenuOpenForSmartSkip =
        showAudioSelector ||
            subtitleOverlayActive ||
            showSpeedMenu ||
            showSleepMenu ||
            showSrtBrowser

    // Live seek-preview frames: one retriever per video, released when the video changes.
    val livePreview = remember(currentVideoPath) { LivePreviewFrames(context, currentVideoPath) }
    val previewScope = androidx.compose.runtime.rememberCoroutineScope()
    val liveFrameJob = remember(livePreview) { androidx.compose.runtime.mutableStateOf<kotlinx.coroutines.Job?>(null) }
    androidx.compose.runtime.DisposableEffect(livePreview) { onDispose {
        liveFrameJob.value?.cancel()
        onDraggingSeekbarChanged(false)
        onShowSeekPreviewChanged(false)
        livePreview.release()
    } }

    val suppressCreditsPillForScene =
        activeSmartSegment?.type == SegmentType.CREDITS &&
            (
                smartSegmentResult.hasMidCreditsScene ||
                    smartSegmentResult.hasPostCreditsScene
            )

    // Films rarely have an IntroDB credits segment, so without a fallback the notice never
    // appeared for them. When none exists, estimate where the credits begin: the last 7% of the
    // film, clamped to 4-10 minutes. Good enough for "stay, there is a scene after the credits".
    val creditsStartMs: Long? = creditsSegment?.startMs
        ?: com.sole.cinevault.segments.SceneDetector.estimatedCreditsStartMs(duration)

    val creditNoticeWanted =
        !isCurrentTvShow &&
            creditsStartMs != null &&
            position >= creditsStartMs - NOTICE_LEAD_MS &&
            (
                smartSegmentResult.hasMidCreditsScene ||
                    smartSegmentResult.hasPostCreditsScene
            ) &&
            (
                exactSceneSegment == null ||
                    position < exactSceneSegment.startMs
            )

    // The notice is a heads-up that starts two minutes before the credits and then gets out of
    // the way after a short time (it used to stay up through the scene itself). A scene time we
    // have only guessed also expires, but the timer restarts when the guess arrives so its
    // SKIP TO SCENE button is shown. A time from a data source stays until the scene starts.
    // Not keyed on duration: a duration that settles late would silently reset this to false
    // without restarting the timer below, and the card would then stay up for ever.
    var creditNoticeExpired by remember { mutableStateOf(false) }
    val sceneTimeIsGuess = exactSceneSegment == null ||
        com.sole.cinevault.segments.isDetectedSegment(exactSceneSegment)
    LaunchedEffect(creditNoticeWanted, exactSceneSegment?.startMs) {
        creditNoticeExpired = false
        if (creditNoticeWanted) {
            // A known scene time stays longer (until the scene starts, or 60 s); a guess goes sooner.
            delay(if (sceneTimeIsGuess) 20_000 else 60_000)
            creditNoticeExpired = true
        }
    }
    // The Up Next countdown owns the same spot, so the notice waits until it is gone.
    val creditNoticeVisible = creditNoticeWanted && !creditNoticeExpired && nextEpisodeCountdown <= 0

    if (!dlnaActive) PlayerSmartPlaybackOverlays(
        sidePadding = sidePadding,
        showSeekPreview = showSeekPreview,
        isDraggingSeekbar = isDraggingSeekbar,
        showNextEpisodeOverlay = showNextEpisodeOverlay,
        pendingNextEpisode = pendingNextEpisode,
        nextEpisodeCountdown = nextEpisodeCountdown,
        activeSmartSegment = activeSmartSegment,
        suppressCreditsPillForScene = suppressCreditsPillForScene,
        anyMenuOpenForSmartSkip = anyMenuOpenForSmartSkip,
        creditNoticeVisible = creditNoticeVisible,
        exactSceneSegment = exactSceneSegment,
        hasMidCreditsScene = smartSegmentResult.hasMidCreditsScene,
        hasPostCreditsScene = smartSegmentResult.hasPostCreditsScene,
        position = position,
        isLandscape = isLandscape,
        onPlayNextEpisode = onPlayNextEpisode,
        onCancelNextEpisode = onCancelNextEpisode,
        onSkipSegment = { segment ->
            seek(segment.endMs)
            onPositionChanged(segment.endMs)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onShowControlsChanged(true)
        },
        onJumpToCreditScene = { scene ->
            seek(scene.startMs)
            onPositionChanged(scene.startMs)
        },
    )

    PlayerBottomTransportDock(
        onDockTop = onDockTop,
        visible = transportVisible && (dlnaActive || (!showSeekPreview && !isDraggingSeekbar)),
        bottomDockPadding = bottomDockPadding,
        sidePadding = sidePadding,
        scale = scale,
        smallButton = smallButton,
        playButton = playButton,
        isPlaying = isPlaying,
        episodeProgress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
        isVideoEnded = isVideoEnded,
        showPrevNextButtons = !dlnaActive && showPrevNextButtons,
        hasNextVideo = !dlnaActive && hasNextVideo,
        onBack = onBack,
        onReplay10 = replay@{
            if (dlnaActive) {
                if (position >= 0L && duration > 0L) {
                    onDlnaSeek?.invoke((position - 10000L).coerceIn(0L, duration))
                }
                onShowControlsChanged(true)
                return@replay
            }
            seek(playerSeekBackPosition(if (castActive) position else player.currentPosition))
            if (!castActive) onPositionChanged(player.currentPosition)
            onShowControlsChanged(true)
        },
        onPlayPause = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (onDlnaPlayPause != null) {
                onDlnaPlayPause()
                onShowControlsChanged(true)
            } else if (castActive) {
                val finished = castOwner?.finishedMovie?.value
                if (finished != null) castOwner?.switchMovie(finished.id, 0L, true) {}
                else if (isPlaying) castOwner?.remotePause() else castOwner?.remotePlay()
                onShowControlsChanged(true)
            } else if (isVideoEnded) {
                player.seekTo(0)
                player.play()
                onVideoEndedChanged(false)
                onShowControlsChanged(true)
            } else {
                if (player.isPlaying) player.pause() else player.play()
                onShowControlsChanged(true)
            }
        },
        onForward10 = forward@{
            if (dlnaActive) {
                if (position >= 0L && duration > 0L) {
                    val bounded = position.coerceIn(0L, duration)
                    onDlnaSeek?.invoke(bounded + minOf(10000L, duration - bounded))
                }
                onShowControlsChanged(true)
                return@forward
            }
            seek(playerSeekForwardPosition(if (castActive) position else player.currentPosition, if (castActive) duration else player.duration))
            if (!castActive) onPositionChanged(player.currentPosition)
            onShowControlsChanged(true)
        },
        showPrevious = !dlnaActive && castActive && showPrevNextButtons,
        hasPrevious = hasCastPrevious,
        onPrevious = { if (!dlnaActive) onCastPrevious() },
        screenFit = screenFit.takeIf { !dlnaActive && !castActive },
        onScreenFit = onScreenFit,
        onNext = next@{
            if (dlnaActive) return@next
            if (castActive && hasNextVideo) {
                onCastNext()
            } else if (!castActive && hasNextVideo) {
                haptics.performHapticFeedback(
                    HapticFeedbackType.TextHandleMove
                )
                playbackNavigationCoordinator.playNext()
            }
        },
    )

    val receiverActive = dlnaActive || castActive
    val castIdentity = castOwner?.activeMovie?.let { it.collectAsState().value?.id }
    LaunchedEffect(dlnaActive, castActive, castIdentity) {
        if (receiverActive) {
            liveFrameJob.value?.cancel()
            onDraggingSeekbarChanged(false)
            onShowSeekPreviewChanged(false)
        }
    }
    val remoteSeekAvailable = (castActive || (dlnaActive && onDlnaSeek != null)) && position >= 0L && duration > 0L
    var remotePreview by remember(dlnaActive, castIdentity) { mutableStateOf<Long?>(null) }
    if (transportVisible && remoteSeekAvailable) PlayerSeekDock(
        showSeekPreview = false,
        previewBitmap = null,
        previewPosition = remotePreview ?: position,
        duration = duration,
        isLandscape = isLandscape,
        isSeekPreviewLarge = false,
        seekBottomPadding = seekBottomPadding,
        sidePadding = sidePadding,
        scale = scale,
        position = position,
        isDraggingSeekbar = remotePreview != null,
        seed = currentVideoPath.hashCode(),
        bufferedProvider = { 0L },
        onPreviewPositionChanged = { remotePreview = it.coerceIn(0L, duration); onShowControlsChanged(true) },
        onSeekCancelled = { remotePreview = null },
        onSeekFinished = { target ->
            remotePreview = null
            val safe = target.coerceIn(0L, duration)
            if (castActive) {
                if (castIdentity != null && castOwner?.activeMovie?.value?.id == castIdentity) castOwner?.remoteSeek(safe)
            } else onDlnaSeek?.invoke(safe)
            onShowControlsChanged(true)
        },
    )
    LaunchedEffect(remoteSeekAvailable) { if (!remoteSeekAvailable) remotePreview = null }
    if (transportVisible && receiverActive && !remoteSeekAvailable) {
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(start = sidePadding, end = sidePadding, bottom = seekBottomPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (position >= 0L) formatTime(position) else "--:--", color = Color(0xFF5BE39D))
            LinearProgressIndicator(
                progress = { if (duration > 0L && position >= 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                color = Color(0xFF5BE39D),
            )
            Text(if (duration > 0L) formatTime(duration) else "--:--", color = Color(0xFF6FC3FF))
        }
    }
    if (transportVisible && !receiverActive) PlayerSeekDock(
        showSeekPreview = showSeekPreview,
        previewBitmap = previewBitmap,
        previewPosition = previewPosition,
        duration = duration,
        isLandscape = isLandscape,
        isSeekPreviewLarge = isSeekPreviewLarge,
        seekBottomPadding = seekBottomPadding,
        sidePadding = sidePadding,
        scale = scale,
        position = position,
        isDraggingSeekbar = isDraggingSeekbar,
        seed = currentVideoPath.hashCode(),
        bufferedProvider = { if (castActive) position else player.bufferedPosition },
        indexedFractionProvider = { com.sole.cinevault.playback.seekindex.SeekIndexProgress.scannedFraction(currentVideoPath) },
        markers = remember(smartSegmentResult, duration) { seekMarkersFor(smartSegmentResult, duration) },
        onPreviewPositionChanged = { pos ->
            liveFrameJob.value?.cancel()
            onDraggingSeekbarChanged(true)
            onShowSeekPreviewChanged(true)
            onShowControlsChanged(true)
            onShowTopBarChanged(true)
            val bounded = playerBoundedSeekPosition(pos, duration)
            onPositionChanged(bounded)
            onPreviewPositionChanged(bounded)
            // Show the nearest cached frame straight away, then a nearby keyframe.
            // Only a settled seek warrants decoding the closest presentation frame. Older requests are dropped as the finger moves on.
            VideoThumbnailHelper
                .nearestPreviewFrame(previewFrames, bounded)
                ?.let(onPreviewBitmapChanged)
            if (!isStreamMedia) {
                liveFrameJob.value = previewScope.launch {
                    delay(40)
                    val bmp = livePreview.frameAt(bounded)
                    if (bmp != null && isDraggingSeekbarNow() && getPreviewPosition() == bounded) onPreviewBitmapChanged(bmp)
                }
            }
        },
        onSeekCancelled = {
            liveFrameJob.value?.cancel()
            onDraggingSeekbarChanged(false)
            onShowSeekPreviewChanged(false)
            onPositionChanged(player.currentPosition.coerceAtLeast(0))
        },
        onSeekFinished = finish@{ finalPos ->
            if (player.receiverTransport()?.remote == true) return@finish
            liveFrameJob.value?.cancel()
            val safe =
                playerBoundedSeekPosition(finalPos, duration)
            onPositionChanged(safe)
            onPreviewPositionChanged(safe)
            seek(safe)
            onDraggingSeekbarChanged(false)

            val nearest =
                VideoThumbnailHelper.nearestPreviewFrame(
                    previewFrames,
                    safe,
                )
            if (nearest != null) {
                onPreviewBitmapChanged(nearest)
            }
            onShowSeekPreviewChanged(true)

            if (isStreamMedia) {
                liveFrameJob.value = previewScope.launch {
                    delay(playerStreamSeekPreviewHideDelayMs())
                    if (!isDraggingSeekbarNow()) {
                        onShowSeekPreviewChanged(false)
                    }
                }
            } else {
                liveFrameJob.value = previewScope.launch {
                    val bmp = livePreview.frameAt(safe, settled = true)
                    if (bmp != null && getPreviewPosition() == safe) {
                        onPreviewBitmapChanged(bmp)
                    }
                    delay(playerLocalSeekPreviewHideDelayMs())
                    if (!isDraggingSeekbarNow()) {
                        onShowSeekPreviewChanged(false)
                    }
                }
            }

            onShowControlsChanged(true)
            onShowTopBarChanged(true)
        },
    )
}
