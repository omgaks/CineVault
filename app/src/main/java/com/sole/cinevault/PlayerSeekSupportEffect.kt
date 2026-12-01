package com.sole.cinevault

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.Player
import java.util.Locale

/**
 * Tells the viewer, once per film, when the file cannot be skipped. MKV files without a seek
 * table are fixed automatically by scanning (playback/seekindex); anything still unseekable
 * here (an AVI or MP4 without an index, a half-downloaded file) restarts from the beginning
 * on a skip, so a short note explains why instead of leaving it a mystery.
 */
@Composable
internal fun PlayerSeekSupportEffect(
    context: Context,
    player: Player,
    currentVideoPath: String,
) {
    DisposableEffect(player, currentVideoPath) {
        var told = false
        val listener = object : Player.Listener {
            // Only once the film is really loaded: the placeholder timeline shown while
            // preparing also says "not seekable".
            private fun check() {
                if (told || player.playbackState != Player.STATE_READY) return
                if (player.isCurrentMediaItemDynamic || player.isCurrentMediaItemSeekable) return
                told = true
                Toast.makeText(context, seekUnsupportedMessage(currentVideoPath), Toast.LENGTH_LONG).show()
            }

            override fun onPlaybackStateChanged(playbackState: Int) = check()

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = check()
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
}

internal fun seekUnsupportedMessage(path: String): String {
    val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT).take(5)
    val kind = if (ext.isBlank()) "This file" else "This ${ext.uppercase(Locale.ROOT)} file"
    return "$kind has no seek index, so skipping restarts it from the start. " +
        "Re-saving it once without re-encoding (MKVToolNix or ffmpeg -c copy) fixes this."
}
