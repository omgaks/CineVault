package com.sole.cinevault.network

import android.content.Context
import android.os.Looper
import com.sole.cinevault.casting.CastServiceController
import com.sole.cinevault.casting.CastStreamingRuntime
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Retain at player scope, not inside the CONNECT sheet. All entry points are main-thread only. */
internal class DlnaForegroundOwner internal constructor(
    context: () -> Context,
    private val scope: CoroutineScope,
    private val mainThread: () -> Unit,
    private val now: () -> Long,
    private val waitForPoll: suspend (Long) -> Unit = { delay(it) },
) : AutoCloseable {
    constructor(context: Context) : this(
        { context.applicationContext }, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        { check(Looper.myLooper() == Looper.getMainLooper()) }, { android.os.SystemClock.elapsedRealtime() },
    )
    private val bindingController = lazy { CastServiceController(context()) }
    private val controller by bindingController
    private val mutablePhase = MutableStateFlow(DlnaSessionOwner.Phase.IDLE)
    val phase = mutablePhase.asStateFlow()
    private var owner: RendererControl? = null
    private var startup: Job? = null
    private var cleanup: Job? = null
    private var generation = 0L
    internal val sessionRevision get() = generation
    private var disposed = false


    fun start(
        renderer: DiscoveredDlnaRenderer,
        catalogue: List<CineVaultDirectMedia>,
        currentPath: String,
        title: String,
        positionMs: Long,
        playWhenReady: Boolean,
        stillShareable: (CineVaultDirectMedia) -> Boolean,
    ): Boolean = handover(positionMs, playWhenReady, open = { ticket ->
        val binding = CompletableDeferred<CastStreamingRuntime>()
        controller.connect(
            onReady = { binding.complete(it) },
            onFailure = {
                if (ticket == generation) {
                    if (!binding.completeExceptionally(IllegalStateException("Streaming service unavailable"))) {
                        stopInternal(DlnaSessionOwner.Phase.FAILED)
                    }
                }
            },
        )
        val runtime = withTimeout(10000L) { binding.await() }
        DlnaSessionOwner(runtime)
    }, confirm = { active ->
        active.start(renderer, catalogue, currentPath, title, stillShareable)
    })

    internal fun <T : RendererControl> handover(
        positionMs: Long, playWhenReady: Boolean,
        open: suspend (Long) -> T, confirm: suspend (T) -> Boolean,
    ): Boolean {
        mainThread()
        if (disposed || startup != null || owner != null || cleanup != null) return false
        val ticket = ++generation
        mutablePhase.value = DlnaSessionOwner.Phase.PREPARING
        startup = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val active = open(ticket)
                ensureActive()
                owner = active
                val confirmed = withTimeout(45_000L) { confirm(active) }
                if (ticket != generation) return@launch
                // Transport acceptance alone is insufficient for a resume handoff.
                val aligned = confirmed && (playWhenReady || active.pause()) &&
                    (positionMs < 1000L || active.seek(positionMs)) &&
                    (playWhenReady || withTimeoutOrNull(6000L) {
                        while (active.receiverStatus() != DlnaPlaybackSession.ReceiverStatus.PAUSED) delay(250L)
                        true
                    } == true)
                if (ticket == generation) {
                    if (aligned) {
                        mutablePhase.value = DlnaSessionOwner.Phase.PLAYING
                        monitorReceiver(active, ticket)
                    }
                    else stopInternal(DlnaSessionOwner.Phase.FAILED)
                }
            } catch (timeout: TimeoutCancellationException) {
                if (ticket == generation) stopInternal(DlnaSessionOwner.Phase.FAILED)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (ticket == generation) stopInternal(DlnaSessionOwner.Phase.FAILED)
            } finally {
                if (ticket == generation) startup = null
            }
        }
        startup?.start()
        return true
    }

    private var transportJob: Job? = null
    private var transportRevision = 0L
    private var monitoringJob: Job? = null
    private val mutableReceiverStatus = MutableStateFlow(DlnaPlaybackSession.ReceiverStatus.UNKNOWN)
    val receiverStatus = mutableReceiverStatus.asStateFlow()
    private val mutableReceiverPosition = MutableStateFlow<DlnaPlaybackSession.ReceiverPosition?>(null)
    val receiverPosition = mutableReceiverPosition.asStateFlow()

    private val mutableReceiverAudio = MutableStateFlow<DlnaPlaybackSession.ReceiverAudio?>(null)
    val receiverAudio = mutableReceiverAudio.asStateFlow()

    private fun monitorReceiver(active: RendererControl, ticket: Long) {
        monitoringJob?.cancel()
        monitoringJob = scope.launch {
            var unavailableSince: Long? = null
            while (isActive && ticket == generation && owner === active) {
                if (transportJob?.isActive != true) {
                    val revision = transportRevision
                    val status = try {
                        active.receiverStatus()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        DlnaPlaybackSession.ReceiverStatus.UNKNOWN
                    }
                    if (ticket == generation && owner === active && !disposed && revision == transportRevision) {
                        mutableReceiverStatus.value = status
                        if (status == DlnaPlaybackSession.ReceiverStatus.UNKNOWN) {
                            val now = now()
                            val since = unavailableSince ?: now
                            unavailableSince = since
                            if (now - since >= 30_000L) {
                                stopInternal(DlnaSessionOwner.Phase.FAILED)
                                return@launch
                            }
                        } else unavailableSince = null
                    }
                    if (ticket == generation && owner === active && !disposed && revision == transportRevision && transportJob?.isActive != true) {
                        val position = if (status == DlnaPlaybackSession.ReceiverStatus.PLAYING ||
                            status == DlnaPlaybackSession.ReceiverStatus.PAUSED ||
                            status == DlnaPlaybackSession.ReceiverStatus.BUFFERING) {
                            try {
                                active.receiverPosition()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                null
                            }
                        } else null
                        if (ticket == generation && owner === active && !disposed && revision == transportRevision && transportJob?.isActive != true) {
                            if (position != null) mutableReceiverPosition.value = position
                        }
                    }
                }
                if (ticket == generation && owner === active && !disposed && transportJob?.isActive != true) {
                    val revision = transportRevision
                    val audio = try {
                        active.receiverAudio()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (ticket == generation && owner === active && !disposed &&
                        revision == transportRevision && transportJob?.isActive != true) {
                        mutableReceiverAudio.value = audio
                    }
                }
                waitForPoll(2000L)
            }
        }
    }

    fun play(onResult: (Boolean) -> Unit): Boolean =
        dispatchTransport({ it.play() }, onResult)

    fun pause(onResult: (Boolean) -> Unit): Boolean =
        dispatchTransport({ it.pause() }, onResult)

    fun seek(positionMs: Long, onResult: (Boolean) -> Unit): Boolean {
        mainThread()
        if (positionMs < 0L) return false
        return dispatchTransport({ it.seek(positionMs) }, onResult, refreshPosition = true)
    }

    fun setVolume(volume: Int, onResult: (Boolean) -> Unit): Boolean {
        mainThread()
        if (volume !in 0..100) return false
        return dispatchTransport({ it.setVolume(volume) }, onResult)
    }

    fun setMute(muted: Boolean, onResult: (Boolean) -> Unit): Boolean =
        dispatchTransport({ it.setMute(muted) }, onResult)

    private fun dispatchTransport(
        command: suspend (RendererControl) -> Boolean,
        onResult: (Boolean) -> Unit,
        refreshPosition: Boolean = false,
    ): Boolean {
        mainThread()
        val active = owner ?: return false
        if (disposed || cleanup != null || startup != null ||
            transportJob?.isActive == true ||
            mutablePhase.value != DlnaSessionOwner.Phase.PLAYING) return false
        val ticket = generation
        ++transportRevision
        transportJob = scope.launch(start = CoroutineStart.LAZY) {
            val accepted = try {
                val success = command(active)
                ensureActive()
                if (success && refreshPosition && ticket == generation && owner === active) {
                    val position = active.receiverPosition()
                    if (position != null && ticket == generation && owner === active) {
                        mutableReceiverPosition.value = position
                    }
                }
                success
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            ensureActive()
            if (ticket == generation && owner === active && !disposed) onResult(accepted)
        }
        transportJob?.start()
        return true
    }

    fun stop() {
        mainThread()
        stopInternal(DlnaSessionOwner.Phase.IDLE)
    }

    fun returnToDevice(onStopped: (Boolean) -> Unit) {
        mainThread()
        if (cleanup != null || disposed || mutablePhase.value != DlnaSessionOwner.Phase.PLAYING) return
        stopInternal(DlnaSessionOwner.Phase.IDLE, onStopped)
    }

    private fun stopInternal(finalPhase: DlnaSessionOwner.Phase, onStopped: ((Boolean) -> Unit)? = null) {
        if (cleanup != null) return
        ++generation
        val monitoring = monitoringJob
        monitoringJob = null
        mutableReceiverStatus.value = DlnaPlaybackSession.ReceiverStatus.UNKNOWN
        mutableReceiverPosition.value = null
        mutableReceiverAudio.value = null
        val transport = transportJob
        transportJob = null
        val pending = startup
        startup = null
        val active = owner
        owner = null
        cleanup = scope.launch(start = CoroutineStart.LAZY) {
            var confirmed = false
            try {
                // Revoke all work before waiting for any non-cooperative network read.
                transport?.cancel()
                pending?.cancel()
                monitoring?.cancelAndJoin()
                transport?.cancelAndJoin()
                pending?.cancelAndJoin()
                confirmed = active?.stop(confirm = onStopped != null) == true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: java.io.IOException) {
                confirmed = false
            } finally {
                if (bindingController.isInitialized()) controller.close()
                mutablePhase.value = finalPhase
                cleanup = null
                if (disposed) scope.cancel() else onStopped?.invoke(confirmed)
            }
        }
        cleanup?.start()
    }

    override fun close() {
        mainThread()
        if (disposed) return
        disposed = true
        stopInternal(DlnaSessionOwner.Phase.IDLE)
    }
}
