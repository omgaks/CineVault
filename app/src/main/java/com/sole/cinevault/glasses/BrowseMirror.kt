package com.sole.cinevault.glasses

/**
 * The screens the phone and the glasses copy of CineVault keep in step with each other.
 * Only top-level browsing is mirrored: a tab, a film's detail page, or a TV show page.
 * Playing a film is deliberately NOT mirrored yet (one player must own playback).
 */
internal sealed interface BrowseRoute {
    data class Tab(val index: Int) : BrowseRoute
    data class Detail(val videoPath: String) : BrowseRoute
    data class TvGroup(val showName: String) : BrowseRoute
}

private fun rawIdentity(key: String): String = key.substringAfter(':', missingDelimiterValue = key)

/** The browse screen the shared session describes, or null while a film is playing. */
internal fun browseRouteFromSession(
    selectedTab: Int,
    videoKey: String?,
    detailKey: String?,
    tvGroupKey: String?,
): BrowseRoute? = when {
    videoKey != null -> null
    detailKey != null -> BrowseRoute.Detail(rawIdentity(detailKey))
    tvGroupKey != null -> BrowseRoute.TvGroup(rawIdentity(tvGroupKey))
    else -> BrowseRoute.Tab(selectedTab)
}

/**
 * Follow the other screen only when it is somewhere different from where we already are.
 * A page that is not mirrored (null, e.g. a genre page) is never pulled back to a tab.
 */
internal fun shouldFollowMirror(local: BrowseRoute?, target: BrowseRoute?): Boolean = when (target) {
    null -> false
    is BrowseRoute.Tab -> when (local) {
        is BrowseRoute.Tab -> local != target
        is BrowseRoute.Detail, is BrowseRoute.TvGroup -> true
        null -> false
    }
    else -> local != target
}

/**
 * B11-01: a newly created glasses copy must adopt the session's current page instead of
 * publishing its own starting Home tab. b10 T1: each hardware 2D/3D switch removes and re-adds
 * the display, so a fresh copy is composed while the tablet sits on a film's page; publishing
 * Home first could pull the tablet off that page. Only the glasses copy adopts: the tablet is
 * authoritative, and the process-wide session may hold an old page from an earlier visit.
 */
internal fun shouldAdoptSessionRoute(
    isHostCopy: Boolean,
    firstPublish: Boolean,
    local: BrowseRoute?,
    session: BrowseRoute?,
): Boolean = !isHostCopy && firstPublish && local is BrowseRoute.Tab && session != null && session != local

/** Short stable label for a route in diagnostics: kind plus a hash, never a path or title. */
internal fun routeLabel(route: BrowseRoute?): String = when (route) {
    null -> "none"
    is BrowseRoute.Tab -> "tab${route.index}"
    is BrowseRoute.Detail -> "detail#" + Integer.toHexString(route.videoPath.hashCode()).takeLast(6)
    is BrowseRoute.TvGroup -> "tv#" + Integer.toHexString(route.showName.hashCode()).takeLast(6)
}

/**
 * Counts route changes in a sliding window so a ping-pong between the two screens shows up in the
 * trace even when each single change looks ordinary.
 */
internal class RouteChurnMeter(private val windowMs: Long = 3_000, private val limit: Int = 6) {
    private val times = ArrayDeque<Long>()

    /** Records one change; returns the count when it crosses the limit, otherwise null. */
    fun record(nowMs: Long): Int? {
        times.addLast(nowMs)
        while (times.isNotEmpty() && nowMs - times.first() > windowMs) times.removeFirst()
        return times.size.takeIf { it == limit + 1 }
    }
}

