package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom

/** One invitation per instance. Only a trusted TLS endpoint may supply the transport peer.
 * Match the displayed request ID on both devices before approving. Never log the fragment. */
internal class BrowserApproval(
    selection: CastLibrarySelection,
    private val profileRevision: () -> Long,
    private val now: () -> Long,
    private val liveAccess: (ShareableLibraryItem) -> Boolean,
) {
    private val scope = selection.copy(mediaIds = selection.mediaIds.toSet(), folderIds = selection.folderIds.toSet())
    private val owner = profileRevision()
    private val authorization = CastMediaAuthorization(now)
    private val started = now()
    private var challenge: ByteArray? = null
    private var peer: String? = null
    private var pending: String? = null
    private var closed = false
    private var issued = false
    private val random = SecureRandom()

    private fun nonce(size: Int) = ByteArray(size).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    private fun digest(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())

    private fun valid(): Boolean {
        val age = now() - started
        if (closed || profileRevision() != owner || age < 0 ||
            (issued && authorization.remainingMs() == 0L) || (!issued && age >= 90_000L)) {
            close()
            return false
        }
        return true
    }

    @Synchronized fun invite(origin: URI): String? {
        if (!valid() || issued || challenge != null || pending != null ||
            origin.scheme != "https" || origin.host == null || origin.userInfo != null ||
            origin.rawPath.isNotEmpty() || origin.rawQuery != null || origin.rawFragment != null) return null
        val code = nonce(32)
        challenge = digest(code)
        return "$origin/receiver#$code"
    }

    @Synchronized fun request(code: String, connection: String, consent: Boolean): String? {
        val expected = challenge ?: return null
        if (!valid() || !consent || connection.isBlank() || code.length != 64 ||
            !MessageDigest.isEqual(expected, digest(code))) return null
        challenge = null
        peer = connection
        return nonce(6).also { pending = it }
    }

    @Synchronized fun approve(requestId: String, connection: String): String? {
        if (!valid() || pending != requestId || peer != connection) return null
        pending = null
        issued = true
        return authorization.issue(scope, ttlMs = 30 * 60_000L)
    }

    /** Check each range and during streaming. Resolve the item from the sender's catalogue. */
    fun permits(connection: String, token: String?, item: ShareableLibraryItem): Boolean =
        synchronized(this) { valid() && issued && peer == connection && authorization.permits(token, item) } && liveAccess(item) && alive()

    @Synchronized fun alive() = valid()

    fun response(connection: String, token: String?, item: ShareableLibraryItem,
        method: String, size: Long, mime: String, range: String?): CastMediaResponse =
        if (permits(connection, token, item)) planCastMediaResponse(authorization, token, item, method, size, mime, range)
        else CastMediaResponse(403)

    @Synchronized fun close() {
        closed = true
        challenge = null
        pending = null
        peer = null
        authorization.revoke()
    }
}
