package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class RemoteTicketTest {
    @Test fun staleRemoteControlsCannotCrossDestinationsOrReceiverSessions() {
        for (route in PlaybackDestination.entries) {
            val token = RemoteTicket(route, 4)
            assertEquals(route == PlaybackDestination.CAST || route == PlaybackDestination.DLNA, token.accepts(token))
            assertFalse(token.accepts(token.copy(revision = 5)))
            PlaybackDestination.entries.filter { it != route }.forEach {
                assertFalse(token.accepts(token.copy(route = it)))
            }
        }
    }
}
