package com.sole.cinevault.subtitles

import org.junit.Assert.assertEquals
import org.junit.Test

/** B11-06: switching Sub Deck tabs changes the window height; its top must not jump. */
class AnchoredWindowOffsetTest {
    private fun offset(height: Float, lockedTop: Float?) = anchoredWindowOffset(
        containerWidth = 1920f, containerHeight = 1080f, windowWidth = 400f, windowHeight = height,
        railEndPx = 120f, railBottomPx = 200f, topMarginPx = 24f, lockedTop = lockedTop,
    )

    @Test
    fun b10BehaviourMovesTheTopOnEveryHeightChange() {
        // Without a locked top the window is bottom-aligned, so the top follows the height.
        assertEquals(480f, offset(400f, null).y)
        assertEquals(580f, offset(300f, null).y)
    }

    @Test
    fun lockedTopStaysWhenTheContentShrinks() {
        val first = offset(400f, null).y
        assertEquals(first, offset(300f, first).y)
        assertEquals(first, offset(120f, first).y)
    }

    @Test
    fun aTallerTabMovesUpOnlyAsFarAsNeeded() {
        val first = offset(300f, null).y // 580
        assertEquals(380f, offset(500f, first).y) // bottom stays above the 200 px inset
    }

    @Test
    fun neverAboveTheTopMarginOrPastTheRightRail() {
        val tall = offset(1000f, 300f)
        assertEquals(24f, tall.y)
        assertEquals(1400f, tall.x)
    }
}
