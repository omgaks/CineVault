package com.sole.cinevault.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderSyncNamesTest {
    @Test
    fun syncFileNamesAreRecognised() {
        assertEquals("device-abcdef12.cvsync", syncFileFor("abcdef12-3456-7890"))
        assertTrue(isSyncFileName("device-abcdef12.cvsync"))
        assertTrue(isSyncFileName("device-abcdef12.cvsync.bin"))
        assertFalse(isSyncFileName("notes.txt"))
        assertFalse(isSyncFileName("movie.cvsync"))
    }
}
