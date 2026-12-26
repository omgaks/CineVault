package com.sole.cinevault.glasses.audio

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
    private var current: AudioTrack? = null

    fun follow(track: AudioTrack) {
        val listener = AudioRouting.OnRoutingChangedListener { routing ->
            val routed = routing.routedDevice
            if (current !== track || routed == null || routed.id == device?.id) return@OnRoutingChangedListener
            device = routed
            com.sole.cinevault.glasses.GlassesTrace.event("audio track routed kind=${actualOutputType(routed.type)}")
        }
        main.post { current = track }
        track.addOnRoutingChangedListener(listener, main)
    }

    /** The next film's track may already be followed, so only the shown device is forgotten. */
    fun clear() { device = null }
}

/** The player's normal audio output, plus the listener above. Sound itself is untouched. */
@OptIn(UnstableApi::class)
internal class RouteReportingOutputProvider(wrapped: AudioOutputProvider) : ForwardingAudioOutputProvider(wrapped) {
    override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput {
        val output = super.getAudioOutput(config)
        (output as? AudioTrackAudioOutput)?.let { RoutedOutput.follow(it.audioTrack) }
        return output
    }
}

/** What the selector says about the two facts it has: what was asked for and what is happening. */
internal fun routeStatus(requested: String?, playingOn: String?): String = when {
    playingOn == null && requested == null -> "Playing on Android's current output"
    playingOn == null -> "Requested $requested · not confirmed by Android yet"
    requested == null || requested == playingOn -> "Playing on $playingOn"
    else -> "Playing on $playingOn · you asked for $requested, and Android hasn't switched"
}
