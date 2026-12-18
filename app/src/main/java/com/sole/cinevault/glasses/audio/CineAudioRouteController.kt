package com.sole.cinevault.glasses.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Applies D13 routing to the canonical ExoPlayer only.
 *
 * Media3 exposes preferred audio-device routing on ExoPlayer on supported
 * Android versions. A null preference returns ownership to Android.
 */
internal class CineAudioRouteController(
    private val context: Context,
    private val player: ExoPlayer,
) {
    private var headphones: Int? = null

    fun refresh(added: Array<out AudioDeviceInfo>, initial: Boolean) {
        val devices = AndroidAudioRouteDiscovery.discover(context)
        val newIds = if (initial) emptySet() else added.map { it.id }.toSet()
        headphones = hotPlugHeadphones(devices, newIds, headphones)
        apply(true)
    }

    fun apply(glassesSessionActive: Boolean): CineAudioRouteDecision {
        val devices = AndroidAudioRouteDiscovery.discover(context)
        val decision = headphones?.takeIf { glassesSessionActive }?.let {
            CineAudioRouteDecision(it, CineAudioRouteReason.SYSTEM_EXTERNAL_FALLBACK)
        } ?: CineAudioRoutePolicy.decide(devices, glassesSessionActive)
        com.sole.cinevault.glasses.GlassesTrace.event("audio preference=${decision.reason} device=${decision.preferredDeviceId}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val device = decision.preferredDeviceId?.let {
                AndroidAudioRouteDiscovery.findOutput(context, it)
            }
            player.setPreferredAudioDevice(device)
        }

        return decision
    }

    fun releaseToSystem() {
        headphones = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            player.setPreferredAudioDevice(null)
        }
    }
}
