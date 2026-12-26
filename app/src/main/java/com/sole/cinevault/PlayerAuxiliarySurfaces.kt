package com.sole.cinevault

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.sole.cinevault.glasses.display.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.media3.exoplayer.ExoPlayer

/**
 * Slice 64: presentation host for auxiliary playback surfaces.
 *
 * Mutable state remains owned by VideoPlayerScreen. This host only groups
 * subtitle gesture handling, transient playback/status overlays, and the
 * speed/sleep menus that sit above the video surface.
 */
@Composable
internal fun BoxScope.PlayerAuxiliarySurfaces(
    player: ExoPlayer,
    haptics: HapticFeedback,
    isStreamMedia: Boolean,
    bottomDockPadding: Dp,
    playButtonSize: Dp,
    coreUi: SubtitleCoreUiState,
    appearanceUi: SubtitleAppearanceUiState,
    studioUi: SubtitleStudioUiState,
    isLandscape: Boolean,
    hudSize: Dp,
    showBrightnessCircle: Boolean,
    brightnessPercent: Int,
    showVolumeCircle: Boolean,
    volumePercent: Int,
    edgeSwipeHint: String,
    showGlassesConnectedHint: Boolean,
    showBufferingSpinner: Boolean,
    stuckBufferingHint: Boolean,
    stallRecoveryOffered: Boolean = false,
    onStallRetry: () -> Unit = {},
    playerErrorMessage: String?,
    sleepTimerActive: Boolean,
    sleepTimerRemainingMs: Long,
    translationSuccessLanguage: String?,
    translationSuccessBottomPadding: Dp,
    showSpeedMenu: Boolean,
    showSleepMenu: Boolean,
    playbackSpeed: Float,
    sleepTimerMinutes: Int,
    topClusterPaddingTop: Dp,
    clusterHeightPx: Float,
    sidePadding: Dp,
    smallMenuWidth: Dp,
    smallMenuMaxHeight: Dp,
    onShowControls: () -> Unit,
    onBack: () -> Unit,
    retryWithoutFx: Boolean,
    onRetry: () -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onDismissSpeedMenu: () -> Unit,
    onSleepSelected: (Int) -> Unit,
    onDismissSleepMenu: () -> Unit,
) {
    val layers: @Composable BoxScope.() -> Unit = {
        PlayerSubtitleGestureOverlay(
            player = player,
            haptics = haptics,
            isStreamMedia = isStreamMedia,
            bottomDockPadding = bottomDockPadding,
            playButtonSize = playButtonSize,
            coreUi = coreUi,
            appearanceUi = appearanceUi,
            studioUi = studioUi,
            onShowControls = onShowControls,
        )

        PlayerPlaybackStatusOverlays(
            isLandscape = isLandscape,
            hudSize = hudSize,
            showBrightnessCircle = showBrightnessCircle,
            brightnessPercent = brightnessPercent,
            showVolumeCircle = showVolumeCircle,
            volumePercent = volumePercent,
            edgeSwipeHint = edgeSwipeHint,
            showGlassesConnectedHint = showGlassesConnectedHint,
            showBufferingSpinner = showBufferingSpinner,
            stuckBufferingHint = stuckBufferingHint,
            stallRecoveryOffered = stallRecoveryOffered,
            onStallRetry = onStallRetry,
            playerErrorMessage = playerErrorMessage,
            sleepTimerActive = sleepTimerActive,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            translationSuccessLanguage = translationSuccessLanguage,
            translationSuccessBottomPadding = translationSuccessBottomPadding,
            onBack = onBack,
            retryWithoutFx = retryWithoutFx,
            onRetry = onRetry,
        )

        // Speed / Sleep menus are drawn from VideoPlayerScreen, AFTER the "tap outside" dismiss layer.
        // Drawn here they sat underneath it, so the dismiss layer swallowed every tap and scroll.
    }
    if (LocalCineVaultRenderDestination.current == CineVaultRenderDestination.EXTERNAL_DISPLAY &&
        GlassesDisplay3d.active && ExternalPlayerHudState.perEyeHud) {
        ExternalFlatControlsLayer(duplicateEyes = true) {
            Box(Modifier.fillMaxSize(), content = layers)
        }
    } else layers()
}
