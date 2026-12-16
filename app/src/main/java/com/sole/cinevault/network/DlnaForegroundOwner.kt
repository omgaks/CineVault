package com.sole.cinevault.network

import android.content.Context
import android.os.Looper
import com.sole.cinevault.casting.CastServiceController
import com.sole.cinevault.casting.CastStreamingRuntime
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Retain at player scope, not inside the CONNECT sheet. All entry points are main-thread only. */
internal class DlnaForegroundOwner(context: Context) : AutoCloseable {
    private val controller = CastServiceController(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutablePhase = MutableStateFlow(DlnaSessionOwner.Phase.IDLE)
    val phase = mutablePhase.asStateFlow()
    private var owner: DlnaSessionOwner? = null
    private var startup: Job? = null
    private var cleanup: Job? = null
    private var generation = 0L
    private var disposed = false
    private fun mainThread() = check(Looper.myLooper() == Looper.getMainLooper())

    fun start(
        renderer: DiscoveredDlnaRenderer,
        catalogue: List<CineVaultDirectMedia>,
        currentPath: String,
        title: String,
        positionMs: Long,
        playWhenReady: Boolean,
        stillShareable: (CineVaultDirectMedia) -> Boolean,
    ): Boolean {
        mainThread()
        if (disposed || startup != null || owner != null || cleanup != null) return false
        val ticket = ++generation
        mutablePhase.value = DlnaSessionOwner.Phase.PREPARING
        val binding = CompletableDeferred<CastStreamingRuntime>()
        startup = scope.launch(start = CoroutineStart.LAZY) {
            try {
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
                val active = DlnaSessionOwner(runtime)
                owner = active
                val confirmed = active.start(renderer, catalogue, currentPath, title, stillShareable)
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

    private fun monitorReceiver(active: DlnaSessionOwner, ticket: Long) {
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
                            val now = android.os.SystemClock.elapsedRealtime()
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
                            mutableReceiverPosition.value = position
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
                delay(2000L)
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
        return dispatchTransport({ it.seek(positionMs) }, onResult)
    }

    fun setVolume(volume: Int, onResult: (Boolean) -> Unit): Boolean {
        mainThread()
        if (volume !in 0..100) return false
        return dispatchTransport({ it.setVolume(volume) }, onResult)
    }

    fun setMute(muted: Boolean, onResult: (Boolean) -> Unit): Boolean =
        dispatchTransport({ it.setMute(muted) }, onResult)

    private fun dispatchTransport(
        command: suspend (DlnaSessionOwner) -> Boolean,
        onResult: (Boolean) -> Unit,
    ): Boolean {
        mainThread()
        val active = owner ?: return false
        if (disposed || cleanup != null || startup != null ||
            transportJob?.isActive == true ||
            mutablePhase.value != DlnaSessionOwner.Phase.PLAYING) return false
        val ticket = generation
        ++transportRevision
        mutableReceiverPosition.value = null
        mutableReceiverAudio.value = null
        transportJob = scope.launch(start = CoroutineStart.LAZY) {
            val accepted = try {
                command(active)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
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
                monitoring?.cancelAndJoin()
                transport?.cancelAndJoin()
                pending?.cancelAndJoin()
                confirmed = active?.stop(confirm = onStopped != null) == true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: java.io.IOException) {
                confirmed = false
            } finally {
                controller.close()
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
