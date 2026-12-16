package com.sole.cinevault

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.casting.CastSessionOwner
import com.sole.cinevault.casting.ReceiverCompatibility
import com.sole.cinevault.casting.receiverCompatibility
import com.sole.cinevault.ui.theme.TextMuted

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun receiverDetails(player: ExoPlayer, path: String, local: Boolean): ReceiverCompatibility {
    val media = com.sole.cinevault.glasses.stereo.rememberTechnicalMedia(player)
    val groups = player.currentTracks.groups
    val video = player.videoFormat
    val protectedContent = player.currentMediaItem?.localConfiguration?.drmConfiguration != null ||
        groups.any { group -> (0 until group.length).any { group.getTrackFormat(it).drmInitData != null } }
    val text = groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
    return receiverCompatibility(
        media.copy(name = java.io.File(path).name), local && java.io.File(path).isAbsolute,
        protectedContent, player.audioFormat?.sampleMimeType,
        text?.let { group -> (0 until group.length).firstOrNull { group.isTrackSelected(it) }?.let { group.getTrackFormat(it).sampleMimeType } },
        video?.codecs, video?.colorInfo?.lumaBitdepth,
    )
}

@Composable
internal fun CastReceiverControls(owner: CastSessionOwner) {
    val active by owner.activeMovie.collectAsState()
    val movie = active ?: return
    val snapshot by owner.receiverState.collectAsState()
    var message by remember(movie) { mutableStateOf("") }
    var tracks by remember(movie) { mutableStateOf(emptyList<CastSessionOwner.Track>()) }
    LaunchedEffect(movie) {
        while (true) {
            tracks = owner.tracks()
            kotlinx.coroutines.delay(2000)
        }
    }
    Text("On TV · ${movie.title}", color = TextMuted, fontSize = 13.sp)
    snapshot?.muted?.let { muted ->
        TextButton(onClick = { if (!owner.remoteMute(!muted)) message = "Mute unavailable" }) {
            Text(if (muted) "Unmute TV" else "Mute TV")
        }
    }
    if (tracks.isEmpty()) Text("No selectable tracks reported by receiver.", color = TextMuted, fontSize = 11.sp)
    tracks.forEach { track ->
        TextButton(onClick = {
            owner.selectTrack(movie, track) { accepted ->
                message = if (accepted) "" else "Receiver could not change tracks."
            }
        }) {
            Text((if (track.selected) "✓ " else "") + (if (track.audio) "Audio · " else "Subtitle · ") + track.label)
        }
    }
    if (message.isNotEmpty()) Text(message, color = TextMuted)
}
