package com.sole.cinevault.network

import com.sole.cinevault.casting.CastStreamingRuntime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

/** Retain outside transient UI. Runtime must be exclusively leased to this owner.
 * The caller cancels an in-flight start before requesting stop. */
internal class DlnaSessionOwner(private val runtime: CastStreamingRuntime) {
    enum class Phase { IDLE, PREPARING, PLAYING, FAILED }
    private val mutex = Mutex()
    private val mutablePhase = MutableStateFlow(Phase.IDLE)
    val phase = mutablePhase.asStateFlow()
    private var session: DlnaPlaybackSession? = null

    suspend fun start(
        renderer: DiscoveredDlnaRenderer,
        catalogue: List<CineVaultDirectMedia>,
        currentPath: String,
        title: String,
        stillShareable: (CineVaultDirectMedia) -> Boolean,
    ): Boolean = mutex.withLock {
        if (session != null) return@withLock false
        mutablePhase.value = Phase.PREPARING
        try {
            session = DlnaPlaybackSession.start(runtime, renderer, catalogue, currentPath, title, stillShareable)
            mutablePhase.value = if (session != null) Phase.PLAYING else Phase.FAILED
            session != null
        } catch (cancelled: CancellationException) {
            mutablePhase.value = Phase.IDLE
            throw cancelled
        } catch (_: Exception) {
            mutablePhase.value = Phase.FAILED
            false
        }
    }

    suspend fun setVolume(volume: Int): Boolean = mutex.withLock {
        session?.setVolume(volume) ?: false
    }

    suspend fun setMute(muted: Boolean): Boolean = mutex.withLock {
        session?.setMute(muted) ?: false
    }

    suspend fun receiverAudio(): DlnaPlaybackSession.ReceiverAudio? =
        mutex.withLock { session?.receiverAudio() }

    suspend fun seek(positionMs: Long): Boolean = mutex.withLock {
        session?.seek(positionMs) ?: false
    }

    suspend fun receiverPosition(): DlnaPlaybackSession.ReceiverPosition? =
        mutex.withLock { session?.receiverPosition() }

    suspend fun receiverStatus(): DlnaPlaybackSession.ReceiverStatus = mutex.withLock {
        session?.receiverStatus() ?: DlnaPlaybackSession.ReceiverStatus.UNKNOWN
    }

    suspend fun play(): Boolean = mutex.withLock {
        session?.play() ?: false
    }

    suspend fun pause(): Boolean = mutex.withLock {
        session?.pause() ?: false
    }

    suspend fun stop(confirm: Boolean = false): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        mutex.withLock {
            val previous = session
            session = null
            try {
                try {
                    if (confirm) previous?.stopAndConfirm() == true else previous?.stopPlayback() == true
                } finally {
                    previous?.close()
                }
            } finally {
                mutablePhase.value = Phase.IDLE
            }
        }
    }
}
