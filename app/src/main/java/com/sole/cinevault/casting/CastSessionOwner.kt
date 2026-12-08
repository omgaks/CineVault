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
    private var local: CastLocalSession? = null
    private var preparation: Job? = null
    private var generation = 0L
    private var disposed = false
    private var connectionWatch: Job? = null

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
        val attempt = ++generation
        mutableState.value = Phase.PREPARING
        connectionWatch = scope.launch {
            while (attempt == generation) {
                delay(500L)
                if (!session.isConnected) {
                    stop(Phase.DISCONNECTED)
                    break
                }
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

    fun stop(finalPhase: Phase = Phase.IDLE) {
        check(Looper.myLooper() == Looper.getMainLooper())
        generation++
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
