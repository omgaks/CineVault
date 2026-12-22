package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class FilmLayerStatusTest {
    @Test
    fun everyMissingFilmHasItsOwnReason() {
        assertEquals("excluded", filmLayerStatus(included = false, hasFilmView = true, inWindow = true, copyResult = null))
        assertEquals("no film view", filmLayerStatus(true, false, false, null))
        assertEquals("film not in this window", filmLayerStatus(true, true, false, null))
        assertEquals("copy failed 3", filmLayerStatus(true, true, true, 3))
        assertEquals("drawn", filmLayerStatus(true, true, true, 0))
    }
}
