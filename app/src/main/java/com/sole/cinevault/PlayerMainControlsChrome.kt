package com.sole.cinevault

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Dp
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.library.VideoThumbnailHelper
import com.sole.cinevault.segments.SmartSegment
import com.sole.cinevault.segments.SmartSegmentResult

/**
 * Slice 59: main player chrome host.
 *
 * Owns visibility derivation and presentation wiring for the top controls,
 * transient status pills, and the transport/seek cluster extracted in Slice 58.
 * It owns no player state.
 */
@Composable
internal fun BoxScope.PlayerMainControlsChrome(
    cueView: android.view.View?,
    context: Context,
    activity: Activity?,
    player: ExoPlayer,
    haptics: HapticFeedback,
    currentMeta: VideoWithMetadata?,
    currentTitle: String,
    currentVideoPath: String,
    isStreamMedia: Boolean,
    isCurrentTvShow: Boolean,
    isLandscape: Boolean,
    isZoomMode: Boolean,
    screenFit: com.sole.cinevault.glasses.display.ScreenFit,
    onScreenFit: (com.sole.cinevault.glasses.display.ScreenFit) -> Unit,
    takeover: LumenTakeover,
    audioFxActive: Boolean,
    onLockClick: () -> Unit,
    showControls: Boolean,
    isDraggingSeekbar: Boolean,
    isDraggingSeekbarNow: () -> Boolean,
    showAudioSelector: Boolean,
    showSpeedMenu: Boolean,
    showSleepMenu: Boolean,
    showSrtBrowser: Boolean,
    showSeekPreview: Boolean,
    subtitleSettingsVisible: Boolean,
    trackSelectorVisible: Boolean,
    subtitleSearchVisible: Boolean,
    driftDialogVisible: Boolean,
    appearanceStudioVisible: Boolean,
    dialogueSyncArmed: Boolean,
    showSubtitleDock: Boolean,
    showSubtitleBloom: Boolean,
    showDualSubsWindow: Boolean,
    showSubtitleBehaviourWindow: Boolean,
    showSpeechSubtitlePanel: Boolean,
    showSubtitleTranslationPanel: Boolean,
    externalDisplayActive: Boolean,
    autoSubtitleStatus: String,
    playbackSpeed: Float,
    sleepTimerActive: Boolean,
    sleepTimerRemainingMs: Long,
    sleepTimerMinutes: Int,
    topClusterPaddingTop: Dp,
    sidePadding: Dp,
    topIconSize: Dp,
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
    diagnostics: PlaybackDiagnosticsSnapshot,
    hwLabel: String,
    hwNeedsAttention: Boolean,
    hwSoftware: Boolean,
    onHwClick: () -> Unit,
    onBack: () -> Unit,
    playbackNavigationCoordinator: PlaybackNavigationCoordinator,
    playerMenuCloseCoordinator: PlayerMenuCloseCoordinator,
    onShowSpeedMenuChanged: (Boolean) -> Unit,
    onShowSleepMenuChanged: (Boolean) -> Unit,
    onShowControlsChanged: (Boolean) -> Unit,
    onClusterHeightMeasured: (Float) -> Unit,
    onPlayNextEpisode: (VideoWithMetadata) -> Unit,
    onCancelNextEpisode: () -> Unit,
    onPositionChanged: (Long) -> Unit,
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
    dlnaPhase: com.sole.cinevault.network.DlnaSessionOwner.Phase = com.sole.cinevault.network.DlnaSessionOwner.Phase.IDLE,
    dlnaStatus: com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus = com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.UNKNOWN,
) {
    val ownerPhase = castOwner?.state?.let { it.collectAsState().value } ?: com.sole.cinevault.casting.CastSessionOwner.Phase.IDLE
    val receiverStatus = castOwner?.receiverState?.let { it.collectAsState().value?.status }
    val recoveryStatus = castOwner?.recoveryStatus?.let { it.collectAsState().value } ?: com.sole.cinevault.casting.CastSessionOwner.RecoveryStatus.NONE
    val stereoDock = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
        com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY &&
        com.sole.cinevault.glasses.display.ExternalPlayerHudState.perEyeHud
    val subtitleOverlayActive =
        subtitleSettingsVisible ||
            trackSelectorVisible ||
            subtitleSearchVisible ||
            driftDialogVisible ||
            appearanceStudioVisible ||
            dialogueSyncArmed ||
            (showSubtitleDock && !stereoDock && com.sole.cinevault.glasses.PlayerOutput.external == null) ||
            showSubtitleBloom ||
            showDualSubsWindow ||
            showSubtitleBehaviourWindow ||
            showSpeechSubtitlePanel ||
            showSubtitleTranslationPanel

    val mainControlsVisible =
        !subtitleOverlayActive && takeover != LumenTakeover.ALL &&
            shouldShowMainPlayerControls(
                externalDisplayActive = externalDisplayActive,
                showControls = showControls,
                isDraggingSeekbar = isDraggingSeekbar,
                showAudioSelector = showAudioSelector,
                showSubtitleSettings = subtitleSettingsVisible,
                showTrackSelector = trackSelectorVisible,
                showDriftDialog = driftDialogVisible,
                showAppearanceStudio = appearanceStudioVisible,
                dialogueSyncArmed = dialogueSyncArmed,
                showSpeedMenu = showSpeedMenu,
                showSleepMenu = showSleepMenu,
                showSubtitleSearch = subtitleSearchVisible,
                isInPipMode = CineVaultPlayerHolder.isInPipMode,
            )

    // Reserve the same transport footprint for both eyes. Leave cue timing, styling,
    // and saved vertical positioning alone and release the inset with this HUD.
    val measuredInset = androidx.compose.runtime.remember(cueView, stereoDock, mainControlsVisible) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val transportInset = with(androidx.compose.ui.platform.LocalDensity.current) {
        (bottomDockPadding + playButton * 1.08f + Dp(14f * scale + 8f)).roundToPx()
    }
    if (mainControlsVisible && !showSeekPreview && !isDraggingSeekbar && cueView != null) {
        androidx.compose.runtime.DisposableEffect(cueView, transportInset, measuredInset.intValue) {
            val bottom = cueView.paddingBottom
            fun reserve(px: Int) = cueView.setPadding(cueView.paddingLeft, cueView.paddingTop, cueView.paddingRight, px)
            reserve(maxOf(bottom, transportInset, measuredInset.intValue))
            onDispose { reserve(bottom) }
        }
    }

    val nativeStereoControls =
        com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
            com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY &&
            com.sole.cinevault.glasses.display.GlassesDisplay3d.active &&
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.perEyeHud

    PlayerControlsVisibilityShell(
        visible = mainControlsVisible,
        duplicateEyes = nativeStereoControls,
    ) {
        val projected = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
            com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY
        val subtitleActive = subtitleSettingsVisible || trackSelectorVisible || subtitleSearchVisible ||
            driftDialogVisible || appearanceStudioVisible
        val screenH = with(androidx.compose.ui.platform.LocalDensity.current) {
            androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp()
        }
        PlayerTopControlCluster(
            isLandscape = isLandscape,
            topRowVisible = !showSeekPreview,
            topClusterPaddingTop = topClusterPaddingTop,
            sidePadding = sidePadding,
            // A window along the bottom of an upright phone takes the place of the transport bar.
            bottomReserve = if (takeover == LumenTakeover.TRANSPORT) screenH * 0.46f + Dp(16f)
                else seekBottomPadding + Dp(if (isLandscape) 34f else 44f),
            currentMeta = currentMeta,
            title = currentTitle,
            fileName = currentVideoPath.substringAfterLast('/'),
            diagnostics = diagnostics,
            onClusterHeightMeasured = onClusterHeightMeasured,
            studios = { width, itemsMaxHeight ->
                StudiosPillGroup(
                    isLandscape = isLandscape,
                    width = width,
                    itemsMaxHeight = itemsMaxHeight,
                    ownerPhase = ownerPhase,
                    receiverStatus = receiverStatus,
                    recoveryStatus = recoveryStatus,
                    dlnaPhase = dlnaPhase,
                    dlnaStatus = dlnaStatus,
                    onPictureClick = {
                        val picture = com.sole.cinevault.picture.PictureEnhanceRegistry.current
                        val wasOpen = picture?.panelOpen == true
                        playerMenuCloseCoordinator.closeAll()
                        if (!wasOpen) picture?.togglePanel()
                        onShowControlsChanged(true)
                    },
                    onConnectClick = {
                        val wasOpen = PlayerConnectUi.visible
                        playerMenuCloseCoordinator.closeAll()
                        PlayerConnectUi.visible = !wasOpen
                        onShowControlsChanged(true)
                    },
                    onStereoClick = {
                        val picture = com.sole.cinevault.picture.PictureEnhanceRegistry.current
                        val wasOpen = picture?.stereoOpen == true
                        playerMenuCloseCoordinator.closeAll()
                        picture?.stereoOpen = !wasOpen
                        onShowControlsChanged(true)
                    },
                    onCaptureClick = {
                        val capture = com.sole.cinevault.glasses.capture.GlassesCapture
                        playerMenuCloseCoordinator.closeAll()
                        capture.page = com.sole.cinevault.glasses.capture.CapturePage.STUDIO
                        capture.open = true
                    },
                    audioActive = showAudioSelector,
                    onAudioClick = { tab ->
                        val wasOpen = showAudioSelector && AudioWindowState.tab == tab
                        playerMenuCloseCoordinator.closeAll()
                        AudioWindowState.tab = tab
                        onShowAudioSelectorChanged(!wasOpen)
                        onShowControlsChanged(true)
                        onMenuTouch()
                    },
                    onAudioCenterMeasured = onAudioCenterMeasured,
                    audioFxActive = audioFxActive,
                    onAudioFxClick = onAudioFxClick,
                    isPlaying = isPlaying,
                    subtitleActive = subtitleActive,
                    isStreamMedia = isStreamMedia,
                    onSubtitleClick = onSubtitleClick,
                    onSubtitleLongClick = onSubtitleLongClick,
                    onSubtitleCenterMeasured = onSubtitleCenterMeasured,
                )
            },
            leftPills = { sizes, itemsMaxHeight ->
                PlaybackPillGroup(
                    isLandscape = isLandscape,
                    width = sizes.playback,
                    itemsMaxHeight = itemsMaxHeight,
                    hwLabel = hwLabel,
                    hwNeedsAttention = hwNeedsAttention,
                    hwSoftware = hwSoftware,
                    onHwClick = onHwClick,
                    autoPlayEnabled = autoPlayEnabled,
                    onToggleAutoplay = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val enabled = !autoPlayEnabled
                        onAutoPlayEnabledChanged(enabled)
                        onShowControlsChanged(true)
                        CineVaultToast.show(context, if (enabled) "Autoplay on" else "Autoplay off")
                    },
                    playbackSpeed = playbackSpeed,
                    showSpeedMenu = showSpeedMenu,
                    onSpeedClick = {
                        val wasOpen = showSpeedMenu
                        playerMenuCloseCoordinator.closeAll()
                        onShowSpeedMenuChanged(!wasOpen)
                        onShowControlsChanged(true)
                    },
                    sleepTimerActive = sleepTimerActive,
                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                    sleepTimerMinutes = sleepTimerMinutes,
                    showSleepMenu = showSleepMenu,
                    onSleepClick = {
                        val wasOpen = showSleepMenu
                        playerMenuCloseCoordinator.closeAll()
                        onShowSleepMenuChanged(!wasOpen)
                        onShowControlsChanged(true)
                    },
                    onPipClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val actions =
                                buildPipActions(context, player.isPlaying)
                            activity?.enterPictureInPictureMode(
                                PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .setActions(actions)
                                    .build()
                            )
                        }
                    },
                    onLockClick = {
                        playerMenuCloseCoordinator.closeAll()
                        PlayerRailState.close()
                        onLockClick()
                    },
                )
                if (projected) GlassesPillGroup(
                    isLandscape = isLandscape,
                    width = if (sizes.iconOnly) Dp(56f) else Dp(164f),
                    itemsWidth = Dp(176f),
                    itemsMaxHeight = itemsMaxHeight,
                    iconOnly = sizes.iconOnly,
                    onOpenPanel = { panel ->
                        val wasOpen = GlassesPanelState.open == panel
                        playerMenuCloseCoordinator.closeAll()
                        GlassesPanelState.open = if (wasOpen) null else panel
                        onShowControlsChanged(true)
                    },
                )
            },
        )

        PlayerTransientStatusPills(
            autoSubtitleStatus = autoSubtitleStatus,
            showSeekPreview = showSeekPreview,
            isLandscape = isLandscape,
            isZoomMode = isZoomMode,
        )

        PlayerTransportAndSmartControls(
            transportVisible = takeover == LumenTakeover.NONE,
            screenFit = if (projected) com.sole.cinevault.glasses.display.ExternalViewportSessionState.fit else screenFit,
            onScreenFit = { fit ->
                if (!projected) onScreenFit(fit)
                else if (fit == com.sole.cinevault.glasses.display.ScreenFit.AUTO) com.sole.cinevault.glasses.display.ExternalViewportSessionState.reset()
                else com.sole.cinevault.glasses.display.ExternalViewportSessionState.select(fit, com.sole.cinevault.glasses.display.GlassesDisplay3d.active)
                onShowControlsChanged(true)
            },
            onDockTop = { top ->
                if (cueView != null && cueView.isAttachedToWindow) {
                    val xy = IntArray(2)
                    cueView.getLocationInWindow(xy)
                    // Use the actual window coordinates even on flat external output.
                    // Preserve room for multiline cues on short displays.
                    val gap = (8 * cueView.resources.displayMetrics.density).toInt()
                    measuredInset.intValue = (xy[1] + cueView.height - top + gap)
                        .coerceIn(0, cueView.height * 2 / 3)
                }
            },
            context = context,
            player = player,
            haptics = haptics,
            currentVideoPath = currentVideoPath,
            isStreamMedia = isStreamMedia,
            isCurrentTvShow = isCurrentTvShow,
            isLandscape = isLandscape,
            subtitleOverlayActive = subtitleOverlayActive,
            showAudioSelector = showAudioSelector,
            showSpeedMenu = showSpeedMenu,
            showSleepMenu = showSleepMenu,
            showSrtBrowser = showSrtBrowser,
            showSeekPreview = showSeekPreview,
            isDraggingSeekbar = isDraggingSeekbar,
            isDraggingSeekbarNow = isDraggingSeekbarNow,
            showNextEpisodeOverlay = showNextEpisodeOverlay,
            pendingNextEpisode = pendingNextEpisode,
            nextEpisodeCountdown = nextEpisodeCountdown,
            activeSmartSegment = activeSmartSegment,
            exactSceneSegment = exactSceneSegment,
            creditsSegment = creditsSegment,
            smartSegmentResult = smartSegmentResult,
            position = position,
            duration = duration,
            previewBitmap = previewBitmap,
            previewPosition = previewPosition,
            getPreviewPosition = getPreviewPosition,
            isSeekPreviewLarge = isSeekPreviewLarge,
            previewFrames = previewFrames,
            sidePadding = sidePadding,
            bottomDockPadding = bottomDockPadding,
            seekBottomPadding = seekBottomPadding,
            scale = scale,
            smallButton = smallButton,
            playButton = playButton,
            isPlaying = isPlaying,
            isVideoEnded = isVideoEnded,
            showPrevNextButtons = showPrevNextButtons,
            hasNextVideo = hasNextVideo,
            autoPlayEnabled = autoPlayEnabled,
            showSubtitleActive =
                subtitleSettingsVisible ||
                    trackSelectorVisible ||
                    subtitleSearchVisible ||
                    driftDialogVisible ||
                    appearanceStudioVisible,
            onBack = onBack,
            playbackNavigationCoordinator = playbackNavigationCoordinator,
            playerMenuCloseCoordinator = playerMenuCloseCoordinator,
            onPlayNextEpisode = onPlayNextEpisode,
            onCancelNextEpisode = onCancelNextEpisode,
            onPositionChanged = onPositionChanged,
            onShowControlsChanged = onShowControlsChanged,
            onShowTopBarChanged = onShowTopBarChanged,
            onVideoEndedChanged = onVideoEndedChanged,
            onAutoPlayEnabledChanged = onAutoPlayEnabledChanged,
            onShowAudioSelectorChanged = onShowAudioSelectorChanged,
            onMenuTouch = onMenuTouch,
            onAudioCenterMeasured = onAudioCenterMeasured,
            onAudioFxClick = onAudioFxClick,
            onSubtitleClick = onSubtitleClick,
            onSubtitleLongClick = onSubtitleLongClick,
            onSubtitleCenterMeasured = onSubtitleCenterMeasured,
            onDraggingSeekbarChanged = onDraggingSeekbarChanged,
            onShowSeekPreviewChanged = onShowSeekPreviewChanged,
            onPreviewPositionChanged = onPreviewPositionChanged,
            onPreviewBitmapChanged = onPreviewBitmapChanged,
            castOwner = castOwner,
            castActive = castActive,
            onDlnaPlayPause = onDlnaPlayPause,
            onDlnaSeek = onDlnaSeek,
            onCastNext = onCastNext,
            hasCastPrevious = hasCastPrevious,
            onCastPrevious = onCastPrevious,
        )
    }
}
