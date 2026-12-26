package com.sole.cinevault

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player

/*
 * CineVaultForwardingPlayer.kt
 *
 * Bridges hardware media-button next/previous (wired headset, Bluetooth
 * remote, some car units) into playNext()/playPrevious() in
 * VideoPlayerScreen.kt.
 *
 * Why this is needed at all: VideoPlayerScreen swaps a single MediaItem in
 * and out of the player per video (not a real ExoPlayer playlist), so the
 * underlying player always reports hasNextMediaItem()/hasPreviousMediaItem()
 * as false. Media3's MediaSession only shows/enables next-previous on the
 * lock-screen notification, and only forwards hardware key events, when the
 * player's own available commands say it can — which it never would here
 * without this wrapper. ForwardingPlayer is the standard, stable Media3/
 * ExoPlayer utility for exactly this: wrap a real player, override only the
 * handful of methods you want to intercept, delegate everything else
 * untouched. Play/pause/seek-within-video are NOT overridden here and pass
 * straight through to the real player as normal.
 *
 * Wired in by CineVaultPlaybackService.kt (wraps CineVaultPlayerHolder.
 * currentPlayer in this before handing it to MediaSession.Builder), and
 * fed by VideoPlayerScreen.kt setting CineVaultPlayerHolder.onNextRequested
 * / onPreviousRequested alongside currentPlayer.
 *
 * One accepted trade-off: hasNextMediaItem()/hasPreviousMediaItem() are
 * forced to true unconditionally, since ForwardingPlayer has no way to know
 * whether the app-level episode list actually has a next/previous entry at
 * this point. In practice this just means the lock-screen next/previous
 * buttons never visually grey out at the start/end of a list — tapping
 * them still safely falls through to the app's existing "No next video" /
 * "No previous video" handling rather than doing anything wrong.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CineVaultForwardingPlayer(private val delegatePlayer: Player) : ForwardingPlayer(delegatePlayer) {
    private val remote get() = delegatePlayer.receiverTransport()
    override fun isPlaying(): Boolean = remote?.takeIf { it.remote }?.playing ?: super.isPlaying()
    override fun getPlayWhenReady(): Boolean = remote?.takeIf { it.remote }?.playing ?: super.getPlayWhenReady()
    override fun getCurrentPosition(): Long = remote?.takeIf { it.remote }?.let { it.positionMs ?: 0L }
        ?: super.getCurrentPosition()
    override fun getDuration(): Long = remote?.takeIf { it.remote }?.let { it.durationMs ?: androidx.media3.common.C.TIME_UNSET }
        ?: super.getDuration()
    override fun play() { if (remote?.play() != true) super.play() }
    override fun pause() {
        // A headset can send pause while already paused. No Player event follows.
        if (delegatePlayer === CineVaultPlayerHolder.currentPlayer) CineVaultPlayerHolder.pendingReconnect?.forget()
        if (remote?.pause() != true) super.pause()
    }
    override fun setPlayWhenReady(value: Boolean) {
        if (value) play() else pause()
    }
    override fun seekTo(positionMs: Long) { if (remote?.seek(positionMs) != true) super.seekTo(positionMs) }
    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (remote?.seek(positionMs) != true) super.seekTo(mediaItemIndex, positionMs)
    }
    override fun seekBack() { if (remote?.skip(-seekBackIncrement) != true) super.seekBack() }
    override fun seekForward() { if (remote?.skip(seekForwardIncrement) != true) super.seekForward() }


    private val supportsEpisodes get() = when (remote?.destination) {
        PlaybackDestination.DLNA, PlaybackDestination.CONFLICT -> false
        else -> true
    }

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands().buildUpon()
        if (supportsEpisodes) {
            commands.add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS).add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        } else {
            commands.remove(Player.COMMAND_SEEK_TO_NEXT).remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .remove(Player.COMMAND_SEEK_TO_PREVIOUS).remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        }
        if (remote?.remote == true) {
            // A controller cannot replace the paused host playlist or stop its decoder on behalf of the TV.
            commands.remove(Player.COMMAND_SET_MEDIA_ITEM).remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                .remove(Player.COMMAND_STOP)
        }
        return commands.build()
    }

    override fun isCommandAvailable(command: Int): Boolean = when (command) {
        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> supportsEpisodes
        Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS, Player.COMMAND_STOP ->
            remote?.remote != true && super.isCommandAvailable(command)
        else -> super.isCommandAvailable(command)
    }

    override fun hasNextMediaItem(): Boolean = supportsEpisodes
    override fun hasPreviousMediaItem(): Boolean = supportsEpisodes

    override fun seekToNext() {
        if (remote?.episode(1) != true) CineVaultPlayerHolder.onNextRequested?.invoke()
    }

    override fun seekToNextMediaItem() {
        if (remote?.episode(1) != true) CineVaultPlayerHolder.onNextRequested?.invoke()
    }

    override fun seekToPrevious() {
        if (remote?.episode(-1) != true) CineVaultPlayerHolder.onPreviousRequested?.invoke()
    }

    override fun seekToPreviousMediaItem() {
        if (remote?.episode(-1) != true) CineVaultPlayerHolder.onPreviousRequested?.invoke()
    }
}
