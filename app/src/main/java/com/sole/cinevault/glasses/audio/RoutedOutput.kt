package com.sole.cinevault.glasses.audio

import com.sole.cinevault.glasses.capture.RecordingOutput
import android.media.AudioDeviceInfo
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider

/**
 * B13-09: the device the film's own audio track is playing on, reported by Android for that track.
 * The system-wide answers used before (media router, "device for media") don't know about a device
 * CineVault asked for, so they could name the wrong one.
 */
internal object RoutedOutput {
    var device by mutableStateOf<AudioDeviceInfo?>(null)
        private set
    private val main = Handler(Looper.getMainLooper())
    private var tap: RecordingOutput? = null
    fun captureOutput(active: Any): RecordingOutput? = if (player.get() === active) tap else null
    fun allowsRecording(active: Any): Boolean {
        val track = current ?: return false
        return player.get() === active && android.os.Build.VERSION.SDK_INT >= 29 &&
            track.state == AudioTrack.STATE_INITIALIZED &&
            track.audioAttributes.allowedCapturePolicy == android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL
    }
    private var current: AudioTrack? = null

    private var listener: AudioRouting.OnRoutingChangedListener? = null
    private var owner: Any? = null
    private var player = java.lang.ref.WeakReference<Any>(null)

    fun bind(token: Any, active: Any) {
        detach()
        owner = token
        player = java.lang.ref.WeakReference(active)
    }

    private fun detach() {
        listener?.let { current?.removeOnRoutingChangedListener(it) }
        listener = null
        tap?.recording?.valid = false
        tap = null
        current = null
        device = null
    }

    fun follow(token: Any, track: AudioTrack?, capture: RecordingOutput?) {
        main.post {
            if (token !== owner) return@post
            detach()
            if (track == null || track.state == AudioTrack.STATE_UNINITIALIZED) return@post
            tap = capture
            current = track
            val observer = AudioRouting.OnRoutingChangedListener { routing ->
                if (owner === token && current === track) {
                    val routed = routing.routedDevice
                    device = routed
                    com.sole.cinevault.glasses.GlassesTrace.event(
                        "audio track routed kind=" + (routed?.let { actualOutputType(it.type) } ?: "unknown"))
                }
            }
            listener = observer
            track.addOnRoutingChangedListener(observer, main)
            device = track.routedDevice
        }
    }

    fun clear(active: Any) {
        if (player.get() !== active) return
        owner = null
        player.clear()
        detach()
    }
}

/** The player's normal audio output, plus the listener above. Sound itself is untouched. */
@OptIn(UnstableApi::class)
internal class RouteReportingOutputProvider(wrapped: AudioOutputProvider, private val owner: Any) : ForwardingAudioOutputProvider(wrapped) {
    override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput {
        val output = super.getAudioOutput(config)
        val track = (output as? AudioTrackAudioOutput)?.audioTrack
        val capture = track?.takeIf {
            android.os.Build.VERSION.SDK_INT >= 29 && !it.isOffloadedPlayback &&
                it.audioAttributes.allowedCapturePolicy == android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL &&
                it.audioFormat == android.media.AudioFormat.ENCODING_PCM_16BIT &&
                it.sampleRate in listOf(32000, 44100, 48000) && it.channelCount in listOf(1, 2, 6, 8) &&
                it.format.channelMask in listOf(android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.CHANNEL_OUT_STEREO, android.media.AudioFormat.CHANNEL_OUT_5POINT1,
                    android.media.AudioFormat.CHANNEL_OUT_7POINT1_SURROUND)
        }?.let { RecordingOutput(output, it) }
        RoutedOutput.follow(owner, track, capture)
        return capture ?: output
    }
}

/** What the selector says about the two facts it has: what was asked for and what is happening. */
internal fun routeStatus(requested: String?, playingOn: String?): String = when {
    playingOn == null && requested == null -> "Playing on Android's current output"
    playingOn == null -> "Requested $requested · not confirmed by Android yet"
    requested == null || requested == playingOn -> "Playing on $playingOn"
    else -> "Playing on $playingOn · you asked for $requested, and Android hasn't switched"
}
