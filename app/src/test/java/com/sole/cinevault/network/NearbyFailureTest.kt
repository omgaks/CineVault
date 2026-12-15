package com.sole.cinevault.network
import org.junit.Assert.*
import org.junit.Test
class NearbyFailureTest {
    @Test fun distinguishesExpiredFromUnavailable() {
        assertEquals(nearbyFailure(401),nearbyFailure(403))
        assertNotEquals(nearbyFailure(403),nearbyFailure(404))
        assertTrue(nearbyFailure(503).contains("503"))
    }
}
