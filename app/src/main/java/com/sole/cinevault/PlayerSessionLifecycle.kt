package com.sole.cinevault

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.audiofx.AudioFxController
import kotlinx.coroutines.delay
import com.sole.cinevault.library.savePlaybackPosition

@Composable
internal fun PlayerSessionLifecycle(
    context: Context,
    activity: Activity?,
    player: ExoPlayer,
    receiverOwnsPlayback: Boolean,
    videoPath: String,
    isStreamMedia: Boolean,
    audioFxController: AudioFxController,
    onNextRequested: () -> Unit,
    onPreviousRequested: () -> Unit,
    onInitialBrightnessChanged: (Int) -> Unit,
) {
    val appSession by rememberUpdatedState(com.sole.cinevault.glasses.LocalAppGlassesSession.current)
    val remote by rememberUpdatedState(receiverOwnsPlayback)
    val currentNextRequested by rememberUpdatedState(onNextRequested)
    val currentPreviousRequested by rememberUpdatedState(onPreviousRequested)

    LaunchedEffect(player) {
        CineVaultPlayerHolder.currentPlayer = player
        CineVaultPlayerHolder.onNextRequested = { currentNextRequested() }
        CineVaultPlayerHolder.onPreviousRequested = { currentPreviousRequested() }
        audioFxController.attachToPlayer(player)
        audioFxController.startAutoSwitching()

        ContextCompat.startForegroundService(
            context,
            Intent(context, CineVaultPlaybackService::class.java),
        )

        val brightness = try {
            val raw = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
            )
            ((raw / 255f) * 100f).toInt().coerceIn(5, 100)
        } catch (_: Exception) {
            70
        }
        onInitialBrightnessChanged(brightness)
        activity?.enterImmersiveModeForPlayer()
    }

    // Each file has its own sound settings; a file never opened before starts with them off.
    LaunchedEffect(videoPath) {
        audioFxController.bindVideo(videoPath)
    }

    LaunchedEffect(player, videoPath, audioFxController.loudnessNormalizationActive) {
        if (!audioFxController.loudnessNormalizationActive || isStreamMedia) return@LaunchedEffect
        while (player.playbackState != androidx.media3.common.Player.STATE_READY) {
            delay(250L)
        }
        val durationMs = player.duration
        if (durationMs > 0L && durationMs != androidx.media3.common.C.TIME_UNSET) {
            audioFxController.analyzeAndNormalizeLoudnessOnce(videoPath, durationMs)
        }
    }

    DisposableEffect(player) {
        onDispose {
            // The player being disposed owns its original path. A recomposition can already
            // expose the incoming episode through rememberUpdatedState at this point.
            val ended = player.playbackState == androidx.media3.common.Player.STATE_ENDED
            if (canWriteLocalCheckpoint(remote || player.receiverTransport()?.remote == true, ended, isStreamMedia) &&
                player.currentPosition > 0L && player.currentMediaItem != null) {
                savePlaybackPosition(context, videoPath, player.currentPosition)
            }
            // Session-wide hooks belong to whichever player holds the slot. If an incoming player
            // has already taken it (overlapping screens), leave its next/previous bridge, sync
            // offset and foreground service alone; only the outgoing player is released.
            val stillOwner = ownsPlayerSlot(CineVaultPlayerHolder.currentPlayer, player)
            audioFxController.stopAutoSwitching()
            audioFxController.detachFromPlayer(player)
            player.release()
            if (stillOwner) {
                AudioSyncHolder.offsetUs = 0L
                CineVaultPlayerHolder.currentPlayer = null
                CineVaultPlayerHolder.onNextRequested = null
                CineVaultPlayerHolder.onPreviousRequested = null
                context.stopService(Intent(context, CineVaultPlaybackService::class.java))
            } else {
                com.sole.cinevault.glasses.GlassesTrace.event("player released after a newer player took the session")
            }
            if (appSession?.pad != true) activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            try {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } catch (_: Exception) {
            }
            activity?.exitImmersiveModeForPlayer()
        }
    }
}

/** True when [disposing] still holds the one player slot (or nobody does). */
internal fun <P : Any> ownsPlayerSlot(current: P?, disposing: P): Boolean = current == null || current === disposing
