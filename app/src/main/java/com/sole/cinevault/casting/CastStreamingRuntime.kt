package com.sole.cinevault.casting

import android.content.Context
import com.sole.cinevault.network.CineVaultSharingLocks
import java.net.InetAddress

/** A closed service lease can never be restarted by delayed IO or network recovery. */
class CastStreamingRuntime internal constructor(
    private val now: () -> Long,
    private val started: () -> Unit,
    private val activity: () -> Unit,
    private val release: () -> Unit,
) : AutoCloseable {
    private constructor(locks: CineVaultSharingLocks) : this(
        { android.os.SystemClock.elapsedRealtime() }, locks::onSharingStarted, locks::onActivity, locks::releaseAll,
    )
    constructor(context: Context) : this(CineVaultSharingLocks(context.applicationContext))

    @Volatile internal var closed = false
        private set
    private var deadline: Long? = null
    private var server: CastMediaServer? = null
    private var authorization: CastMediaAuthorization? = null
    private var generation = 0L

    class Endpoint internal constructor(
        val port: Int,
        val token: String,
    ) {
        override fun toString(): String = "CastEndpoint(port=$port)"
    }

    @Synchronized
    fun start(
        bindAddress: InetAddress,
        receiverAddress: InetAddress,
        selection: CastLibrarySelection,
        lifetimeMs: Long = 4 * 60 * 60 * 1000L,
        resolve: (String) -> CastMediaServer.Media?,
    ): Endpoint {
        check(!closed)
        val limit = deadline ?: (now() + lifetimeMs)
        check(now() < limit)
        releaseEndpoint()
        val current = ++generation
        val auth = CastMediaAuthorization(now)
        val token = auth.issue(selection, lifetimeMs, limit)
        val candidate = CastMediaServer(auth, resolve) {
            synchronized(this) {
                if (generation == current && server != null) activity()
            }
        }
        try {
            val port = candidate.start(bindAddress, receiverAddress)
            authorization = auth
            server = candidate
            deadline = limit
            started()
            return Endpoint(port, token)
        } catch (failure: Throwable) {
            candidate.close()
            releaseEndpoint()
            throw failure
        }
    }

    @Synchronized
    fun isActive(): Boolean = server != null && remainingMs() > 0

    @Synchronized
    fun remainingMs(): Long = authorization?.remainingMs() ?: 0L

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        releaseEndpoint()
    }

    private fun releaseEndpoint() {
        generation++
        val previous = server
        server = null
        authorization?.revoke()
        authorization = null
        try {
            previous?.close()
        } finally {
            release()
        }
    }
}
