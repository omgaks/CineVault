package com.sole.cinevault.library

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectedClipTest {
    @Test fun mixedFolderIncludesShortAndUnmatchedClipsWithoutMetadata() {
        val rows = listOf("10s.MP4" to 10000L, "unknown.mov" to null, "movie.mkv" to 7200000L, "movie.nfo" to null)
        assertEquals(rows.take(3), rows.filter { acceptsSelectedClip(it.first) })
    }
}
