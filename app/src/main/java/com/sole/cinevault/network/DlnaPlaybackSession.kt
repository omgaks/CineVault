package com.sole.cinevault.network

import com.sole.cinevault.casting.CastStreamingRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** One exclusive streaming runtime per session. Caller owns the confirmed session.
 * Start and close must be serialized by the eventual player owner. */
internal class DlnaPlaybackSession private constructor(
    private val local: DlnaLocalSession,
    private val commands: DlnaTransportCommands,
) : AutoCloseable {
    /** Best-effort identity check immediately before a transport command.
     * UPnP does not provide an atomic compare-and-command operation. */
    private suspend fun commandForCurrentMovie(
        command: suspend () -> DlnaCommandResult,
    ): Boolean {
        val expected = withContext(Dispatchers.IO) { local.media()?.url } ?: return false
        if (commands.currentUri() != expected) return false
        if (withContext(Dispatchers.IO) { local.media()?.url } != expected) return false
        coroutineContext.ensureActive()
        return command() == DlnaCommandResult.ACCEPTED
    }

    suspend fun play(): Boolean = commandForCurrentMovie { commands.play() }
    suspend fun pause(): Boolean = commandForCurrentMovie { commands.pause() }
    suspend fun stopPlayback(): Boolean = commandForCurrentMovie { commands.stop() }

    suspend fun stopAndConfirm(): Boolean {
        if (!stopPlayback()) return false
        return kotlinx.coroutines.withTimeoutOrNull(6000L) {
            while (receiverStatus() != ReceiverStatus.STOPPED) kotlinx.coroutines.delay(300L)
            true
        } == true
    }

    enum class ReceiverStatus { PLAYING, PAUSED, BUFFERING, STOPPED, UNKNOWN }

    suspend fun receiverStatus(): ReceiverStatus {
        val expected = withContext(Dispatchers.IO) { local.media()?.url }
            ?: return ReceiverStatus.UNKNOWN
        if (commands.currentUri() != expected) return ReceiverStatus.UNKNOWN
        val state = withContext(Dispatchers.IO) { probeRendererTransport(local.renderer) }
        if (commands.currentUri() != expected ||
            withContext(Dispatchers.IO) { local.media()?.url } != expected) return ReceiverStatus.UNKNOWN
        return when (state) {
            "PLAYING" -> ReceiverStatus.PLAYING
            "PAUSED_PLAYBACK" -> ReceiverStatus.PAUSED
            "TRANSITIONING" -> ReceiverStatus.BUFFERING
            "STOPPED", "NO_MEDIA_PRESENT" -> ReceiverStatus.STOPPED
            else -> ReceiverStatus.UNKNOWN
        }
    }

    /** A position snapshot is accepted only while the same authorized movie is active. */
    data class ReceiverPosition(val positionMs: Long, val durationMs: Long?)

    suspend fun receiverPosition(): ReceiverPosition? {
        val expected = withContext(Dispatchers.IO) { local.media()?.url } ?: return null
        if (commands.currentUri() != expected) return null
        val info = commands.positionInfo() ?: return null
        if (info.trackUri != expected) return null
        if (commands.currentUri() != expected ||
            withContext(Dispatchers.IO) { local.media()?.url } != expected) return null
        coroutineContext.ensureActive()
        return ReceiverPosition(info.positionMs, info.durationMs)
    }

    /** Require a known duration and a fresh, authorized receiver snapshot before seeking. */
    suspend fun seek(positionMs: Long): Boolean {
        if (positionMs < 0L) return false
        val snapshot = receiverPosition() ?: return false
        val duration = snapshot.durationMs?.takeIf { it > 0L } ?: return false
        val target = positionMs.coerceAtMost(duration)
        if (!commandForCurrentMovie { commands.seek(target) }) return false
        // REL_TIME is sent in whole seconds. Allow a small tolerance for
        // receiver rounding and playback advancement during network polling.
        val requested = (target / 1000L) * 1000L
        return kotlinx.coroutines.withTimeoutOrNull(12000L) {
            repeat(4) { attempt ->
                coroutineContext.ensureActive()
                if (attempt > 0) kotlinx.coroutines.delay(500L)
                val actual = receiverPosition() ?: return@withTimeoutOrNull false
                if (confirmsDlnaSeekPosition(requested, actual.positionMs)) {
                    return@withTimeoutOrNull true
                }
            }
            false
        } ?: false
    }

    /** Audio controls are restricted to the current authorized playback session. */
    val hasRenderingControl: Boolean get() = commands.hasRenderingControl

    suspend fun setVolume(volume: Int): Boolean {
        if (!hasRenderingControl || volume !in 0..100) return false
        return commandForCurrentMovie { commands.setVolume(volume) }
    }

    suspend fun setMute(muted: Boolean): Boolean {
        if (!hasRenderingControl) return false
        return commandForCurrentMovie { commands.setMute(muted) }
    }

    data class ReceiverAudio(val volume: Int?, val muted: Boolean?)

    suspend fun receiverAudio(): ReceiverAudio? {
        if (!hasRenderingControl) return null
        val expected = withContext(Dispatchers.IO) { local.media()?.url } ?: return null
        if (commands.currentUri() != expected) return null
        val volume = commands.volume()
        coroutineContext.ensureActive()
        if (commands.currentUri() != expected ||
            withContext(Dispatchers.IO) { local.media()?.url } != expected) return null
        val muted = commands.muted()
        if (commands.currentUri() != expected ||
            withContext(Dispatchers.IO) { local.media()?.url } != expected) return null
        coroutineContext.ensureActive()
        if (volume == null && muted == null) return null
        return ReceiverAudio(volume, muted)
    }

    override fun close() = local.close()

    companion object {
        suspend fun start(
            runtime: CastStreamingRuntime,
            renderer: DiscoveredDlnaRenderer,
            catalogue: List<CineVaultDirectMedia>,
            currentPath: String,
            title: String,
            stillShareable: (CineVaultDirectMedia) -> Boolean,
        ): DlnaPlaybackSession? {
            var local: DlnaLocalSession? = null
            var transferred = false
            try {
                withContext(Dispatchers.IO) {
                    local = DlnaLocalSession.open(runtime, renderer, catalogue, currentPath, stillShareable)
                }
                val opened = local ?: return null
                val media = withContext(Dispatchers.IO) { opened.media() } ?: return null
                val commands = DlnaTransportCommands(renderer)
                if (commands.setMedia(media, title) != DlnaCommandResult.ACCEPTED) return null
                if (commands.currentUri() != media.url) return null
                if (commands.play() != DlnaCommandResult.ACCEPTED) return null
                if (!awaitDlnaPlayback(renderer, media)) return null
                coroutineContext.ensureActive()
                if (withContext(Dispatchers.IO) { opened.media()?.url } != media.url) return null
                coroutineContext.ensureActive()
                return DlnaPlaybackSession(opened, commands).also { transferred = true }
            } finally {
                if (!transferred) withContext(NonCancellable + Dispatchers.IO) {
                    local?.close()
                }
            }
        }
    }
}

/** Compare nonnegative whole-second seek targets with receiver timestamps. */
internal fun confirmsDlnaSeekPosition(requestedMs: Long, actualMs: Long): Boolean {
    if (requestedMs < 0L || actualMs < 0L) return false
    return kotlin.math.abs(actualMs - requestedMs) <= 2000L
}
