package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.net.URI
import org.junit.Assert.*
import org.junit.Test

class BrowserApprovalTest {
    private val origin = URI("https://sender.example")
    private var now = 0L
    private var profile = 1L
    private var visible = true
    private val movie = ShareableLibraryItem("x", "/x.mp4", "films", false)
    private fun newGrant(scope: CastLibraryScope = CastLibraryScope.CURRENT_MOVIE) = BrowserApproval(
        CastLibrarySelection(scope, "x", setOf("x"), setOf("films")), { profile }, { now }, { visible })

    @Test fun twoSidedConsentAndOneUse() {
        val grant = newGrant()
        assertNull(grant.invite(URI("http://sender.example")))
        val fragment = URI(grant.invite(origin)!!).fragment
        assertNull(grant.request(fragment, "tv", false))
        assertNull(grant.request("0".repeat(64), "tv", true))
        val id = grant.request(fragment, "tv", true)!!
        assertNull(grant.request(fragment, "other", true))
        assertNull(grant.approve(id, "other"))
        val token = grant.approve(id, "tv")!!
        assertNull(grant.approve(id, "tv"))
        assertFalse(grant.permits("other", token, movie))
        assertTrue(grant.permits("tv", token, movie))
        assertFalse(grant.permits("tv", token, movie.copy(id = "y")))
        profile++
        assertFalse(grant.permits("tv", token, movie))
        profile--
        assertFalse(grant.permits("tv", token, movie))
    }

    @Test fun scopesNeverOverridePrivacyOrRevocation() {
        for (scope in CastLibraryScope.entries) {
            val grant = newGrant(scope)
            val code = URI(grant.invite(origin)!!).fragment
            val token = grant.approve(grant.request(code, "tv", true)!!, "tv")!!
            assertTrue(grant.permits("tv", token, movie))
            assertFalse(grant.permits("tv", token, movie.copy(isVaultOrSecret = true)))
            visible = false
            assertFalse(grant.permits("tv", token, movie))
            visible = true
            grant.close()
            assertFalse(grant.permits("tv", token, movie))
        }
    }

    @Test fun expiryBeforeAndAfterApproval() {
        val grant = newGrant()
        val code = URI(grant.invite(origin)!!).fragment
        now = 90_000
        assertNull(grant.request(code, "tv", true))
        val fresh = newGrant()
        val id = fresh.request(URI(fresh.invite(origin)!!).fragment, "tv", true)!!
        val token = fresh.approve(id, "tv")!!
        now += 1_800_000
        assertFalse(fresh.permits("tv", token, movie))
    }
}
