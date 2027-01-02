package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMosaicTest {
    @Test fun everyFullRowFillsTheWidthWithoutCuttingAPicture() {
        for (width in listOf(328f, 680f, 1035f)) {
            val aspects = (0 until 60).map { mosaicAspect(it, hasBackdrop = it % 3 != 0) }
            val rows = mosaicRows(aspects, width, mosaicTargetHeight(width))
            var next = 0
            rows.forEach { assertEquals(next, it.start); next += it.count }
            assertEquals(aspects.size, next)
            rows.forEachIndexed { i, row ->
                val used = aspects.subList(row.start, row.start + row.count).sumOf { (it * row.heightDp).toDouble() }
                if (i < rows.size - 1) assertEquals(width.toDouble(), used, 0.5) else assertTrue(used <= width + 0.5)
            }
        }
    }

    @Test fun widePicturesAreOnlyUsedWhenTheFilmHasOne() {
        assertTrue((0 until 40).all { mosaicAspect(it, hasBackdrop = false) == PORTRAIT })
        assertTrue((0 until 40).any { mosaicAspect(it, hasBackdrop = true) == LANDSCAPE })
    }

    @Test fun emptyLibraryHasNoRows() = assertEquals(emptyList<MosaicRow>(), mosaicRows(emptyList(), 300f, 200f))
}
