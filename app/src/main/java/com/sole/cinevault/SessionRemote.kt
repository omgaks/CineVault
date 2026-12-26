package com.sole.cinevault

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sole.cinevault.casting.CastSessionOwner
import com.sole.cinevault.network.DlnaPlaybackSession
import com.sole.cinevault.network.DlnaSessionOwner

internal data class RemoteTicket(val route: PlaybackDestination, val revision: Long) {
    fun accepts(current: RemoteTicket) = this == current &&
        (route == PlaybackDestination.CAST || route == PlaybackDestination.DLNA)
}

internal fun ReceiverTransport.ticket() = RemoteTicket(destination,
    if (destination == PlaybackDestination.CAST) cast.sessionRevision else dlna.sessionRevision)

/** Controls the existing sender even when the movie screen has been minimized. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SessionRemote() {
    if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return
    Text("Smart Remote", style = MaterialTheme.typography.titleMedium)
    val context = androidx.compose.ui.platform.LocalContext.current
    val infrared = remember(context) {
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CONSUMER_IR) &&
            try {
                context.getSystemService(android.hardware.ConsumerIrManager::class.java)?.hasIrEmitter() == true
            } catch (_: SecurityException) { false }
    }
    Text(if (infrared) "IR emitter detected · no verified device profile installed" else "IR unavailable · network control only")
    val remote = CineVaultPlayerHolder.transport
    if (remote == null) {
        IndependentAudioRemote()
        Text("Start a movie and choose CONNECT to control a TV here.")
        return
    }
    val movie by remote.cast.activeMovie.collectAsState()
    val phase by remote.dlna.phase.collectAsState()
    val route = destination(movie != null, phase == DlnaSessionOwner.Phase.PLAYING)
    if (route == PlaybackDestination.LOCAL || route == PlaybackDestination.CONFLICT) {
        if (route == PlaybackDestination.LOCAL && phase != DlnaSessionOwner.Phase.PREPARING) IndependentAudioRemote()
        Text(if (route == PlaybackDestination.LOCAL) "No active TV playback" else "Resolve competing TV connections in CONNECT")
        return
    }
    val cast by remote.cast.receiverState.collectAsState()
    val status by remote.dlna.receiverStatus.collectAsState()
    val audio by remote.dlna.receiverAudio.collectAsState()
    val position by remote.dlna.receiverPosition.collectAsState()
    val google = route == PlaybackDestination.CAST
    val token = remote.ticket()
    val profile = com.sole.cinevault.profiles.ProfileStore.activeProfileId()
    if (token.route != route) return
    var feedback by remember(remote, token) { mutableStateOf("") }
    fun live() = CineVaultPlayerHolder.transport === remote && token.accepts(remote.ticket()) &&
        profile == com.sole.cinevault.profiles.ProfileStore.activeProfileId() &&
        !com.sole.cinevault.profiles.ParentalPolicy.isKids
    fun result(ok: Boolean) {
        if (live()) feedback = if (ok) "Command sent" else "Receiver unavailable or command unsupported"
    }
    fun send(action: () -> Boolean, dlna: ((Boolean) -> Unit) -> Boolean) {
        if (!live()) return
        if (google) result(action()) else if (!dlna(::result)) result(false)
    }
    val playing = if (google) cast?.status == CastSessionOwner.ReceiverStatus.PLAYING
        else status == DlnaPlaybackSession.ReceiverStatus.PLAYING
    val paused = if (google) cast?.status == CastSessionOwner.ReceiverStatus.PAUSED
        else status == DlnaPlaybackSession.ReceiverStatus.PAUSED
    val level = if (google) cast?.volume?.takeIf { it.isFinite() }?.let { (it * 100).toInt() } else audio?.volume
    val muted = if (google) cast?.muted else audio?.muted
    val time = if (google) cast?.positionMs else position?.positionMs
    Text(route.name + " · " + (if (google) cast?.status?.name else status.name).orEmpty())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (playing || paused) {
            OutlinedButton(onClick = {
                if (playing) send(remote.cast::remotePause, remote.dlna::pause)
                else send(remote.cast::remotePlay, remote.dlna::play)
            }) { Text(if (playing) "Pause" else "Play") }
            if (time != null) for (step in listOf(-10, 10)) {
                OutlinedButton(onClick = {
                    val target = ((remote.positionMs ?: time) + step * 1000L).coerceAtLeast(0)
                    send({ remote.cast.remoteSeek(target) }, { remote.dlna.seek(target, it) })
                }) { Text(if (step < 0) "−10 s" else "+10 s") }
            }
        }
        if (level != null) for (step in listOf(-5, 5)) {
            OutlinedButton(onClick = {
                val target = (level + step).coerceIn(0, 100)
                send({ remote.cast.remoteVolume(target / 100.0) }, { remote.dlna.setVolume(target, it) })
            }) { Text(if (step < 0) "Volume −" else "Volume +") }
        }
        if (muted != null) OutlinedButton(onClick = {
            send({ remote.cast.remoteMute(!muted) }, { remote.dlna.setMute(!muted, it) })
        }) { Text(if (muted) "Unmute" else "Mute") }
    }
    if (level == null || muted == null) Text("Only reported audio controls are shown.")
    if (feedback.isNotEmpty()) Text(feedback)
}
