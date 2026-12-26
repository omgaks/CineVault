package com.sole.cinevault

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.sole.cinevault.glasses.ExternalDisplayInfo
import com.sole.cinevault.glasses.LocalAppGlassesSession
import com.sole.cinevault.glasses.rememberExternalDisplayState
import com.sole.cinevault.glasses.audio.CineAudioRouteController
import kotlinx.coroutines.delay

@Stable
@UnstableApi
class PlayerGlassesMode(
    val display: ExternalDisplayInfo,
    val showConnectedHint: Boolean,
    val sharedExternalActive: Boolean,
    val disableSession: () -> Unit,
) {
    val isConnected: Boolean get() = display.isConnected
    val isActive: Boolean get() = sharedExternalActive
}

/**
 * D13-S3 — canonical audio routing follows the shared glasses lifecycle.
 *
 * Use the host player even during the interval between external and local views.
 *
 * active external session -> apply glasses routing policy
 * inactive/disconnected/disposed -> return routing ownership to Android
 */
@OptIn(UnstableApi::class)
@Composable
fun rememberPlayerGlassesMode(
    canonicalPlayer: ExoPlayer,
    remoteOutput: String?,
    syncMs: Int,
    adjust: (Int) -> Unit,
    localPlayerView: PlayerView?,
    onBoundPlayerViewChanged: (PlayerView?) -> Unit,
): PlayerGlassesMode {
    val context = LocalContext.current
    val activity = context.findCineActivity()
    // The glasses session now belongs to the whole app (see AppGlassesSession), so
    // opening a film never starts or restarts it; the player just joins it.
    val appSession = LocalAppGlassesSession.current
    val externalDisplay = appSession?.display ?: rememberExternalDisplayState().value

    var showConnectedHint by remember { mutableStateOf(false) }

    val sharedExternalActive = appSession?.active == true
    LaunchedEffect(sharedExternalActive) {
        showConnectedHint = sharedExternalActive
        if (sharedExternalActive) delay(playerGlassesConnectedHintDurationMs())
        showConnectedHint = false
    }

    LaunchedEffect(localPlayerView) {
        localPlayerView?.let(onBoundPlayerViewChanged)
    }

    // Never derive audio ownership from a transient video surface.
    val audioRouteController = remember(context, canonicalPlayer) {
        CineAudioRouteController(context, canonicalPlayer)
    }
    androidx.compose.runtime.SideEffect {
        audioRouteController.syncMs = syncMs
        audioRouteController.adjust = adjust
    }
    LaunchedEffect(audioRouteController, sharedExternalActive, remoteOutput) {
        audioRouteController.bind(sharedExternalActive, remoteOutput)
    }
    DisposableEffect(appSession, audioRouteController) {
        appSession?.output = audioRouteController
        onDispose { if (appSession?.output === audioRouteController) appSession?.output = null }
    }
    DisposableEffect(audioRouteController) {
        val manager = context.getSystemService(android.media.AudioManager::class.java)
        var live = true
        var initial = true
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(devices: Array<out android.media.AudioDeviceInfo>) {
                if (!live) return
                audioRouteController.refresh(devices, initial)
                initial = false
            }
            override fun onAudioDevicesRemoved(devices: Array<out android.media.AudioDeviceInfo>) {
                if (live) audioRouteController.refresh(emptyArray(), false)
            }
        }
        manager?.registerAudioDeviceCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose {
            live = false
            manager?.unregisterAudioDeviceCallback(callback)
            audioRouteController.releaseToSystem()
        }
    }

    return PlayerGlassesMode(
        display = externalDisplay,
        showConnectedHint = showConnectedHint,
        sharedExternalActive = sharedExternalActive,
        disableSession = { appSession?.disable?.invoke() },
    )
}
