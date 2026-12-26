package com.sole.cinevault.casting

/** Pure policy: no receiver access or local playback mutation occurs here. */
object CastHandoverPolicy {
    enum class Source { PUBLIC_HTTP, LOCAL_FILE, PRIVATE_NETWORK, SECRET }
    enum class Route { DIRECT, SECURE_BRIDGE_REQUIRED, BLOCKED }
    fun route(source: Source): Route = when (source) {
        Source.PUBLIC_HTTP -> Route.DIRECT
        Source.LOCAL_FILE, Source.PRIVATE_NETWORK -> Route.SECURE_BRIDGE_REQUIRED
        Source.SECRET -> Route.BLOCKED
    }

    /** Keep local playback until the selected receiver acknowledges media load. */
    fun shouldPauseLocal(receiverConnected: Boolean, mediaLoadConfirmed: Boolean): Boolean =
        receiverConnected && mediaLoadConfirmed

    fun resumePosition(remotePositionMs: Long?, lastKnownPositionMs: Long): Long =
        (remotePositionMs?.takeIf { it >= 0 } ?: lastKnownPositionMs).coerceAtLeast(0)
}
