package com.sole.cinevault.mediainfo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MediaInfoStudioPlaceTest {
    @Test fun thePlaceIsKeptForTheProfileAndNeverShared() {
        val mine = MediaInfoStudioPlace.forProfile("a").apply { filter = InfoFilter.STEREO; query = "tron"; picked = setOf("/m/x"); row = 12 }
        assertSame(mine, MediaInfoStudioPlace.forProfile("a"))
        val other = MediaInfoStudioPlace.forProfile("b")
        assertEquals(InfoFilter.ALL, other.filter); assertEquals("", other.query); assertEquals(emptySet<String>(), other.picked); assertEquals(0, other.row)
    }
}
