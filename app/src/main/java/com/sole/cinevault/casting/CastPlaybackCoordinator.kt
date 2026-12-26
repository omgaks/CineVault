package com.sole.cinevault.casting

import android.os.Handler
import android.os.Looper
import com.google.android.gms.cast.framework.CastSession

/** Persistent session owner supplies an authorized endpoint and handles local handover. */
class CastPlaybackCoordinator : AutoCloseable {
    enum class Phase { IDLE, LOADING, CONFIRMING, PLAYING, PAUSED, FAILED, DISCONNECTED }
    private val commands = CastReceiverPlayback()
    private val confirmation = CastPlaybackConfirmation()
    private val handler = Handler(Looper.getMainLooper())
    private var generation = 0L
    private var timeout: Runnable? = null

    fun load(
        session: CastSession,
        media: CastReceiverMedia,
        title: String,
        positionMs: Long,
        autoplay: Boolean,
        onPhase: (Phase) -> Unit,
    ) {
        check(Looper.myLooper() == Looper.getMainLooper())
        close()
        val attempt = generation
        fun finish(phase: Phase) {
            if (attempt != generation) return
            close()
            onPhase(phase)
        }
        val deadline = Runnable { finish(Phase.FAILED) }
        timeout = deadline
        handler.postDelayed(deadline, 45_000L)
        onPhase(Phase.LOADING)
        if (attempt != generation) return
        try {
            commands.load(session, media, title, positionMs, autoplay) { result ->
                if (attempt != generation) return@load
                when (result) {
                    CastReceiverPlayback.LoadResult.DISCONNECTED -> finish(Phase.DISCONNECTED)
                    CastReceiverPlayback.LoadResult.REJECTED -> finish(Phase.FAILED)
                    CastReceiverPlayback.LoadResult.ACCEPTED -> {
                        onPhase(Phase.CONFIRMING)
                        if (attempt == generation) {
                            confirmation.await(session, media, autoplay) { confirmed ->
                                finish(when (confirmed) {
                                    CastPlaybackConfirmation.Result.PLAYING -> Phase.PLAYING
                                    CastPlaybackConfirmation.Result.PAUSED -> Phase.PAUSED
                                    CastPlaybackConfirmation.Result.DISCONNECTED -> Phase.DISCONNECTED
                                    CastPlaybackConfirmation.Result.TIMEOUT,
                                    CastPlaybackConfirmation.Result.FAILED -> Phase.FAILED
                                })
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            finish(Phase.FAILED)
        }
    }

    /** Cancels observation and ignores stale results; does not stop receiver media. */
    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        generation++
        timeout?.let { handler.removeCallbacks(it) }
        timeout = null
        confirmation.close()
    }
}
