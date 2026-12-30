package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import org.junit.Assert.*
import org.junit.Test

class CastMediaAuthorizationTest {
    private val movie = ShareableLibraryItem("a", "/a.mp4", "movies", false)
    private val other = movie.copy(id = "b")
    private val secret = movie.copy(isVaultOrSecret = true)
    private val all = CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY)

    @Test fun scopeAndPrivacy() {
        val auth = CastMediaAuthorization()
        val token = auth.issue(CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, currentMediaId = "a"))
        assertTrue(auth.permits(token, movie))
        assertFalse(auth.permits(token, other))
        assertFalse(auth.permits(token, secret))
        assertFalse(auth.permits(null, movie))
        assertFalse(auth.permits("0".repeat(64), movie))
    }

    @Test fun expiryAndRevocation() {
        var now = 100L
        val auth = CastMediaAuthorization { now }
        val token = auth.issue(all, 100L)
        now = 199L
        assertTrue(auth.permits(token, movie))
        now = 200L
        assertFalse(auth.permits(token, movie))
        val next = auth.issue(all)
        auth.revoke()
        assertFalse(auth.permits(next, movie))
    }

    @Test fun newGrantInvalidatesOldAndStillExcludesSecret() {
        val auth = CastMediaAuthorization()
        val old = auth.issue(all)
        val next = auth.issue(all)
        assertNotEquals(old, next)
        assertFalse(auth.permits(old, movie))
        assertTrue(auth.permits(next, other))
        assertFalse(auth.permits(next, secret))
    }

    @Test fun mutableSelectionCannotExpandGrant() {
        val ids = mutableSetOf("a")
        val auth = CastMediaAuthorization()
        val token = auth.issue(CastLibrarySelection(CastLibraryScope.SELECTED_MOVIES, mediaIds = ids))
        ids.add("b")
        assertFalse(auth.permits(token, other))
    }
    @Test fun replacementAndExactDeadlineInvalidateEarlierGrants() {
        var now = 30L
        val auth = CastMediaAuthorization { now }
        val old = auth.issue(all, 20)
        val current = auth.issue(all, 10)
        assertFalse(auth.permits(old, movie))
        now = 39
        assertTrue(auth.permits(current, movie))
        now = 40
        assertFalse(auth.permits(current, movie))
        now = 30
        assertFalse(auth.permits(current, movie))
    }
}
