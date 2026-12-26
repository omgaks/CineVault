package com.sole.cinevault

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSlotOwnershipTest {
    private val outgoing = Any()
    private val incoming = Any()

    @Test
    fun outgoingPlayerStillOwningTheSlotCleansUp() = assertTrue(ownsPlayerSlot(outgoing, outgoing))

    @Test
    fun emptySlotCleansUp() = assertTrue(ownsPlayerSlot(null, outgoing))

    @Test
    fun newerPlayerKeepsItsHooks() =
        // Overlapping screens: the incoming player already took the one slot.
        assertFalse(ownsPlayerSlot(incoming, outgoing))
}
