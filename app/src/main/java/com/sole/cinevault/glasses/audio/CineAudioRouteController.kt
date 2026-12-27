package com.sole.cinevault.glasses.audio

import android.content.Context
import android.media.AudioDeviceInfo
import androidx.compose.runtime.*
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.glasses.GlassesTrace

/** Owned by the host player. Presentation rebinding does not invalidate a live manual choice. */
internal class CineAudioRouteController(
    private val devices: () -> List<CineAudioRouteDevice>,
    private val request: (Int?) -> Int?,
    private val trace: (String) -> Unit,
    private val released: () -> Unit = {},
) {
    constructor(context: Context, player: ExoPlayer) : this(
        { AndroidAudioRouteDiscovery.discover(context) },
        { id ->
            val sink = id?.let { AndroidAudioRouteDiscovery.findOutput(context, it) }
            player.setPreferredAudioDevice(sink)
            sink?.id
        },
        { GlassesTrace.event(it) },
        { RoutedOutput.clear(player) },
    )
    /** What CineVault last asked Android for, or null while the system decides. */
    val requested: CineAudioRouteDevice? get() = outputs.find { it.id == appliedId }
    private var appliedId by mutableStateOf<Int?>(null)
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
    private var applied: Int?
        get() = appliedId
        set(value) { appliedId = value }

    fun bind(projected: Boolean, remote: String?) {
        live = true
        glasses = projected
        receiver = remote
        refresh(emptyArray(), true)
    }

    fun refresh(added: Array<out AudioDeviceInfo>, initial: Boolean) {
        if (!live) return
        outputs = devices().filter { it.isSink }.distinctBy { it.id }
        headphones = hotPlugHeadphones(outputs, if (initial) emptySet() else added.map { it.id }.toSet(), headphones)
        if (manual != null && retainedOutput(manual, outputs) == null) {
            manual = null
            feedback = "Output disconnected · automatic routing restored"
            trace("audio output removed · automatic fallback")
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
        feedback = if (device == null) "Automatic routing requested" else ""
        route()
    }

    private fun route() {
        val id = resolveOutput(outputs, glasses, manual, headphones, receiver != null)
        if (id == applied) return
        try {
            applied = request(id)
            if (id != null && applied == null) {
                manual = null
                feedback = "Output unavailable · using system routing"
            }
            trace("audio request kind=${outputs.find { it.id == applied }?.kind ?: "system"} remote=${receiver != null}")
        } catch (_: SecurityException) {
            feedback = "Android denied this output preference"
            manual = null
        }
    }

    fun releaseToSystem() {
        live = false
        adjust = {}
        headphones = null
        manual = null
        receiver = null
        outputs = emptyList()
        try {
            if (applied != null) request(null)
        } catch (_: SecurityException) {
            feedback = "Android denied the system routing reset"
        }
        applied = null
        released()
    }
}
