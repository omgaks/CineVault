package com.sole.cinevault.glasses.display

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.media3.common.util.UnstableApi
import com.sole.cinevault.CineVaultPlayerHolder
import com.sole.cinevault.PlayerVideoSurface
import com.sole.cinevault.glasses.GlassesFilmOwner

/**
 * Draws the film on the glasses.
 *
 * There is only ONE ExoPlayer, owned by the phone's player screen. While it exists, the
 * glasses copy of the app puts a video surface bound to that same player on top of the app,
 * so no second player or decoder is ever created. When the film ends, the layer disappears
 * and the glasses show the app again.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun ExternalCanonicalVideoLayer() {
    // When the glasses copy shows the real player screen it draws the film itself.
    if (GlassesFilmOwner.externalShowsPlayer) return
    val player = CineVaultPlayerHolder.currentPlayer ?: return
    DisposableEffect(player) {
        onDispose {
            ExternalPlayerViewRegistry.playerView = null
            ExternalPlayerHudState.reset()
        }
    }
    // 2D films shrink with the app size; 3D side-by-side stays full frame so depth is not broken.
    val nativeStereo = GlassesDisplay3d.active && ExternalPlayerHudState.fullFrame3d
    val size = GlassesScreenSizePolicy.effective(
        chosen = GlassesScreenSize.scale,
        fullFrame3d = nativeStereo,
    )
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = size
                scaleY = size
            },
        ) {
            PlayerVideoSurface(
                player = player,
                externalDisplayActive = true,
                isZoomMode = false,
                videoScale = 1f,
                videoOffsetX = 0f,
                videoOffsetY = 0f,
                onPlayerViewChanged = { ExternalPlayerViewRegistry.playerView = it },
                onResizeModeChanged = {},
            )
        }
        ExternalFlatControlsLayer(
            duplicateEyes = nativeStereo,
        ) {
            ExternalPlayerHudOverlay(player = player)
        }
    }
}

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
