package com.sole.cinevault

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import com.sole.cinevault.glasses.display.*
import org.junit.Rule
import org.junit.Test

/** Exercise the real composables on an Activity, without claiming a physical external display. */
class ProjectedWindowsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun nestedBackRemovesOnlyTheTopLayerAndTeardownRemovesAll() {
        val attached = mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalCineVaultRenderDestination provides CineVaultRenderDestination.EXTERNAL_DISPLAY) {
                ProjectedWindows {
                    if (attached.value) {
                        var nested by remember { mutableStateOf(false) }
                        ProjectedDialog(onDismissRequest = { attached.value = false }) {
                            Button(onClick = { nested = true }) { Text("Open child") }
                            if (nested) ProjectedDialog(onDismissRequest = { nested = false }) { Text("Child panel") }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Open child").performClick()
        compose.onNodeWithText("Child panel").assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("Child panel").assertDoesNotExist()
        compose.onNodeWithText("Open child").performClick()
        compose.onNodeWithText("Child panel").assertExists()
        compose.runOnIdle { attached.value = false }
        compose.onNodeWithText("Open child").assertDoesNotExist()
        compose.onNodeWithText("Child panel").assertDoesNotExist()
        compose.runOnIdle { attached.value = true }
        compose.onNodeWithText("Child panel").assertDoesNotExist()
        compose.onNodeWithText("Open child").performClick()
        compose.onNodeWithText("Child panel").assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("Open child").assertExists()
    }
}
