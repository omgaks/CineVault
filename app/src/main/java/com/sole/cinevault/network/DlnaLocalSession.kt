package com.sole.cinevault.network

import com.sole.cinevault.casting.CastLocalSession
import com.sole.cinevault.casting.CastStreamingRuntime
import com.sole.cinevault.casting.CastReceiverMedia
import com.sole.cinevault.casting.CastLibraryScope
import com.sole.cinevault.casting.prepareCastStartRequest
import java.net.InetAddress
import java.net.URI

/** IO only. Caller exclusively owns the supplied streaming runtime until close. */
internal class DlnaLocalSession private constructor(
    private val local: CastLocalSession,
    val renderer: DiscoveredDlnaRenderer,
    private val mediaId: String,
) : AutoCloseable {
    fun media(): CastReceiverMedia? = local.media(mediaId)
    override fun close() = local.close()

    companion object {
        fun open(
            runtime: CastStreamingRuntime,
            renderer: DiscoveredDlnaRenderer,
            catalogue: List<CineVaultDirectMedia>,
            currentPath: String,
            stillShareable: (CineVaultDirectMedia) -> Boolean,
        ): DlnaLocalSession? {
            val host = runCatching { URI(renderer.device.location).host }.getOrNull() ?: return null
            if (!rendererDescriptionMatchesPeer(renderer.device.location, host)) return null
            if (rendererControlUrl(renderer.device.location, renderer.description.transport.controlUrl) == null) return null
            val request = prepareCastStartRequest(catalogue, currentPath, 0L, false,
                CastLibraryScope.CURRENT_MOVIE, emptySet(), emptySet()) ?: return null
            val receiver = InetAddress.getByName(host)
            val local = CastLocalSession.open(runtime, receiver, request.plan.media,
                request.plan.selection, stillShareable) ?: return null
            var transferred = false
            try {
                if (local.media(request.mediaId) == null) return null
                return DlnaLocalSession(local, renderer, request.mediaId).also { transferred = true }
            } finally {
                if (!transferred) local.close()
            }
        }
    }
}
