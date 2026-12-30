package com.sole.cinevault.picture.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisualNotStartedReasonTest {
    @Test
    fun everySilentCaseNowHasAReason() {
        assertEquals("content is chosen manually", visualNotStartedReason(auto = false, enhancementOn = true, gateOn = true))
        assertEquals("Picture enhancement is off", visualNotStartedReason(auto = true, enhancementOn = false, gateOn = true))
        assertEquals("experimental switch is off", visualNotStartedReason(auto = true, enhancementOn = true, gateOn = false))
        assertNull(visualNotStartedReason(auto = true, enhancementOn = true, gateOn = true))
    }
}
