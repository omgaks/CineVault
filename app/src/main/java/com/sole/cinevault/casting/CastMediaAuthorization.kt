package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.security.MessageDigest
import java.security.SecureRandom

/** In-memory capability for one selected receiver session; never persisted or logged. */
class CastMediaAuthorization(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private data class Grant(
        val digest: ByteArray,
        val expiresAt: Long,
        val selection: CastLibrarySelection,
    )
    private var grant: Grant? = null

    @Synchronized
    fun issue(selection: CastLibrarySelection, ttlMs: Long = 4 * 60 * 60 * 1000L, deadline: Long = Long.MAX_VALUE): String {
        require(ttlMs in 1..(24 * 60 * 60 * 1000L))
        val token = ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val now = nowMs()
        require(deadline > now)
        grant = Grant(
            digest(token), minOf(now + ttlMs, deadline),
            selection.copy(mediaIds = selection.mediaIds.toSet(), folderIds = selection.folderIds.toSet()),
        )
        return token
    }

    @Synchronized
    internal fun authenticates(token: String?): Boolean {
        val active = grant ?: return false
        if (nowMs() >= active.expiresAt) {
            grant = null
            return false
        }
        if (token == null || token.length != 64 ||
            !MessageDigest.isEqual(active.digest, digest(token))) return false
        return true
    }

    @Synchronized
    fun permits(token: String?, item: ShareableLibraryItem): Boolean {
        if (!authenticates(token)) return false
        return filterCastLibrary(listOf(item), grant!!.selection).isNotEmpty()
    }

    @Synchronized
    fun remainingMs(): Long {
        val active = grant ?: return 0
        val remaining = (active.expiresAt - nowMs()).coerceAtLeast(0)
        if (remaining == 0L) grant = null
        return remaining
    }

    @Synchronized
    fun revoke() { grant = null }

    private fun digest(token: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
}
