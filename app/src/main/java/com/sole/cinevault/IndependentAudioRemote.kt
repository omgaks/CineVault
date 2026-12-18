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
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        fun available() = revision == ProfileStore.receiverProfileRevision && !ParentalPolicy.isKids &&
            CineVaultPlayerHolder.transport === owner && owner?.remote != true &&
            owner?.dlna?.phase?.value != DlnaSessionOwner.Phase.PREPARING

        fun request(target: DiscoveredDlnaRenderer? = null, step: Int = 0, toggle: Boolean = false) {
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
                    val initial = commands.volume()
                    if (!current()) { message = "Session changed · scan again"; return@launch }
                    val muted = commands.muted()
                    if (!current()) { message = "Session changed · scan again"; return@launch }
                    val next = steppedVolume(initial, step)
                    val result = when {
                        next != null -> commands.setVolume(next)
                        toggle && muted != null && mute == muted -> commands.setMute(!muted)
                        else -> null
                    }
                    if (!current()) { message = "Session changed · scan again"; return@launch }
                    val confirmedVolume = if (next != null) commands.volume() else initial
                    val confirmedMute = if (toggle) commands.muted() else muted
                    if (!current()) { message = "Session changed · scan again"; return@launch }
                    volume = confirmedVolume
                    mute = confirmedMute
                    selected = fresh
                    message = when {
                        step == 0 && !toggle -> "Receiver reports"
                        result != DlnaCommandResult.ACCEPTED ||
                            (toggle && (muted == null || mute != !muted)) || (next != null && volume != next) ->
                            "Change unconfirmed · refresh before retrying"
                        else -> "Confirmed"
                    }
                } finally {
                    busy = false
                }
            }
        }

        Text("Independent DLNA audio · trusted networks only. Choose only devices you are allowed to control. No media sharing.")
        OutlinedButton(onClick = { request() }, enabled = !busy) { Text("Find audio controls") }
        if (message.isNotBlank()) Text(message)
        devices.forEachIndexed { index, renderer ->
            OutlinedButton(onClick = { request(renderer) }, enabled = !busy) {
                Text("${index + 1} · ${renderer.description.friendlyName.take(64)}")
            }
        }
        selected?.let {
            Text("${it.description.friendlyName.take(64)} · Volume ${volume ?: "unavailable"}")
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
