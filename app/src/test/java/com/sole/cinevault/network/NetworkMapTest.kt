package com.sole.cinevault.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NetworkMapTest {
    @Test fun placesNeverOverlapEachOtherOrTheMiddle() {
        for (width in listOf(320f, 360f, 700f, 1000f)) {
            val height = 400f
            val cell = minOf(width / 3f, 150f)
            val all = mapSlots(MAP_SLOTS).map { (x, y) -> Pair(x * width, y * height) }
            all.forEachIndexed { i, a ->
                assertTrue(a.first - cell / 2 >= -0.01f && a.first + cell / 2 <= width + 0.01f)
                assertTrue(a.second - 52 >= 0f && a.second + 52 <= height)
                all.drop(i + 1).forEach { b ->
                    assertTrue(abs(a.first - b.first) >= cell - 0.01f || abs(a.second - b.second) >= 104f)
                }
                assertTrue(abs(a.first - width / 2) >= cell / 2 || abs(a.second - height / 2) >= 104f)
            }
        }
    }

    @Test fun neverMorePlacesThanTheMapHolds() {
        assertEquals(0, mapSlots(0).size)
        assertEquals(3, mapSlots(3).size)
        assertEquals(MAP_SLOTS, mapSlots(50).size)
    }
}
