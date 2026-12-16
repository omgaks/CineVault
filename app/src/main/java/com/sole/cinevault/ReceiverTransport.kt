package com.sole.cinevault

import androidx.media3.common.Player
import com.sole.cinevault.casting.CastSessionOwner
import com.sole.cinevault.network.DlnaForegroundOwner
import com.sole.cinevault.network.DlnaSessionOwner

/** Read the owners synchronously, including during the frame before Compose observes a change. */
internal class ReceiverTransport(
    private val playerProvider: () -> Player,
    private val cast: CastSessionOwner,
    private val dlna: DlnaForegroundOwner,
    val playlist: () -> List<String>,
) {
    val player get() = playerProvider()
    val destination get() = destination(cast.activeMovie.value != null,
        dlna.phase.value == DlnaSessionOwner.Phase.PLAYING)
    val remote get() = destination != PlaybackDestination.LOCAL

    // Consume commands even if the receiver refuses them. Never leak a TV command to the local decoder.
    fun dispatch(castAction: () -> Unit, dlnaAction: () -> Unit): Boolean {
        when (destination) {
            PlaybackDestination.LOCAL -> return false
            PlaybackDestination.CAST -> castAction()
            PlaybackDestination.DLNA -> dlnaAction()
            PlaybackDestination.CONFLICT -> Unit
        }
        return true
    }

    val playing get() = when (destination) {
        PlaybackDestination.CAST -> cast.receiverState.value?.status == CastSessionOwner.ReceiverStatus.PLAYING
        PlaybackDestination.DLNA -> dlna.receiverStatus.value == com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING
        else -> false
    }
    val positionMs get() = when (destination) {
        PlaybackDestination.CAST -> cast.receiverState.value?.positionMs
        PlaybackDestination.DLNA -> dlna.receiverPosition.value?.positionMs
        else -> null
    }
    val durationMs get() = when (destination) {
        PlaybackDestination.CAST -> cast.receiverState.value?.durationMs
        PlaybackDestination.DLNA -> dlna.receiverPosition.value?.durationMs
        else -> null
    }
    fun play() = dispatch({
        val finished = cast.finishedMovie.value
        if (finished != null) cast.switchMovie(finished.id, 0L, true) {} else cast.remotePlay()
    }, { dlna.play {} })
    fun pause() = dispatch({ cast.remotePause() }, { dlna.pause {} })
    fun seek(position: Long) = dispatch({ cast.remoteSeek(position) }, { dlna.seek(position) {} })
    fun episode(step: Int) = dispatch({ cast.navigateEpisode(playlist(), step) {} }, {})
    fun mute(muted: Boolean) = dispatch({ cast.remoteMute(muted) }, { dlna.setMute(muted) {} })
    fun skip(delta: Long) = dispatch({
        cast.receiverState.value?.let { cast.remoteSeek((it.positionMs + delta).coerceAtLeast(0)) }
    }, {
        dlna.receiverPosition.value?.let { dlna.seek((it.positionMs + delta).coerceAtLeast(0)) {} }
    })
}

internal fun Player.receiverTransport() = CineVaultPlayerHolder.transport?.takeIf { it.player === this }
