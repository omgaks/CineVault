@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sole.cinevault.glasses.display

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private class Layer(val render: @Composable () -> Unit)
private val Windows = staticCompositionLocalOf<MutableList<Layer>?> { null }

// Scoped to one Presentation. A second Android window would have an incompatible window token.
// [frame] places the dialogs themselves, for example once per eye over a film in 3D mode.
@Composable
internal fun ProjectedWindows(
    frame: @Composable (@Composable () -> Unit) -> Unit = { it() },
    content: @Composable () -> Unit,
) {
    val stack = remember { mutableStateListOf<Layer>() }
    CompositionLocalProvider(Windows provides stack) {
        content()
        if (stack.isNotEmpty()) frame { stack.forEach { layer -> key(layer) { layer.render() } } }
    }
}

@Composable
internal fun ProjectedDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    if (LocalCineVaultRenderDestination.current != CineVaultRenderDestination.EXTERNAL_DISPLAY) {
        Dialog(onDismissRequest, properties, content)
        return
    }
    val stack = Windows.current ?: return
    val body by rememberUpdatedState(content)
    val close by rememberUpdatedState(onDismissRequest)
    val policy by rememberUpdatedState(properties)
    val layer = remember {
        Layer {
            val focus = remember { FocusRequester() }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(.72f))
                    .clickable { if (policy.dismissOnClickOutside) close() })
                Surface(Modifier.padding(16.dp).widthIn(max = if (policy.usePlatformDefaultWidth) 560.dp else 1120.dp)
                    .focusRequester(focus).focusable(), color = Color.Transparent) { body() }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
            BackHandler { if (policy.dismissOnBackPress) close() }
        }
    }
    DisposableEffect(layer) {
        stack.add(layer)
        onDispose { stack.remove(layer) }
    }
}

@Composable
internal fun ProjectedAlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit,
    title: @Composable () -> Unit, text: @Composable () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surface,
) {
    if (Windows.current == null && LocalCineVaultRenderDestination.current != CineVaultRenderDestination.EXTERNAL_DISPLAY) {
        AlertDialog(onDismissRequest, confirmButton, title = title, text = text, containerColor = containerColor)
    } else ProjectedDialog(onDismissRequest) {
        Surface(shape = MaterialTheme.shapes.large, color = containerColor) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                title()
                text()
                confirmButton()
            }
        }
    }
}

@Composable
internal fun ProjectedModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color,
    contentColor: Color = contentColorFor(containerColor),
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalCineVaultRenderDestination.current != CineVaultRenderDestination.EXTERNAL_DISPLAY) {
        ModalBottomSheet(onDismissRequest, sheetState = sheetState, containerColor = containerColor,
            contentColor = contentColor, dragHandle = dragHandle, content = content)
    } else ProjectedDialog(onDismissRequest) {
        Surface(shape = MaterialTheme.shapes.large, color = containerColor, contentColor = contentColor) {
            Column(content = content)
        }
    }
}

@Composable
internal fun rememberDeletionPrompt(): (String, () -> Unit) -> Unit {
    val profile = com.sole.cinevault.profiles.ProfileStore.activeProfileId()
    var pending by remember(profile) { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    pending?.let { request ->
        ProjectedDialog(onDismissRequest = { pending = null }) {
            com.sole.cinevault.CineExperiencePanel(
                icon = androidx.compose.material.icons.Icons.Rounded.Delete,
                accent = com.sole.cinevault.ui.theme.GelRose,
                title = "Delete this file?",
                body = "“${request.first}” will be deleted from this device. This can't be undone.",
                actions = listOf(
                    com.sole.cinevault.ExperienceAction("Cancel") { pending = null },
                    com.sole.cinevault.ExperienceAction("Delete", danger = true) {
                        if (pending === request && profile == com.sole.cinevault.profiles.ProfileStore.activeProfileId() &&
                            !com.sole.cinevault.profiles.ParentalPolicy.isKids) {
                            pending = null
                            request.second()
                        }
                    },
                ),
            )
        }
    }
    return { title, action -> pending = title to action }
}

@Composable
internal fun ProjectedMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalCineVaultRenderDestination.current != CineVaultRenderDestination.EXTERNAL_DISPLAY) {
        DropdownMenu(expanded, onDismissRequest, content = content)
    } else if (expanded) ProjectedDialog(onDismissRequest) {
        Surface { Column(Modifier.verticalScroll(rememberScrollState()), content = content) }
    }
}
