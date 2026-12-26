package com.sole.cinevault.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /** B12-11: the panel height now animates; every intermediate frame keeps the top steady. */
    private fun animate(fromH: Float, toH: Float, startTop: Float?, frames: Int = 12): List<Float> {
        var locked = startTop
        return (0..frames).map { f ->
            val h = fromH + (toH - fromH) * f / frames
            val y = offset(h, locked).y
            if (locked == null || y < locked) locked = y // the window's own "only moves up" rule
            y
        }
    }

    @Test
    fun alternatingShortAndLongTabsTenTimesNeverDropsOrJumpsTheTop() {
        var locked: Float? = offset(300f, null).y
        repeat(10) { round ->
            val (from, to) = if (round % 2 == 0) 300f to 520f else 520f to 300f
            val tops = animate(from, to, locked)
            tops.zipWithNext().forEach { (a, b) -> assertTrue("top moved down $a -> $b", b <= a) }
            tops.zipWithNext().forEach { (a, b) -> assertTrue("jump $a -> $b", a - b <= 25f) }
            locked = tops.minOrNull()
        }
    }

    @Test
    fun shrinkingAnimationKeepsTheTopExactlyStill() {
        val start = offset(520f, null).y
        assertTrue(animate(520f, 200f, start).all { it == start })
    }

    @Test
    fun anInterruptedAnimationResumesFromTheCurrentTop() {
        val start = offset(300f, null).y
        val half = animate(300f, 520f, start, frames = 6).take(4)
        val resumed = animate(410f, 260f, half.last())
        assertTrue(resumed.all { it == half.last() })
    }
}
