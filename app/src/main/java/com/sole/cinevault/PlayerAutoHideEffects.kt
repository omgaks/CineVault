package com.sole.cinevault

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

@Composable
internal fun PlayerAutoHideEffects(
    showControls: Boolean,
    showTopBar: Boolean,
    controlsLocked: Boolean,
    lockButtonVisibleWhileLocked: Boolean,
    isDraggingSeekbar: Boolean,
    showAudioSelector: Boolean,
    showSpeedMenu: Boolean,
    showSleepMenu: Boolean,
    showSrtBrowser: Boolean,
    menuTouchKey: Int,
    brightnessGestureKey: Int,
    volumeGestureKey: Int,
    coreUi: SubtitleCoreUiState,
    trackUi: SubtitleTrackSelectionState,
    searchUi: SubtitleAcquisitionUiState,
    driftUi: DriftCorrectionState,
    studioUi: SubtitleStudioUiState,
    onHideControls: () -> Unit,
    onHideTopBar: () -> Unit,
    onHideLockedButton: () -> Unit,
    onHideAudioSelector: () -> Unit,
    onHideSpeedMenu: () -> Unit,
    onHideSleepMenu: () -> Unit,
    onHideSrtBrowser: () -> Unit,
    onHideBrightnessHud: () -> Unit,
    onHideVolumeHud: () -> Unit,
    showSubtitleDock: Boolean,
    showSubtitleBloom: Boolean,
    showDualSubsWindow: Boolean,
    onHideSubtitleDock: () -> Unit,
    onHideSubtitleBloom: () -> Unit,
    onHideDualSubsWindow: () -> Unit,
    externalInteractionKey: Int = 0,
) {
    val glassesSession = com.sole.cinevault.glasses.LocalAppGlassesSession.current
    val projected = glassesSession?.active == true
    // A Studio or window open on the glasses keeps the controls (WP6); on the tablet the
    // existing menu rules below decide.
    // Audio Output lives with the controls too: hiding them would close it after a few seconds.
    val glassesPanelOpen = projected && (com.sole.cinevault.glasses.PlayerOutput.panelOpen ||
        (glassesSession?.audioOpen == true && glassesSession.outputProjected))
    // Controls and top bar hide after inactivity on the tablet and on the glasses alike.
    run {
        LaunchedEffect(
            glassesPanelOpen,
            showControls,
            showAudioSelector,
            coreUi.showSettings,
            trackUi.showSelector,
            searchUi.showSearch,
            showSpeedMenu,
            showSleepMenu,
            showSrtBrowser,
            isDraggingSeekbar,
            externalInteractionKey,
            PlayerRailState.open,
            PlayerRailState.sizes,
            menuTouchKey,
        ) {
            val anyMenuOpen = showAudioSelector || coreUi.showSettings || trackUi.showSelector ||
                searchUi.showSearch || driftUi.showDialog || coreUi.showAppearanceStudio ||
                coreUi.dialogueSyncArmed || showSpeedMenu ||
                showSleepMenu || showSrtBrowser
            if (showControls && com.sole.cinevault.glasses.controlsMayAutoHide(isDraggingSeekbar, anyMenuOpen, glassesPanelOpen)) {
                delay(9000)
                if (com.sole.cinevault.glasses.controlsMayAutoHide(isDraggingSeekbar, anyMenuOpen, glassesPanelOpen)) onHideControls()
            }
        }

        LaunchedEffect(controlsLocked, lockButtonVisibleWhileLocked) {
            if (controlsLocked && lockButtonVisibleWhileLocked) {
                delay(9000)
                onHideLockedButton()
            }
        }

        LaunchedEffect(
            glassesPanelOpen,
            externalInteractionKey,
            showTopBar,
            showAudioSelector,
            coreUi.showSettings,
            trackUi.showSelector,
            searchUi.showSearch,
            showSpeedMenu,
            showSleepMenu,
            showSrtBrowser,
            isDraggingSeekbar,
            PlayerRailState.open,
            PlayerRailState.sizes,
            menuTouchKey,
        ) {
            val anyMenuOpen = showAudioSelector || coreUi.showSettings || trackUi.showSelector ||
                searchUi.showSearch || driftUi.showDialog || coreUi.showAppearanceStudio ||
                coreUi.dialogueSyncArmed || showSpeedMenu ||
                showSleepMenu || showSrtBrowser
            if (showTopBar && com.sole.cinevault.glasses.controlsMayAutoHide(isDraggingSeekbar, anyMenuOpen, glassesPanelOpen)) {
                delay(9000)
                if (com.sole.cinevault.glasses.controlsMayAutoHide(isDraggingSeekbar, anyMenuOpen, glassesPanelOpen)) onHideTopBar()
            }
        }
    }
    // Menus close by themselves only on the tablet: projected Studios stay open while in use.
    if (com.sole.cinevault.glasses.allowMenuTimeout(projected)) {

        LaunchedEffect(showAudioSelector, menuTouchKey) {
            if (showAudioSelector) {
                delay(20000)
                onHideAudioSelector()
            }
        }
        LaunchedEffect(coreUi.showSettings, studioUi.menuTouchKey) {
            if (coreUi.showSettings) {
                delay(9000)
                coreUi.showSettings = false
            }
        }
        LaunchedEffect(showSrtBrowser) {
            if (showSrtBrowser) {
                delay(20000)
                onHideSrtBrowser()
            }
        }
        LaunchedEffect(showSpeedMenu) {
            if (showSpeedMenu) {
                delay(20000)
                onHideSpeedMenu()
            }
        }
        LaunchedEffect(showSleepMenu) {
            if (showSleepMenu) {
                delay(20000)
                onHideSleepMenu()
            }
        }
    }
    LaunchedEffect(brightnessGestureKey) {
        if (brightnessGestureKey > 0) {
            delay(1400)
            onHideBrightnessHud()
        }
    }
    LaunchedEffect(volumeGestureKey) {
        if (volumeGestureKey > 0) {
            delay(1400)
            onHideVolumeHud()
        }
    }

    // Subtitle floating surfaces are intentionally NOT auto-hidden.
    // They are working tools, not transient notifications: a timer that
    // closes them while the user is reading, dragging or adjusting a
    // control makes the Studio feel broken. They close explicitly from
    // the player surface/back actions instead.

}
