package com.sole.cinevault.glasses

import androidx.compose.runtime.*
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.audiofx.AudioFxController
import com.sole.cinevault.picture.PictureEnhanceController
import com.sole.cinevault.glasses.display.ExternalPlayerHudState
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import kotlinx.coroutines.delay

/** Main thread only. The provider is removed with the corresponding playback owner. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal object LabMeter {
    var read: ((ExoPlayer) -> ByteArray?)? = null
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun PlaybackTrace(player: ExoPlayer, key: String, picture: PictureEnhanceController, audio: AudioFxController) {
    val id = remember(player, key) { java.util.UUID.randomUUID().toString().take(8) }
    val external = LocalAppGlassesSession.current?.active == true
    val recording = com.sole.cinevault.glasses.capture.GlassesCapture.active
    DisposableEffect(id) {
        LabMeter.read = { owner ->
            if (owner === player && player.isPlaying) audio.liveLabWave(player.audioSessionId) else null
        }
        GlassesTrace.playback = id
        GlassesTrace.event("playback owner created")
        onDispose {
            if (GlassesTrace.playback == id) {
                LabMeter.read = null
                GlassesTrace.event("playback owner disposed")
                GlassesTrace.playback = "-"
            }
        }
    }
    LaunchedEffect(id, external, recording, audio.attachedSessionId, ExternalPlayerHudState.sourceMode, ExternalPlayerHudState.swapAvailable, ExternalPlayerHudState.fullFrame3d, StereoModePrefs.swapEyesSelected) {
        var previous = picture.processedFrames
        while (true) {
            val format = player.videoFormat
            val size = player.videoSize
            val mode = ExternalPlayerHudState.sourceMode
            val layout = com.sole.cinevault.glasses.stereo.EyePresentation(
                mode, external && ExternalPlayerHudState.fullFrame3d, ExternalPlayerHudState.swapAvailable)
            val eye = layout.sourceEye(format?.width ?: size.width, format?.height ?: size.height)
            val frames = picture.processedFrames
            val viewport = com.sole.cinevault.glasses.display.ExternalViewportSessionState
            val transform = viewport.gpuTransform()
            GlassesTrace.event("external=$external state=${player.playbackState} intent=${player.playWhenReady} " +
                "positionMs=${player.currentPosition} source=${format?.width}x${format?.height} fps=${format?.frameRate} " +
                "bitrate=${format?.bitrate} decoded=${size.width}x${size.height} mode=$mode sourceEye=${eye.first}x${eye.second} packed=${layout.dual} " +
                "fit=${viewport.fit} scale=${transform.scale} offset=${transform.panX},${transform.panY} targetAspect=${viewport.outputAspect} " +
                "swap=${layout.canSwap && StereoModePrefs.swapEyesSelected} preset=${picture.settings.preset} " +
                "shaderFramesDelta=${frames - previous} audioSession=${audio.attachedSessionId} ${audio.pathStatus()}")
            previous = frames
            if (!external) break
            delay(if (GlassesTrace.collecting) 2000 else 10000)
        }
    }
}
