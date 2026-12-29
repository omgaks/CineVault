package com.sole.cinevault

import android.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.mediarouter.app.MediaRouteButton
import org.junit.Assert.*
import org.junit.Test

class CastRouteButtonTest {
    @Test fun productionSelectorConstructsUnderHostDarkLightAndTranslucentWindows() {
        val runner = InstrumentationRegistry.getInstrumentation()
        runner.runOnMainSync {
            // Cinema Void uses Compose colours over the same production Activity theme.
            val host = ContextThemeWrapper(runner.targetContext, R.style.Theme_CineVault)
            for (base in listOf(host, ContextThemeWrapper(host, android.R.style.Theme_Material),
                ContextThemeWrapper(host, android.R.style.Theme_Material_Light),
                ContextThemeWrapper(host, android.R.style.Theme_Translucent_NoTitleBar))) {
                val button = castRouteButton(base)
                assertTrue(MediaRouteButton::class.java.isInstance(button))
                val colors = button.context.obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.colorPrimary))
                try { assertEquals(255, android.graphics.Color.alpha(colors.getColor(0, 0))) }
                finally { colors.recycle() }
            }
        }
    }
}
