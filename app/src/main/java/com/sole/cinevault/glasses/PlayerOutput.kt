package com.sole.cinevault.glasses

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.sole.cinevault.glasses.display.CineVaultRenderDestination
import com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination

/** Only the view tree moves. PlayerSessionLifecycle, the playlist and the effect engines
 * stay in the Activity composition even if Android destroys the Presentation. */
internal object PlayerOutput {
    var panelOpen by mutableStateOf(false)
    var level: ((PadAction, Float) -> Unit)? = null
    var beginLevel: (PadAction) -> Unit = {}
    var light by mutableFloatStateOf(1f)

    var external by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    @Composable
    fun Surface(modifier: Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
        val host = LocalCineVaultRenderDestination.current == CineVaultRenderDestination.HOST_DISPLAY
        val project = shouldOpenFilmOnGlasses(host, LocalAppGlassesSession.current?.active == true)
        if (!project) {
            BoxWithConstraints(modifier, content = content)
            return
        }
        val latest by rememberUpdatedState(content)
        val layout by rememberUpdatedState(modifier)
        DisposableEffect(Unit) {
            val output: @Composable () -> Unit = { BoxWithConstraints(layout, content = latest) }
            external = output
            onDispose {
                if (external === output) { external = null; panelOpen = false }
            }
        }
        // AppCinemaVoidPad is drawn once above the navigation stack.
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
    }
}

@Composable
internal fun BindFilmPad(audio: android.media.AudioManager, visible: Boolean, cancelSeek: () -> Unit) {
    val latest by rememberUpdatedState(cancelSeek)
    DisposableEffect(audio) {
        val stream = android.media.AudioManager.STREAM_MUSIC
        var start = 0f
        var lastIndex = -1
        PlayerOutput.beginLevel = { action ->
            GlassesTrace.event("pad=$action")
            start = if (action == PadAction.BRIGHTNESS) PlayerOutput.light
                else audio.getStreamVolume(stream).toFloat() / audio.getStreamMaxVolume(stream).coerceAtLeast(1)
            lastIndex = -1
        }
        PlayerOutput.level = { action, dy ->
            val brightness = action == PadAction.BRIGHTNESS
            val level = (start + dy * 1.5f).coerceIn(if (brightness) .1f else 0f, 1f)
            if (brightness) PlayerOutput.light = level
            else if (!audio.isVolumeFixed) {
                val index = kotlin.math.round(level * audio.getStreamMaxVolume(stream)).toInt()
                if (index != lastIndex) {
                    audio.setStreamVolume(stream, index, 0)
                    lastIndex = index
                }
            }
            val percent = if (brightness) (level * 100).toInt()
                else 100 * audio.getStreamVolume(stream) / audio.getStreamMaxVolume(stream).coerceAtLeast(1)
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.showGesture(
                if (brightness) "Screen light" else "Volume", "$percent%", percent)
        }
        onDispose {
            PlayerOutput.level = null
            PlayerOutput.beginLevel = {}
            PlayerOutput.light = 1f
        }
    }
    DisposableEffect(visible) {
        onDispose {
            com.sole.cinevault.glasses.halo.HaloRemoteInputSession.publishCancelPress()
            latest()
        }
    }
}
