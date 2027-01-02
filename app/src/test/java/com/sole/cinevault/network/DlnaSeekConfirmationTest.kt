package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaSeekConfirmationTest {
    @Test fun acceptsExactPosition() {
        assertTrue(confirmsDlnaSeekPosition(0L, 0L))
        assertTrue(confirmsDlnaSeekPosition(120000L, 120000L))
    }

    @Test fun acceptsInclusiveToleranceInBothDirections() {
        assertTrue(confirmsDlnaSeekPosition(120000L, 118000L))
        assertTrue(confirmsDlnaSeekPosition(120000L, 122000L))
    }

    @Test fun rejectsOutsideToleranceAndUnchangedDistantPosition() {
        assertFalse(confirmsDlnaSeekPosition(120000L, 117999L))
        assertFalse(confirmsDlnaSeekPosition(120000L, 122001L))
        assertFalse(confirmsDlnaSeekPosition(120000L, 10000L))
    }

    @Test fun rejectsInvalidNegativeTimestamps() {
        assertFalse(confirmsDlnaSeekPosition(-1L, 0L))
        assertFalse(confirmsDlnaSeekPosition(0L, -1L))
        assertFalse(confirmsDlnaSeekPosition(Long.MIN_VALUE, Long.MIN_VALUE))
    }

    @Test fun handlesExtremeNonnegativeValuesWithoutOverflow() {
        assertFalse(confirmsDlnaSeekPosition(0L, Long.MAX_VALUE))
        assertFalse(confirmsDlnaSeekPosition(Long.MAX_VALUE, 0L))
        assertTrue(confirmsDlnaSeekPosition(Long.MAX_VALUE, Long.MAX_VALUE - 2000L))
    }
}
