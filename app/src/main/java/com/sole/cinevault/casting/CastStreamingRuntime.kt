package com.sole.cinevault.casting

import android.content.Context
import com.sole.cinevault.network.CineVaultSharingLocks
import java.net.InetAddress

/** Owned by the future Cast foreground service, independent of Nearby runtime. */
class CastStreamingRuntime(context: Context) : AutoCloseable {
    private val locks = CineVaultSharingLocks(context.applicationContext)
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
        close()
        val current = ++generation
        val auth = CastMediaAuthorization { android.os.SystemClock.elapsedRealtime() }
        val token = auth.issue(selection, lifetimeMs)
        val candidate = CastMediaServer(auth, resolve) {
            synchronized(this) {
                if (generation == current && server != null) locks.onActivity()
            }
        }
        try {
            val port = candidate.start(bindAddress, receiverAddress)
            authorization = auth
            server = candidate
            locks.onSharingStarted()
            return Endpoint(port, token)
        } catch (failure: Throwable) {
            candidate.close()
            locks.releaseAll()
            throw failure
        }
    }

    @Synchronized
    fun isActive(): Boolean = server != null && remainingMs() > 0

    @Synchronized
    fun remainingMs(): Long = authorization?.remainingMs() ?: 0L

    @Synchronized
    override fun close() {
        generation++
        val previous = server
        server = null
        authorization?.revoke()
        authorization = null
        try {
            previous?.close()
        } finally {
            locks.releaseAll()
        }
    }
}
