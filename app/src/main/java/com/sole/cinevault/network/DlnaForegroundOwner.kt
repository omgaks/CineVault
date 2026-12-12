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
                if (ticket == generation) {
                    if (confirmed) mutablePhase.value = DlnaSessionOwner.Phase.PLAYING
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

    fun stop() {
        mainThread()
        stopInternal(DlnaSessionOwner.Phase.IDLE)
    }

    private fun stopInternal(finalPhase: DlnaSessionOwner.Phase) {
        if (cleanup != null) return
        ++generation
        val pending = startup
        startup = null
        val active = owner
        owner = null
        cleanup = scope.launch(start = CoroutineStart.LAZY) {
            try {
                pending?.cancelAndJoin()
                active?.stop()
            } finally {
                controller.close()
                mutablePhase.value = finalPhase
                cleanup = null
                if (disposed) scope.cancel()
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
