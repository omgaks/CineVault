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
            if (status.mediaInfo?.contentId != expected.url) return
            when (status.playerState) {
                MediaStatus.PLAYER_STATE_PLAYING -> finish(Result.PLAYING)
                MediaStatus.PLAYER_STATE_PAUSED -> if (!autoplay) finish(Result.PAUSED)
                MediaStatus.PLAYER_STATE_IDLE -> if (status.idleReason == MediaStatus.IDLE_REASON_ERROR) finish(Result.FAILED)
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
            handler.postDelayed(timeout, timeoutMs.coerceIn(1_000L, 60_000L))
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
