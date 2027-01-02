package com.sole.cinevault

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.sole.cinevault.network.*
import com.sole.cinevault.profiles.ParentalPolicy
import com.sole.cinevault.profiles.ProfileStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive

internal fun DiscoveredDlnaRenderer.sameAudioEndpoint(other: DiscoveredDlnaRenderer): Boolean =
    device.usn.substringBefore("::").isNotBlank() &&
        device.usn == other.device.usn && device.location == other.device.location &&
        description.renderingControl != null && description == other.description

internal fun steppedVolume(reported: Int?, step: Int): Int? =
    reported?.takeIf { it in 0..100 && step in listOf(-5, 5) }
        ?.let { (it + step).coerceIn(0, 100) }

@Composable
internal fun IndependentAudioRemote() {
    val revision = ProfileStore.receiverProfileRevision
    val owner = CineVaultPlayerHolder.transport
    key(revision, owner) {
        val scope = rememberCoroutineScope()
        var devices by remember { mutableStateOf(emptyList<DiscoveredDlnaRenderer>()) }
        var selected by remember { mutableStateOf<DiscoveredDlnaRenderer?>(null) }
        var volume by remember { mutableStateOf<Int?>(null) }
        var mute by remember { mutableStateOf<Boolean?>(null) }
        var action by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        fun available() = revision == ProfileStore.receiverProfileRevision && !ParentalPolicy.isKids &&
            CineVaultPlayerHolder.transport === owner && owner?.remote != true &&
            owner?.dlna?.phase?.value != DlnaSessionOwner.Phase.PREPARING

        fun request(target: DiscoveredDlnaRenderer? = null, step: Int = 0, toggle: Boolean = false, playback: String? = null) {
            if (busy || !available()) return
            val castRevision = owner?.cast?.sessionRevision
            val dlnaRevision = owner?.dlna?.sessionRevision
            busy = true
            selected = null
            devices = emptyList()
            message = "Checking network…"
            scope.launch {
                fun current(): Boolean {
                    coroutineContext.ensureActive()
                    return available() && owner?.cast?.sessionRevision == castRevision &&
                        owner?.dlna?.sessionRevision == dlnaRevision
                }
                try {
                    val found = DlnaRendererDiscovery().discover().filter { it.sameAudioEndpoint(it) }
                    if (!current()) { message = "Session changed · scan again"; return@launch }
                    devices = found
                    message = if (found.isEmpty()) "No compatible renderer found" else "Choose a device"
                    if (target == null) return@launch
                    val fresh = found.singleOrNull { it.sameAudioEndpoint(target) } ?: return@launch
                    val commands = DlnaTransportCommands(fresh)
                    val supported = commands.supportedActions()
                    if (!current()) { devices = emptyList(); message = "Scan again"; return@launch }
                    var transportFeedback: String? = null
                    var state = fresh.transportState
                    if (playback != null) {
                        if (transportButton(state, supported) != playback) {
                            message = "Playback changed · select the device again"
                            return@launch
                        }
                        val ack = if (playback == "Pause") commands.pause() else commands.play()
                        if (!current()) { devices = emptyList(); message = "Scan again"; return@launch }
                        state = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { probeRendererTransport(fresh) }
                        val expected = if (playback == "Pause") "PAUSED_PLAYBACK" else "PLAYING"
                        transportFeedback = if (ack == DlnaCommandResult.ACCEPTED && state == expected)
                            "Playback confirmed" else "Playback unconfirmed · refresh before retrying"
                    }
                    val result = commands.readChangeVerify(step, toggle, mute, ::current)
                    if (result == null || !current()) {
                        devices = emptyList()
                        message = "Session changed · scan again"
                        return@launch
                    }
                    volume = result.volume
                    mute = result.muted
                    val refreshed = if (playback == null) supported else commands.supportedActions()
                    if (!current()) { devices = emptyList(); message = "Scan again"; return@launch }
                    action = transportButton(state, refreshed)
                    selected = fresh
                    message = transportFeedback ?: when {
                        step == 0 && !toggle -> "Receiver reports"
                        result.confirmed -> "Confirmed"
                        else -> "Change unconfirmed · refresh before retrying"
                    }
                } catch (_: java.io.IOException) {
                    devices = emptyList()
                    message = "Connection interrupted · scan again"
                } finally {
                    busy = false
                }
            }
        }

        Text("Independent DLNA remote · trusted networks only. Choose only devices you are allowed to control. No media sharing.")
        OutlinedButton(onClick = { request() }, enabled = !busy) { Text("Find devices") }
        if (message.isNotBlank()) Text(message)
        devices.forEachIndexed { index, renderer ->
            OutlinedButton(onClick = { request(renderer) }, enabled = !busy) {
                Text("Allow for this session · ${index + 1} · ${renderer.description.friendlyName.take(64)}")
            }
        }
        selected?.let {
            Text("${it.description.friendlyName.take(64)} · Volume ${volume ?: "unavailable"}")
            val command = action
            if (command != null) OutlinedButton(onClick = { request(it, playback = command) }) { Text(command) }
            else Text("No supported playback action reported")
            OutlinedButton(onClick = { selected = null; devices = emptyList(); message = "Selection cleared" }) { Text("Forget device") }
            if (volume != null) {
                OutlinedButton(onClick = { request(it, -5) }) { Text("Volume −5") }
                OutlinedButton(onClick = { request(it, 5) }) { Text("Volume +5") }
            }
            if (mute == null) Text("Mute unavailable")
            else OutlinedButton(onClick = { request(it, toggle = true) }) {
                Text(if (mute == true) "Unmute" else "Mute")
            }
        }
    }
}

internal fun transportButton(state: String?, supported: Set<String>): String? = when {
    state == "PLAYING" && "Pause" in supported -> "Pause"
    state == "PAUSED_PLAYBACK" && "Play" in supported -> "Play"
    else -> null
}
