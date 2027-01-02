package com.sole.cinevault.glasses

import androidx.compose.foundation.layout.BoxWithConstraints
import com.sole.cinevault.CineVaultPlayerHolder
import com.sole.cinevault.PlaybackDestination
import com.sole.cinevault.ticket
import com.sole.cinevault.glasses.display.ExternalPlayerHudState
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
    var commitLevel: () -> Unit = {}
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
        var sender = CineVaultPlayerHolder.transport
        var ticket = sender?.ticket()
        var pending: Int? = null
        var levelAction: PadAction? = null
        PlayerOutput.beginLevel = { action ->
            sender = CineVaultPlayerHolder.transport
            ticket = sender?.ticket()
            pending = null
            levelAction = action
            GlassesTrace.event("pad=$action")
            start = if (action == PadAction.BRIGHTNESS) PlayerOutput.light
                else audio.getStreamVolume(stream).toFloat() / audio.getStreamMaxVolume(stream).coerceAtLeast(1)
            if (action == PadAction.VOLUME && sender?.remote == true) {
                start = when (ticket?.route) {
                    PlaybackDestination.CAST -> sender?.cast?.receiverState?.value?.volume?.toFloat()
                    PlaybackDestination.DLNA -> sender?.dlna?.receiverAudio?.value?.volume?.div(100f)
                    else -> null
                } ?: Float.NaN
            }
            lastIndex = -1
        }
        PlayerOutput.commitLevel = commit@{
            val target = pending ?: return@commit
            pending = null
            val active = sender ?: return@commit
            val requestedLease = ticket
            if (active !== CineVaultPlayerHolder.transport || ticket?.accepts(active.ticket()) != true) return@commit
            fun result(ok: Boolean) {
                if (!ok && active === CineVaultPlayerHolder.transport && requestedLease == active.ticket())
                    ExternalPlayerHudState.showGesture("TV volume", "Unavailable", null)
            }
            when (active.destination) {
                PlaybackDestination.CAST -> result(active.cast.remoteVolume(target / 100.0))
                PlaybackDestination.DLNA -> if (!active.dlna.setVolume(target, ::result)) result(false)
                else -> Unit
            }
        }
        PlayerOutput.level = change@{ action, dy ->
            if (levelAction != action || sender !== CineVaultPlayerHolder.transport || ticket != sender?.ticket()) {
                pending = null
                return@change
            }
            if (sender?.remote == true) {
                if (action != PadAction.VOLUME || !start.isFinite()) {
                    ExternalPlayerHudState.showGesture("TV control", "Unavailable", null)
                } else {
                    pending = ((start + dy * 1.5f).coerceIn(0f, 1f) * 100).toInt()
                    ExternalPlayerHudState.showGesture("TV volume request", "$pending%", pending)
                }
                return@change
            }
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
            PlayerOutput.commitLevel = {}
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
