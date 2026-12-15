package com.sole.cinevault.casting

import org.junit.Assert.*
import org.junit.Test
import com.sole.cinevault.casting.CastHandoverPolicy.Source
import com.sole.cinevault.casting.CastHandoverPolicy.Route

class CastHandoverPolicyTest {
    @Test fun sourceRouting() {
        assertEquals(Route.BLOCKED, CastHandoverPolicy.route(Source.SECRET))
        assertEquals(Route.DIRECT, CastHandoverPolicy.route(Source.PUBLIC_HTTP))
        assertEquals(Route.SECURE_BRIDGE_REQUIRED, CastHandoverPolicy.route(Source.LOCAL_FILE))
        assertEquals(Route.SECURE_BRIDGE_REQUIRED, CastHandoverPolicy.route(Source.PRIVATE_NETWORK))
    }
    @Test fun localPlaybackSurvivesUnconfirmedLoad() {
        assertFalse(CastHandoverPolicy.shouldPauseLocal(false, false))
        assertFalse(CastHandoverPolicy.shouldPauseLocal(true, false))
        assertFalse(CastHandoverPolicy.shouldPauseLocal(false, true))
        assertTrue(CastHandoverPolicy.shouldPauseLocal(true, true))
    }
    @Test fun resumeUsesValidRemotePositionOrFallback() {
        assertEquals(120L, CastHandoverPolicy.resumePosition(120L, 50L))
        assertEquals(50L, CastHandoverPolicy.resumePosition(null, 50L))
        assertEquals(50L, CastHandoverPolicy.resumePosition(-1L, 50L))
        assertEquals(0L, CastHandoverPolicy.resumePosition(null, -1L))
    }
}
