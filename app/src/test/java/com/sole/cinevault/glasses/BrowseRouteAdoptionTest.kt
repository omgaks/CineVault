package com.sole.cinevault.glasses

import com.sole.cinevault.glasses.display.CineVaultRenderSessionId
import com.sole.cinevault.glasses.display.CineVaultSharedAppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * B11-01 (b10 T1 lines 36-55): the display is removed and re-added on a hardware switch, so a
 * fresh glasses copy composes while the tablet shows a film's page. This drives the two route
 * effects of CineVaultApp (publish own route / follow the session) for both screens over the
 * real shared session state and the real mirror rules, in random effect orders.
 */
class BrowseRouteAdoptionTest {
    private val film = "/films/a.mkv"

    private class Screen(val host: Boolean, var route: BrowseRoute) {
        var first = true
        var pendingPublish = true
        var pendingFollow: BrowseRoute? = null
    }

    private fun publish(state: CineVaultSharedAppState, route: BrowseRoute) = when (route) {
        is BrowseRoute.Tab -> state.selectTab(route.index)
        is BrowseRoute.Detail -> state.openDetail("detail:${route.videoPath}")
        is BrowseRoute.TvGroup -> state.openTvGroup("tv:${route.showName}")
    }

    private fun sessionRoute(state: CineVaultSharedAppState) = state.snapshot.let {
        browseRouteFromSession(it.selectedTab, it.selectedVideoKey, it.selectedDetailKey, it.selectedTvGroupKey)
    }

    /** Returns the tablet's final page. [adopt] = the b11 rule; false = b10 behaviour. */
    private fun run(seed: Int, adopt: Boolean): BrowseRoute {
        val state = CineVaultSharedAppState(CineVaultRenderSessionId(1L))
        state.openDetail("detail:$film")
        val tablet = Screen(host = true, route = BrowseRoute.Detail(film)).apply { first = false; pendingPublish = false }
        val glasses = Screen(host = false, route = BrowseRoute.Tab(0)).apply { pendingFollow = sessionRoute(state) }
        val screens = listOf(tablet, glasses)
        val random = Random(seed)
        repeat(200) {
            val work = screens.flatMap { s -> listOfNotNull(s.takeIf { it.pendingPublish }?.let { s to true },
                s.takeIf { it.pendingFollow != null }?.let { s to false }) }
            if (work.isEmpty()) return tablet.route
            val (screen, isPublish) = work[random.nextInt(work.size)]
            if (isPublish) {
                screen.pendingPublish = false
                val first = screen.first
                screen.first = false
                val session = sessionRoute(state)
                if (adopt && shouldAdoptSessionRoute(screen.host, first, screen.route, session)) return@repeat
                if (session != screen.route) {
                    publish(state, screen.route)
                    screens.forEach { it.pendingFollow = sessionRoute(state) }
                }
            } else {
                val target = screen.pendingFollow
                screen.pendingFollow = null
                if (shouldFollowMirror(screen.route, target)) {
                    screen.route = target!!
                    screen.pendingPublish = true
                }
            }
        }
        return tablet.route
    }

    @Test
    fun freshGlassesCopyNeverPullsTheTabletOffItsFilmPage() {
        repeat(500) { seed -> assertEquals("seed $seed", BrowseRoute.Detail(film), run(seed, adopt = true)) }
    }

    @Test
    fun b10BehaviourLosesTheFilmPageInSomeOrders() {
        // Fails-on-baseline evidence: without adoption some orders send the tablet Home.
        assertTrue((0 until 500).any { run(it, adopt = false) != BrowseRoute.Detail(film) })
    }

    @Test
    fun onlyTheGlassesCopyAdoptsAndOnlyOnItsFirstPublish() {
        val detail = BrowseRoute.Detail(film)
        assertTrue(shouldAdoptSessionRoute(isHostCopy = false, firstPublish = true, local = BrowseRoute.Tab(0), session = detail))
        assertFalse(shouldAdoptSessionRoute(isHostCopy = true, firstPublish = true, local = BrowseRoute.Tab(0), session = detail))
        assertFalse(shouldAdoptSessionRoute(isHostCopy = false, firstPublish = false, local = BrowseRoute.Tab(0), session = detail))
        assertFalse(shouldAdoptSessionRoute(isHostCopy = false, firstPublish = true, local = BrowseRoute.Tab(0), session = BrowseRoute.Tab(0)))
    }

    @Test
    fun routeLabelsCarryNoPathOrTitle() {
        val label = routeLabel(BrowseRoute.Detail("/storage/emulated/0/Movies/Promare.mkv"))
        assertTrue(label, label.startsWith("detail#"))
        assertFalse(label.contains("Promare"))
        assertEquals("tab2", routeLabel(BrowseRoute.Tab(2)))
    }

    @Test
    fun churnMeterFlagsPingPongOnce() {
        val meter = RouteChurnMeter(windowMs = 3_000, limit = 6)
        val flagged = (0 until 10).mapNotNull { meter.record(it * 100L) }
        assertEquals(listOf(7), flagged)
        assertEquals(null, RouteChurnMeter().record(0))
    }
}
