package com.sole.cinevault.glasses.audio

import android.content.Context
import android.media.AudioDeviceInfo
import androidx.compose.runtime.*
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.glasses.GlassesTrace

/** Owned by the host player. Presentation rebinding does not invalidate a live manual choice. */
internal class CineAudioRouteController(private val context: Context, private val player: ExoPlayer) {
    var outputs by mutableStateOf(emptyList<CineAudioRouteDevice>())
        private set
    var manual by mutableStateOf<CineAudioRouteDevice?>(null)
        private set
    var feedback by mutableStateOf("")
        private set
    var receiver by mutableStateOf<String?>(null)
        private set
    var syncMs by mutableIntStateOf(0)
    var adjust: (Int) -> Unit = {}
    private var headphones: Int? = null
    private var glasses = false
    private var live = false
    private var applied: Int? = null

    fun bind(projected: Boolean, remote: String?) {
        live = true
        glasses = projected
        receiver = remote
        refresh(emptyArray(), true)
    }

    fun refresh(added: Array<out AudioDeviceInfo>, initial: Boolean) {
        if (!live) return
        outputs = AndroidAudioRouteDiscovery.discover(context).filter { it.isSink }
        headphones = hotPlugHeadphones(outputs, if (initial) emptySet() else added.map { it.id }.toSet(), headphones)
        if (manual != null && retainedOutput(manual, outputs) == null) {
            manual = null
            feedback = "Output disconnected · automatic routing restored"
            GlassesTrace.event("audio output removed · automatic fallback")
        }
        route()
    }

    fun choose(device: CineAudioRouteDevice?) {
        if (!live || receiver != null) return
        if (device != null && retainedOutput(device, outputs) == null) {
            feedback = "Output no longer available"
            return
        }
        manual = device
        feedback = if (device == null) "Automatic routing requested" else "Preference requested · Android controls delivery"
        route()
    }

    private fun route() {
        val id = resolveOutput(outputs, glasses, manual, headphones, receiver != null)
        if (id == applied) return
        val sink = id?.let { AndroidAudioRouteDiscovery.findOutput(context, it) }
        if (id != null && sink == null) {
            manual = null
            feedback = "Output unavailable · using system routing"
        }
        try {
            player.setPreferredAudioDevice(sink)
            applied = sink?.id
            GlassesTrace.event("audio request kind=${outputs.find { it.id == applied }?.kind ?: "system"} remote=${receiver != null}")
        } catch (_: SecurityException) {
            feedback = "Android denied this output preference"
            manual = null
        }
    }

    fun releaseToSystem() {
        live = false
        adjust = {}
        headphones = null
        if (applied != null) player.setPreferredAudioDevice(null)
        applied = null
    }
}
