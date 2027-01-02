package com.sole.cinevault.casting

import android.os.Handler
import android.os.Looper
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.media.RemoteMediaClient

/** One confirmation attempt at a time; owned by the persistent Cast controller. */
class CastPlaybackConfirmation : AutoCloseable {
    enum class Result { PLAYING, PAUSED, DISCONNECTED, TIMEOUT, FAILED }
    private val handler = Handler(Looper.getMainLooper())
    private var cleanup: (() -> Unit)? = null

    fun await(
        session: CastSession,
        expected: CastReceiverMedia,
        autoplay: Boolean,
        timeoutMs: Long = 20_000L,
        onResult: (Result) -> Unit,
    ) {
        check(Looper.myLooper() == Looper.getMainLooper())
        close()
        val client = session.remoteMediaClient
        if (!session.isConnected || client == null) {
            onResult(Result.DISCONNECTED)
            return
        }
        val gate = CastConfirmationGate(autoplay)
        var active = true
        fun finish(result: Result) {
            if (!active) return
            close()
            onResult(result)
        }
        val timeout = Runnable { finish(Result.TIMEOUT) }
        fun inspect() {
            if (!active) return
            if (!session.isConnected || session.remoteMediaClient !== client) {
                finish(Result.DISCONNECTED)
                return
            }
            val status = client.mediaStatus ?: return
            when (gate.inspect(status.mediaInfo?.contentId == expected.url, status.playerState, status.idleReason)) {
                CastConfirmationGate.Action.WAIT -> Unit
                CastConfirmationGate.Action.PAUSE -> try {
                    client.pause()
                } catch (_: RuntimeException) {
                    finish(Result.FAILED)
                }
                CastConfirmationGate.Action.PLAYING -> finish(Result.PLAYING)
                CastConfirmationGate.Action.PAUSED -> finish(Result.PAUSED)
                CastConfirmationGate.Action.FAIL -> finish(Result.FAILED)
            }
        }
        val callback = object : RemoteMediaClient.Callback() {
            override fun onStatusUpdated() = inspect()
            override fun onMetadataUpdated() = inspect()
        }
        cleanup = {
            active = false
            handler.removeCallbacks(timeout)
            runCatching { client.unregisterCallback(callback) }
        }
        try {
            client.registerCallback(callback)
            if (active) handler.postDelayed(timeout, timeoutMs.coerceIn(1_000L, 60_000L))
            inspect()
        } catch (_: Exception) {
            if (active) finish(Result.FAILED)
        }
    }

    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val previous = cleanup
        cleanup = null
        previous?.invoke()
    }
}

/** A receiver can transiently play despite a paused load. Require the requested state. */
internal class CastConfirmationGate(private val autoplay: Boolean) {
    enum class Action { WAIT, PAUSE, PLAYING, PAUSED, FAIL }
    private var pauseSent = false

    fun inspect(owned: Boolean, state: Int, reason: Int): Action {
        if (!owned) return Action.WAIT
        return when (state) {
            MediaStatus.PLAYER_STATE_PLAYING -> when {
                autoplay -> Action.PLAYING
                pauseSent -> Action.WAIT
                else -> {
                    pauseSent = true
                    Action.PAUSE
                }
            }
            MediaStatus.PLAYER_STATE_PAUSED -> if (autoplay) Action.WAIT else Action.PAUSED
            MediaStatus.PLAYER_STATE_IDLE -> if (reason == MediaStatus.IDLE_REASON_ERROR) Action.FAIL else Action.WAIT
            else -> Action.WAIT
        }
    }
}
