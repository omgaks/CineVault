package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceKindTest {
    @Test
    fun onlyTheSchemeIsKept() {
        assertEquals("file", sourceKind("/storage/emulated/0/Movies/Film.mkv"))
        assertEquals("content", sourceKind("content://media/external/video/42"))
        assertEquals("smb", sourceKind("smb://nas/films/Film.mkv"))
        assertEquals("unknown", sourceKind("Film.mkv"))
    }
}
