package com.sole.cinevault

import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import com.sole.cinevault.glasses.audio.*
import com.sole.cinevault.glasses.display.*
import org.junit.Rule
import org.junit.Test

class OutputPanelStartupTest {
    @get:Rule val compose = createComposeRule()

    @Test fun projectedLongListCanScrollSelectAndDismiss() {
        val routes = (1..20).map { CineAudioRouteDevice(it, CineAudioRouteKind.BLUETOOTH, "dontapplycevolumeSpeaker $it") }
        val controller = CineAudioRouteController({ routes + routes }, { it }, {})
        val shown = mutableStateOf(true)
        compose.runOnUiThread { controller.bind(true, null) }
        compose.setContent {
            CompositionLocalProvider(LocalCineVaultRenderDestination provides CineVaultRenderDestination.EXTERNAL_DISPLAY) {
                ProjectedWindows { if (shown.value) OutputPanel(controller) { shown.value = false } }
            }
        }
        compose.onNodeWithText("Speaker 20", substring = true).performScrollTo().performClick()
        compose.runOnIdle { check(controller.manual?.id == 20 && controller.outputs.size == 20) }
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.onNodeWithText("Audio Output").assertDoesNotExist()
    }
}
