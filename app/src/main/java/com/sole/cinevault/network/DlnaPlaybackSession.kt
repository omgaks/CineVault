package com.sole.cinevault.network

import com.sole.cinevault.casting.CastStreamingRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** One exclusive streaming runtime per session. Caller owns the confirmed session.
 * Start and close must be serialized by the eventual player owner. */
internal class DlnaPlaybackSession private constructor(
    private val local: DlnaLocalSession,
    private val commands: DlnaTransportCommands,
) : AutoCloseable {
    override fun close() = local.close()

    companion object {
        suspend fun start(
            runtime: CastStreamingRuntime,
            renderer: DiscoveredDlnaRenderer,
            catalogue: List<CineVaultDirectMedia>,
            currentPath: String,
            title: String,
            stillShareable: (CineVaultDirectMedia) -> Boolean,
        ): DlnaPlaybackSession? {
            var local: DlnaLocalSession? = null
            var transferred = false
            try {
                withContext(Dispatchers.IO) {
                    local = DlnaLocalSession.open(runtime, renderer, catalogue, currentPath, stillShareable)
                }
                val opened = local ?: return null
                val media = withContext(Dispatchers.IO) { opened.media() } ?: return null
                val commands = DlnaTransportCommands(renderer)
                if (commands.setMedia(media, title) != DlnaCommandResult.ACCEPTED) return null
                if (commands.currentUri() != media.url) return null
                if (commands.play() != DlnaCommandResult.ACCEPTED) return null
                if (!awaitDlnaPlayback(renderer, media)) return null
                coroutineContext.ensureActive()
                if (withContext(Dispatchers.IO) { opened.media()?.url } != media.url) return null
                coroutineContext.ensureActive()
                return DlnaPlaybackSession(opened, commands).also { transferred = true }
            } finally {
                if (!transferred) withContext(NonCancellable + Dispatchers.IO) {
                    local?.close()
                }
            }
        }
    }
}
