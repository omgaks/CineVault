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
                if (external === output) external = null
            }
        }
        // AppCinemaVoidPad is drawn once above the navigation stack.
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
    }
}
