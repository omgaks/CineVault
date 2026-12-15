package com.sole.cinevault.glasses.display
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenFitTest {
    @Test fun fitAndFillAreDistinctForScopeAndAcademy() {
        val target = 16f/9
        assertEquals(1f, fittedScale(ScreenFit.AUTO,2.4f,target,800,1080),.001f)
        assertEquals(1.35f,fittedScale(ScreenFit.FILL,2.4f,target,800,1080),.001f)
        assertEquals(4f/3,fittedScale(ScreenFit.FILL,4f/3,target,720,1080),.001f)
        assertEquals(1f,fittedScale(ScreenFit.ORIGINAL,2.4f,target,800,1080),.001f)
        assertEquals(2f/3,fittedScale(ScreenFit.ORIGINAL,4f/3,target,720,1080),.001f)
    }
}
