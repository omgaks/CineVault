package com.sole.cinevault.casting

import android.content.Context
import android.os.Looper
import com.google.android.gms.cast.framework.CastSession
import com.sole.cinevault.network.CineVaultDirectMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.InetAddress

/** Retain outside transient Connect UI. Enforces live privacy independently of caller policy. */
class CastSessionOwner(context: Context) : AutoCloseable {
    enum class Phase { IDLE, PREPARING, LOADING, CONFIRMING, PLAYING, PAUSED, FAILED, DISCONNECTED }
    private val privacy = CastLivePrivacy(context)
    private val service = CastServiceController(context)
    private val playback = CastPlaybackCoordinator()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(Phase.IDLE)
    val state = mutableState.asStateFlow()
    enum class ReceiverStatus { PLAYING, PAUSED, BUFFERING, IDLE, UNKNOWN }
    data class ReceiverState(
        val status: ReceiverStatus,
        val positionMs: Long,
        val durationMs: Long?,
        val volume: Double?,
        val muted: Boolean?,
    )
    private val mutableReceiverState = MutableStateFlow<ReceiverState?>(null)
    val receiverState = mutableReceiverState.asStateFlow()

    private var local: CastLocalSession? = null
    private var preparation: Job? = null
    private var generation = 0L
    private var disposed = false
    private var connectionWatch: Job? = null
    private var receiverSession: CastSession? = null
    private var receiverMediaUrl: String? = null

    fun start(
        session: CastSession,
        receiver: InetAddress,
        catalogue: List<CineVaultDirectMedia>,
        selection: CastLibrarySelection,
        mediaId: String,
        positionMs: Long,
        autoplay: Boolean,
        stillShareable: (CineVaultDirectMedia) -> Boolean = { true },
    ) {
        check(Looper.myLooper() == Looper.getMainLooper())
        check(!disposed && preparation == null && local == null && mutableState.value in
            setOf(Phase.IDLE, Phase.FAILED, Phase.DISCONNECTED))
        if (!session.isConnected) {
            mutableState.value = Phase.DISCONNECTED
            return
        }
        receiverSession = session
        val attempt = ++generation
        mutableState.value = Phase.PREPARING
        connectionWatch = scope.launch {
            while (attempt == generation) {
                delay(500L)
                if (!session.isConnected) {
                    stop(Phase.DISCONNECTED)
                    break
                }
                refreshReceiverState()
            }
        }
        service.connect(onReady = { runtime ->
            if (attempt == generation) {
                preparation = scope.launch {
                    var opened: CastLocalSession? = null
                    try {
                        withContext(Dispatchers.IO) {
                            opened = CastLocalSession.open(runtime, receiver, catalogue, selection) { item ->
                                privacy.permits(item) && stillShareable(item)
                            }
                        }
                        if (attempt != generation) return@launch
                        val active = opened ?: error("No eligible Cast endpoint")
                        val media = active.media(mediaId) ?: error("Movie outside Cast scope")
                        receiverMediaUrl = media.url
                        local = active
                        opened = null
                        val title = catalogue.firstOrNull { it.id == mediaId }?.title.orEmpty()
                        playback.load(session, media, title, positionMs, autoplay) { phase ->
                            if (attempt == generation) {
                                when (phase) {
                                    CastPlaybackCoordinator.Phase.FAILED -> stop(Phase.FAILED)
                                    CastPlaybackCoordinator.Phase.DISCONNECTED -> stop(Phase.DISCONNECTED)
                                    else -> mutableState.value = Phase.valueOf(phase.name)
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        if (attempt == generation) stop(Phase.FAILED)
                    } finally {
                        opened?.close()
                        preparation = null
                    }
                }
            }
        }, onFailure = { if (attempt == generation) stop(Phase.FAILED) })
    }

    private fun controlledClient(): com.google.android.gms.cast.framework.media.RemoteMediaClient? {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (mutableState.value !in setOf(Phase.PLAYING, Phase.PAUSED)) return null
        val session = receiverSession?.takeIf { it.isConnected } ?: return null
        val client = session.remoteMediaClient ?: return null
        return client.takeIf { receiverMediaUrl != null && it.mediaStatus?.mediaInfo?.contentId == receiverMediaUrl }
    }

    /** Sample only the confirmed media owned by this session; never publish its tokenized URL. */
    private fun refreshReceiverState() {
        mutableReceiverState.value = runCatching {
            val client = controlledClient() ?: return@runCatching null
            val session = receiverSession ?: return@runCatching null
            val status = client.mediaStatus ?: return@runCatching null
            val duration = client.streamDuration.takeIf { it > 0L }
            val position = client.approximateStreamPosition.coerceAtLeast(0L)
            ReceiverState(
                status = when (status.playerState) {
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PLAYING -> ReceiverStatus.PLAYING
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PAUSED -> ReceiverStatus.PAUSED
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_BUFFERING -> ReceiverStatus.BUFFERING
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE -> ReceiverStatus.IDLE
                    else -> ReceiverStatus.UNKNOWN
                },
                positionMs = if (duration != null) position.coerceAtMost(duration) else position,
                durationMs = duration,
                volume = runCatching { session.volume.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) }.getOrNull(),
                muted = runCatching { session.isMute }.getOrNull(),
            )
        }.getOrNull()
    }

    fun remotePlay(): Boolean = runCatching {
        val client = controlledClient() ?: return false
        client.play()
        true
    }.getOrDefault(false)

    fun remotePause(): Boolean = runCatching {
        val client = controlledClient() ?: return false
        client.pause()
        true
    }.getOrDefault(false)

    fun remoteSeek(positionMs: Long): Boolean = runCatching {
        val client = controlledClient() ?: return false
        val duration = client.streamDuration
        val target = positionMs.coerceAtLeast(0L).let { if (duration > 0) it.coerceAtMost(duration) else it }
        client.seek(com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(target).build())
        true
    }.getOrDefault(false)

    fun remoteVolume(volume: Double): Boolean = runCatching {
        if (!volume.isFinite() || controlledClient() == null) return false
        val session = receiverSession ?: return false
        session.setVolume(volume.coerceIn(0.0, 1.0))
        true
    }.getOrDefault(false)

    /** Explicit return: resume locally only after the owned receiver acknowledges stop. */
    fun returnToLocal(onResult: (ReceiverState?) -> Unit) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val client = controlledClient()
        if (client == null) { onResult(null); return }
        refreshReceiverState()
        val snapshot = mutableReceiverState.value
        if (snapshot == null) { onResult(null); return }
        val attempt = generation
        runCatching {
            client.stop().setResultCallback { result ->
                if (attempt != generation || !result.status.isSuccess) {
                    onResult(null)
                } else {
                    stop()
                    onResult(snapshot)
                }
            }
        }.onFailure { onResult(null) }
    }

    fun stop(finalPhase: Phase = Phase.IDLE) {
        check(Looper.myLooper() == Looper.getMainLooper())
        generation++
        receiverSession = null
        receiverMediaUrl = null
        mutableReceiverState.value = null
        connectionWatch?.cancel()
        connectionWatch = null
        playback.close()
        preparation?.cancel()
        local?.close()
        local = null
        service.close()
        mutableState.value = finalPhase
    }

    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (disposed) return
        disposed = true
        stop()
        scope.cancel()
    }
}
