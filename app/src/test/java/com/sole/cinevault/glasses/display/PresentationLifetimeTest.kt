package com.sole.cinevault.glasses.display

import org.junit.Assert.*
import org.junit.Test

class PresentationLifetimeTest {
    @Test fun lateStopAndStartCannotReviveDestroyedOwner() {
        val window = PresentationLifetime()
        assertTrue(window.canStart(false))
        assertTrue(window.beginDismiss())
        assertFalse(window.beginDismiss())
        assertFalse(window.canStart(false))
        assertTrue(window.canStop(false))
        assertFalse(window.canStop(true))
        assertFalse(window.canStart(true))
    }

    @Test fun fiveHotplugsAndBackgroundTransitionsNeverOverlap() {
        var visible: Int? = null
        var count = 0
        val runtime = UnifiedGlassesDisplayRuntime(object : ExternalCineVaultRenderer {
            override fun attach(displayId: Int) {
                assertNull(visible)
                visible = displayId
                count++
            }
            override fun detach() { visible = null }
        })
        repeat(5) {
            val state = resolveGlassesDisplayMode(true, 2, "Glasses")
            runtime.apply(state)
            runtime.apply(state)
            assertEquals(2, visible)
            runtime.apply(state.copy(displayModeEnabled = false))
            assertNull(visible)
            runtime.apply(state)
            runtime.apply(resolveGlassesDisplayMode(false, null, null))
            assertNull(visible)
        }
        runtime.release()
        runtime.release()
        assertEquals(10, count)
    }
}
