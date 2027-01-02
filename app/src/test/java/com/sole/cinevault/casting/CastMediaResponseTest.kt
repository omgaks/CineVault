package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import org.junit.Assert.*
import org.junit.Test

class CastMediaResponseTest {
    private val item = ShareableLibraryItem("a", "/a.mp4", "movies", false)
    private val auth = CastMediaAuthorization()
    private val token = auth.issue(CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY))
    private fun plan(method: String = "GET", range: String? = null, length: Long = 1000L) =
        planCastMediaResponse(auth, token, item, method, length, "video/mp4", range)

    @Test fun fullAndHead() {
        assertEquals(200, plan().status)
        assertEquals("1000", plan().headers["Content-Length"])
        assertTrue(plan().sendBody)
        assertFalse(plan("HEAD").sendBody)
        assertFalse(plan(length = 0).sendBody)
    }

    @Test fun ranges() {
        val response = plan(range = "bytes=100-199")
        assertEquals(206, response.status)
        assertEquals("bytes 100-199/1000", response.headers["Content-Range"])
        assertEquals("100", response.headers["Content-Length"])
        assertEquals(900L, plan(range = "bytes=-100").range?.start)
        assertEquals(999L, plan(range = "bytes=900-").range?.endInclusive)
    }

    @Test fun invalidRangesAndMethods() {
        for (range in listOf("bytes=1000-", "bytes=1-no", "bytes=0-1,4-5", "bytes=-", "bytes=4-2")) {
            assertEquals(416, plan(range = range).status)
        }
        assertEquals(405, plan("POST").status)
    }

    @Test fun authorizationPrecedesResponse() {
        assertEquals(403, planCastMediaResponse(auth, token, item.copy(isVaultOrSecret = true), "GET", 1000, "video/mp4", null).status)
        auth.revoke()
        assertEquals(403, plan().status)
    }
}
