package com.sole.cinevault.audiofx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundExperiencesTest {
    private val bands = listOf(60, 230, 910, 3_600, 14_000)

    @Test fun everyExperienceDiffersInMoreThanItsName() {
        val all = SOUND_EXPERIENCES.map { it.copy(name = "", note = "") }
        assertEquals(6, all.distinct().size)
        for (a in all) for (b in all) if (a != b) {
            val tone = a.bands(bands).zip(b.bands(bands)).maxOf { (x, y) -> kotlin.math.abs(x - y) }
            assertTrue("$a $b", tone >= 3 || a.room != b.room || kotlin.math.abs(a.compressor - b.compressor) >= 40)
        }
    }

    @Test fun referenceAddsNothing() {
        val e = SOUND_EXPERIENCES.first()
        assertEquals(List(5) { 0 }, e.bands(bands))
        assertTrue(e.bass == 0 && e.width == 0 && e.room.toInt() == 0 && e.compressor == 0 && !e.limiter)
    }

    @Test fun toneFitsAnyEqualizer() {
        val action = SOUND_EXPERIENCES.first { it.name == "Action Impact" }
        assertEquals(listOf(6, 3, -1, 3, 2), action.bands(bands))
        assertEquals(6, action.bands(listOf(20)).single()); assertEquals(2, action.bands(listOf(20_000)).single())
        assertTrue(action.bands(listOf(120)).single() in 3..6)
        assertTrue(action.bands(emptyList()).isEmpty())
    }

    @Test fun roomsExistAndStrongBassIsLimited() {
        SOUND_EXPERIENCES.filter { it.room.toInt() != 0 }.forEach { assertTrue(it.room in RoomShapes.byPreset) }
        SOUND_EXPERIENCES.filter { it.bass > 500 }.forEach { assertTrue(it.limiter) }
    }
}
