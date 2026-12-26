package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class DetailTracksTest {
    @Test fun linksNeverExposeCredentialsOrResolveOnOpen() {
        for (source in listOf("https://host/movie?token=private", "smb://user:private@host/share", "//host/private", "content://provider/private")) {
            assertFalse(detailLocation(source).contains("private"))
            assertTrue(detailTracks(source).isEmpty())
        }
    }

    @Test fun extensionsAreOptionalAndDoNotIncludeQueryData() {
        assertEquals("MKV", detailExtension("Film.mkv?signature=abc.txt"))
        assertNull(detailExtension("Untitled"))
        assertNull(detailExtension("movie.bad name"))
    }
}
