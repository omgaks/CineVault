package com.sole.cinevault.glasses.stereo

import org.junit.Assert.*
import org.junit.Test

class EyePresentationTest {
    @Test fun doubleSwapInvalidatesPendingCaptureEvenWhenOrderReturnsToNormal() {
        val order = EyeOrder()
        val before = order.revision
        order.update(false)
        assertEquals(before, order.revision)
        order.update(true)
        order.update(false)
        assertEquals(before + 2, order.revision)
    }

    @Test fun protectedMonoAndTopBottomNeverShowAnUnpackedSurface() {
        for (mode in StereoPlaybackMode.entries) {
            val native = mode == StereoPlaybackMode.SIDE_BY_SIDE
            val output = EyePresentation(mode, true, false)
            assertEquals(!native, output.maskSingleEye)
            assertFalse(output.canSwap)
            assertFalse(output.copy(dual = false).maskSingleEye)
            val ready = output.copy(effectMatches = true)
            assertTrue(ready.packed)
            assertEquals(mode != StereoPlaybackMode.NORMAL_2D, ready.canSwap)
            assertFalse(ready.copy(dual = false).canSwap)
        }
    }

    @Test fun eyeDiagnosticsAreInSourcePixels() {
        val sbs = EyePresentation(StereoPlaybackMode.SIDE_BY_SIDE, true, true)
        assertEquals(960 to 1080, sbs.sourceEye(1920,1080))
        assertEquals(1920 to 1080, sbs.sourceEye(3840,1080))
        assertEquals(1920 to 540, sbs.copy(mode = StereoPlaybackMode.TOP_BOTTOM).sourceEye(1920,1080))
        assertEquals(3840 to 2160, sbs.copy(mode = StereoPlaybackMode.NORMAL_2D).sourceEye(3840,2160))
    }

    @Test fun fileAndDocumentIdentifiersHaveIndependentOpaqueKeys() {
        val first = "content://provider/document/A"
        val key = checkNotNull(swapPreferenceKey(first))
        assertEquals(key, swapPreferenceKey(first))
        assertNotEquals(key, swapPreferenceKey("content://provider/document/B"))
        assertNotEquals(key, swapPreferenceKey("/movies/A"))
        assertFalse(key.contains("provider"))
        assertNull(swapPreferenceKey("https://example.org/movie"))
        assertNull(swapPreferenceKey(null))
    }

    @Test fun displayReplacementRequiresFreshEffectBeforeSwap() {
        for (mode in listOf(StereoPlaybackMode.SIDE_BY_SIDE, StereoPlaybackMode.TOP_BOTTOM)) {
            val ready = EyePresentation(mode, true, true)
            assertTrue(ready.canSwap)
            val host = ready.copy(dual = false, effectMatches = false)
            assertFalse(host.canSwap)
            val pending = host.copy(dual = true)
            assertFalse(pending.canSwap)
            assertTrue(pending.copy(effectMatches = true).canSwap)
            assertFalse(ready.copy(mode = StereoPlaybackMode.NORMAL_2D).canSwap)
        }
    }
}
