package com.sole.cinevault

import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSeekSupportMessageTest {
    @Test
    fun messageNamesTheFileType() {
        assertTrue(seekUnsupportedMessage("/a/b/Film.avi").startsWith("This AVI file"))
        assertTrue(seekUnsupportedMessage("noextension").startsWith("This file"))
    }
}
