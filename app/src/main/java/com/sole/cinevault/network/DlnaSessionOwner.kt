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
internal class DlnaSessionOwner(private val runtime: CastStreamingRuntime) : RendererControl {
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

    override suspend fun setVolume(volume: Int): Boolean = mutex.withLock {
        session?.setVolume(volume) ?: false
    }

    override suspend fun setMute(muted: Boolean): Boolean = mutex.withLock {
        session?.setMute(muted) ?: false
    }

    override suspend fun receiverAudio(): DlnaPlaybackSession.ReceiverAudio? =
        mutex.withLock { session?.receiverAudio() }

    override suspend fun seek(positionMs: Long): Boolean = mutex.withLock {
        session?.seek(positionMs) ?: false
    }

    override suspend fun receiverPosition(): DlnaPlaybackSession.ReceiverPosition? =
        mutex.withLock { session?.receiverPosition() }

    override suspend fun receiverStatus(): DlnaPlaybackSession.ReceiverStatus = mutex.withLock {
        session?.receiverStatus() ?: DlnaPlaybackSession.ReceiverStatus.UNKNOWN
    }

    override suspend fun play(): Boolean = mutex.withLock {
        session?.play() ?: false
    }

    override suspend fun pause(): Boolean = mutex.withLock {
        session?.pause() ?: false
    }

    override suspend fun stop(confirm: Boolean): Boolean = withContext(NonCancellable + Dispatchers.IO) {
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

internal interface RendererControl {
    suspend fun setVolume(volume: Int): Boolean
    suspend fun setMute(muted: Boolean): Boolean
    suspend fun receiverAudio(): DlnaPlaybackSession.ReceiverAudio?
    suspend fun seek(positionMs: Long): Boolean
    suspend fun receiverPosition(): DlnaPlaybackSession.ReceiverPosition?
    suspend fun receiverStatus(): DlnaPlaybackSession.ReceiverStatus
    suspend fun play(): Boolean
    suspend fun pause(): Boolean
    suspend fun stop(confirm: Boolean): Boolean
}
