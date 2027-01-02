package com.sole.cinevault.picture

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Test

class HdrKindLabelTest {
    @Test
    fun kindsAreKeptApart() {
        assertEquals("Dolby Vision", hdrKindLabel(dolbyVision = true, transfer = C.COLOR_TRANSFER_ST2084))
        assertEquals("HDR10", hdrKindLabel(dolbyVision = false, transfer = C.COLOR_TRANSFER_ST2084))
        assertEquals("HLG", hdrKindLabel(dolbyVision = false, transfer = C.COLOR_TRANSFER_HLG))
        assertEquals("HDR", hdrKindLabel(dolbyVision = false, transfer = null))
    }
}
