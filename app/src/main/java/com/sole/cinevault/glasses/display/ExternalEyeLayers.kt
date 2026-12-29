package com.sole.cinevault.glasses.display

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer

// The glasses film is drawn by the projected VideoPlayerScreen (one player, one surface).
// These helpers draw flat UI once per eye in the glasses' 3D mode.

/** Independent flat HUD layer. Enable eye duplication only with matching input geometry. */
@Composable
internal fun ExternalFlatControlsLayer(
    duplicateEyes: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = if (duplicateEyes) Modifier.fillMaxSize().drawForBothEyes() else Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = (if (duplicateEyes) Modifier.fillMaxHeight().fillMaxWidth(0.5f)
                else Modifier.fillMaxSize()).graphicsLayer {
                scaleX = GlassesScreenSize.scale
                scaleY = GlassesScreenSize.scale
            },
        ) {
            content()
        }
    }
}

/** Draw the same logical left-eye content in each clipped eye viewport. */
internal fun Modifier.drawForBothEyes(): Modifier = drawWithContent {
    val eyeWidth = size.width / 2f
    clipRect(right = eyeWidth) { this@drawWithContent.drawContent() }
    clipRect(left = eyeWidth) {
        translate(left = eyeWidth) { this@drawWithContent.drawContent() }
    }
}
