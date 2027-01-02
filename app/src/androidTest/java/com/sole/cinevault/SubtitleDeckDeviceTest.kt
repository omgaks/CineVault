package com.sole.cinevault

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sole.cinevault.subtitles.DraggableStudioWindow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Runs the real composables on a device or emulator (compiled by CI, not run there: no
 * emulator). B11-05: subtitle delete confirmation Cancel and Delete. B11-06: the Sub Deck
 * window keeps its top edge when its content changes height.
 */
class SubtitleDeckDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun deleteConfirmationCancelAndDeleteEachActOnce() {
        val pending = mutableStateOf<File?>(File("disposable.srt"))
        var cancels = 0
        val deleted = mutableListOf<File>()
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                PlayerSubtitleDeleteFeedback(
                    pendingFile = pending.value,
                    snackbarHostState = SnackbarHostState(),
                    snackbarBottomPadding = 0.dp,
                    onDismissDelete = { cancels++; pending.value = null },
                    onConfirmDelete = { deleted += it; pending.value = null },
                )
            }
        }
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(1, cancels)
        assertEquals(0, deleted.size)
        pending.value = File("disposable.srt")
        compose.waitForIdle()
        compose.onNodeWithText("Delete").performClick()
        compose.waitForIdle()
        assertEquals(listOf(File("disposable.srt")), deleted)
    }

    @Test fun subDeckTopStaysWhenTabContentChangesHeight() {
        val tall = mutableStateOf(true)
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                DraggableStudioWindow(
                    initialOffset = androidx.compose.ui.geometry.Offset.Zero,
                    containerSize = IntSize(1920, 1080),
                    keepTopWhileResizing = true,
                ) { _ ->
                    Box(Modifier.testTag("deck").width(300.dp).height(if (tall.value) 320.dp else 180.dp)) { Text("tab") }
                }
            }
        }
        compose.waitForIdle()
        val before = compose.onNodeWithTag("deck").getBoundsInRoot().top
        tall.value = false
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithTag("deck").getBoundsInRoot().top)
    }
}
