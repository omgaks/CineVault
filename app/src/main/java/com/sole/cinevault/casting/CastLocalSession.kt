package com.sole.cinevault.casting

import com.sole.cinevault.network.CineVaultDirectMedia
import com.sole.cinevault.network.ShareableLibraryItem
import java.net.InetAddress

/** Prepared on an IO dispatcher by the session owner. Closing revokes the endpoint. */
class CastLocalSession private constructor(
    private val runtime: CastStreamingRuntime,
    private val address: java.net.Inet4Address,
    private val endpoint: CastStreamingRuntime.Endpoint,
    private val allowed: Map<String, CineVaultDirectMedia>,
    private val stillShareable: (CineVaultDirectMedia) -> Boolean,
) : AutoCloseable {
    @Volatile private var closed = false

    enum class RouteHealth { MATCHED, CHANGED, UNAVAILABLE }

    /** IO only: compare the current OS route with the address bound by this session. */
    fun routeHealth(receiver: InetAddress): RouteHealth {
        if (closed || !runtime.isActive()) return RouteHealth.UNAVAILABLE
        val current = castLocalAddress(receiver) ?: return RouteHealth.UNAVAILABLE
        return if (current == address) RouteHealth.MATCHED else RouteHealth.CHANGED
    }

    fun availableMedia(): List<CineVaultDirectMedia> {
        if (closed || !runtime.isActive()) return emptyList()
        return allowed.values.filter { it.file.isFile && stillShareable(it) }.sortedBy { it.title.lowercase() }
    }

    fun media(id: String): CastReceiverMedia? {
        if (closed || !runtime.isActive()) return null
        val item = allowed[id] ?: return null
        if (!item.file.isFile || !stillShareable(item)) return null
        return prepareCastReceiverMedia(address, endpoint.port, endpoint.token, id, item.file.name)
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runtime.close()
    }

    companion object {
        /** The caller must provide a fresh catalogue and an authoritative, thread-safe privacy check.
         * The runtime must be exclusively owned by this session until close. */
        fun open(
            runtime: CastStreamingRuntime,
            receiver: InetAddress,
            catalogue: List<CineVaultDirectMedia>,
            selection: CastLibrarySelection,
            stillShareable: (CineVaultDirectMedia) -> Boolean,
        ): CastLocalSession? {
            val address = castLocalAddress(receiver) ?: return null
            val plan = planCastSelection(catalogue, selection) ?: return null
            val allowed = plan.media.filter {
                castMediaMimeType(it.file.name) != null && stillShareable(it)
            }.associateBy { it.id }
            if (allowed.isEmpty()) return null
            val endpoint = runtime.start(address, receiver, plan.selection) { id ->
                val item = allowed[id]
                if (item == null || !item.file.isFile || !stillShareable(item)) null
                else castMediaMimeType(item.file.name)?.let { mime ->
                    CastMediaServer.Media(
                        ShareableLibraryItem(item.id, item.file.absolutePath, item.folderId, item.isVaultOrSecret),
                        item.file, mime,
                    )
                }
            }
            return CastLocalSession(runtime, address, endpoint, allowed, stillShareable)
        }
    }
}
