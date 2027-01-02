package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Test

class HostConfigLineTest {
    @Test
    fun configLineHasSizesOnly() = assertEquals(
        "orientation=2 size=1280x800dp sw=736dp dpi=320 uiMode=0x21 layout=0x10c",
        hostConfigLine(2, 1280, 800, 736, 320, 0x21, 0x10c))
}
