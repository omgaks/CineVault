package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class DevicePolicyTest {
    @Test fun fireTvWithoutLeanbackAndNormalAndroidTv() {
        assertTrue(televisionMode(false, false, false, true))
        assertTrue(televisionMode(false, true, false, false))
        assertTrue(televisionMode(true, false, false, false))
        assertFalse(televisionMode(false, false, false, false))
    }

    @Test fun optionalPlayServicesCanBeAbsentOrOutdated() {
        assertTrue(googleServicesReady { 0 })
        assertFalse(googleServicesReady { 2 })
        assertFalse(googleServicesReady { throw NoClassDefFoundError() })
        assertFalse(googleServicesReady { throw SecurityException() })
    }

    @Test fun optionalSpeechLoadFailureLeavesPlaybackIndependent() {
        assertFalse(speechRuntimeReady { throw UnsatisfiedLinkError() })
        assertTrue(speechRuntimeReady {})
    }

    @Test fun constrainCachesWithoutAssumingDeviceArchitecture() {
        val full = DeviceBudget.resolve(false, 8L shl 30, 512)
        assertEquals(50_000, full.maxBufferMs)
        assertEquals(48 * 1024, full.previewKb + full.thumbnailKb)
        for (limited in listOf(DeviceBudget.resolve(false, 2L shl 30, 256),
            DeviceBudget.resolve(true, 4L shl 30, 256), DeviceBudget.resolve(false, 0L, 128))) {
            assertEquals(16 * 1024, limited.previewKb + limited.thumbnailKb)
            assertEquals(2, limited.parallelMetadata)
            assertTrue(limited.backBufferMs < full.backBufferMs)
        }
    }
}
