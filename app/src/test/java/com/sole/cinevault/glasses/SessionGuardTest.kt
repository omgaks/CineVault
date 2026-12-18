package com.sole.cinevault.glasses

import com.sole.cinevault.glasses.audio.*
import org.junit.Assert.*
import org.junit.Test

class SessionGuardTest {
    @Test fun staleDismissalCannotClearNewWindowBindings() {
        val old = GlassesFilmOwner.begin()
        val current = GlassesFilmOwner.begin()
        assertFalse(GlassesFilmOwner.end(old))
        assertTrue(GlassesFilmOwner.end(current))
        assertFalse(GlassesFilmOwner.end(current))
    }
    @Test fun expiredReplacedAndCrossProfileRequestsCannotStartMovies() {
        val ticket = FilmTicket(8, 2, 100)
        assertTrue(ticket.valid(8, 2, 2600))
        assertFalse(ticket.valid(8, 2, 2601))
        assertFalse(ticket.valid(8, 3, 101))
        assertFalse(ticket.valid(9, 2, 101))
        assertFalse(ticket.valid(8, 2, 99))
    }
    @Test fun twoDistinctNodsAndCooldown() {
        val gate = DoubleNod()
        assertFalse(gate.accept(100))
        assertFalse(gate.accept(180))
        assertTrue(gate.accept(950))
        assertFalse(gate.accept(1500))
        assertFalse(gate.accept(3100))
        assertFalse(gate.accept(5300))
        assertTrue(gate.accept(6300))
    }
    @Test fun headphoneHotplugDoesNotPromoteInputDevices() {
        val outputs = listOf(CineAudioRouteDevice(1, CineAudioRouteKind.GLASSES, "display"),
            CineAudioRouteDevice(2, CineAudioRouteKind.BLUETOOTH, "music"),
            CineAudioRouteDevice(3, CineAudioRouteKind.BLUETOOTH, "mic", false))
        assertNull(hotPlugHeadphones(outputs, setOf(3), null))
        assertEquals(2, hotPlugHeadphones(outputs, setOf(2), null))
        assertEquals(2, hotPlugHeadphones(outputs, emptySet(), 2))
        assertNull(hotPlugHeadphones(outputs.take(1), emptySet(), 2))
    }
}
