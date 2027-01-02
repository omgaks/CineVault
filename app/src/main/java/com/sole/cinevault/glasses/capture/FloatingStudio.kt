package com.sole.cinevault.glasses.capture

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.sole.cinevault.LumenPlacer
import com.sole.cinevault.LumenTakeover
import com.sole.cinevault.LumenType
import com.sole.cinevault.lumenFrame

/**
 * A small window over the film for Capture Studio and Test Lab. It has its own Android window so it
 * also works over the touchpad while the glasses show the player. The film behind it is not dimmed.
 */
@Composable
internal fun FloatingStudio(
    title: String, icon: ImageVector, accent: Color, showBack: Boolean,
    onBack: () -> Unit, onClose: () -> Unit, closeOutside: Boolean = true,
    status: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = closeOutside, onClickLabel = "Close $title", onClick = onClose)
                .safeDrawingPadding(),
        ) {
            val takeover = LumenPlacer.takeover(maxWidth.value, maxHeight.value, projected = false)
            val place = when (takeover) {
                LumenTakeover.TRANSPORT -> Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().heightIn(max = maxHeight * 0.55f)
                LumenTakeover.ALL -> Modifier.align(Alignment.BottomEnd).padding(8.dp).width(minOf(360.dp, maxWidth * 0.55f)).heightIn(max = maxHeight - 16.dp)
                LumenTakeover.NONE -> Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 24.dp).width(372.dp).heightIn(max = maxHeight * 0.62f)
            }
            CompositionLocalProvider(
                LocalContentColor provides Color.White,
                LocalTextStyle provides LocalTextStyle.current.copy(fontSize = LumenType.body),
            ) {
                Column(
                    place.lumenFrame(accent)
                        // Touches inside belong to this window, never to what is behind it.
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (showBack) HeaderButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                        else Icon(icon, null, tint = accent, modifier = Modifier.padding(end = 10.dp).size(24.dp))
                        Text(title, fontSize = LumenType.value, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                        status()
                        HeaderButton(Icons.Rounded.Close, "Close", onClose)
                    }
                    Column(Modifier.verticalScroll(rememberScrollState()), content = content)
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
