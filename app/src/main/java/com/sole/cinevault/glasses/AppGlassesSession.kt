package com.sole.cinevault.glasses

import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.sole.cinevault.findCineActivity
import com.sole.cinevault.glasses.display.CineVaultRenderDestination
import com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination
import com.sole.cinevault.glasses.display.rememberSharedCineVaultExternalRuntime

/**
 * The glasses session for the whole app, not just the player.
 *
 * It starts when glasses are plugged in, wherever the person is in CineVault, and
 * lives until they are unplugged. The player (and anything else) reads this instead of
 * starting its own copy.
 */
@Stable
internal class AppGlassesSession(
    val display: ExternalDisplayInfo,
    val host: android.app.Activity?,
    val library: androidx.compose.runtime.MutableState<List<com.sole.cinevault.VideoWithMetadata>>,
    val disable: () -> Unit,
) {
    var output by mutableStateOf<com.sole.cinevault.glasses.audio.CineAudioRouteController?>(null)
    var closePlayerPanels: (() -> Unit)? = null
    var audioOpen by mutableStateOf(false)
    var panelRevision by mutableLongStateOf(0L)
        private set

    /** Shows or hides the tablet's Capture Studio; replaceable in JVM tests. */
    internal var showCapture: (Boolean) -> Unit = { com.sole.cinevault.glasses.capture.GlassesCapture.open = it }

    /**
     * True when the Output selector belongs to the player in the glasses (B12-10: the projected
     * player pill opened it on the tablet in b11). The same route controller serves both.
     */
    var outputProjected by mutableStateOf(false)
        private set

    fun openOutput(projected: Boolean = false) {
        // Like every player Studio, opening it closes the other player panels and Capture Studio.
        closePlayerPanels?.invoke()
        showCapture(false)
        panelRevision++
        outputProjected = projected
        audioOpen = true
        GlassesTrace.event("audio selector requested projected=$projected")
    }

    fun closeOutput(ticket: Long) {
        if (panelRevision == ticket) audioOpen = false
    }

    /**
     * Capture opens on the tablet only. It no longer closes the Studio open in the glasses
     * (b9 031057 lines 73-79: Studio closed ~1.5 s before every Full capture), so that Studio
     * is what the screenshot shows. The tablet's own Output sheet still closes.
     */
    fun openCapture(lab: Boolean = false) {
        com.sole.cinevault.glasses.capture.GlassesCapture.page =
            if (lab) com.sole.cinevault.glasses.capture.CapturePage.LAB else com.sole.cinevault.glasses.capture.CapturePage.STUDIO
        // A selector open in the glasses stays open, like any projected Studio.
        if (!outputProjected) audioOpen = false
        panelRevision++
        showCapture(true)
    }
    var reclassify by mutableStateOf(false)
    var active by mutableStateOf(false)
    var showTutorial by mutableStateOf(false)
    var finishTutorial: () -> Unit = {}
    var intro by mutableStateOf(true)
    var interacting by mutableStateOf(false)
    var pad by mutableStateOf(false)
    var playback by mutableStateOf(false)
    var nodEnabled by mutableStateOf(host?.getSharedPreferences("cinema_input", 0)?.getBoolean("double_nod", false) == true)
}

internal val LocalWindowGeneration = staticCompositionLocalOf { -1L }

internal val LocalAppGlassesSession = staticCompositionLocalOf<AppGlassesSession?> { null }

@Composable
internal fun ProvideAppGlassesSession(content: @Composable () -> Unit) {
    val destination = LocalCineVaultRenderDestination.current
    val context = LocalContext.current

    // The copy of CineVault drawn ON the glasses must never start another glasses
    // session of its own; only the phone's copy owns it.
    if (destination != CineVaultRenderDestination.HOST_DISPLAY) {
        LaunchedEffect(Unit) { GlassesTrace.log(context, "external copy of CineVault composed") }
        content()
        return
    }

    val activity = context.findCineActivity()
    val externalDisplay by rememberExternalDisplayState()
    var lifecycle by remember {
        mutableStateOf(ExternalDisplayLifecycleState(connectedDisplayId = externalDisplay.displayId))
    }
    LaunchedEffect(externalDisplay.displayId) {
        lifecycle = ExternalDisplayLifecyclePolicy.onDisplayChanged(
            previous = lifecycle,
            newDisplayId = externalDisplay.displayId,
        )
    }

    val library = remember(activity, com.sole.cinevault.profiles.ProfileStore.activeProfileId()) {
        mutableStateOf<List<com.sole.cinevault.VideoWithMetadata>>(emptyList())
    }
    val session = remember(activity, externalDisplay, library) {
        AppGlassesSession(externalDisplay, activity, library) {
            lifecycle = ExternalDisplayLifecyclePolicy.disableCurrentSession(lifecycle)
        }
    }
    val glasses = chooseDisplay(externalDisplay, session)
    val shared = rememberSharedCineVaultExternalRuntime(
        session = session,
        activity = activity,
        externalDisplay = externalDisplay,
        enabled = glasses && lifecycle.isSessionEnabled,
    )

    LaunchedEffect(externalDisplay.displayId, shared.active, lifecycle.isSessionEnabled) {
        GlassesTrace.log(
            context,
            "session: display=${externalDisplay.displayId} connected=${externalDisplay.isConnected} " +
                "enabled=${lifecycle.isSessionEnabled} externalActive=${shared.active}"
        )
    }
    DisposableEffect(Unit) {
        onDispose { GlassesTrace.log(context, "session ended (app root left composition)") }
    }

    androidx.compose.runtime.SideEffect { session.active = shared.active }
    val window = activity?.window
    val foreground by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val awake = foreground.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && (shared.active || session.playback)
    DisposableEffect(window, awake) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val acquired = awake && window != null && window.attributes.flags and flag == 0
        if (acquired) window?.addFlags(flag)
        onDispose { if (acquired) window?.clearFlags(flag) }
    }
    val level = rememberPadLevel()
    val interactive = session.interacting || session.audioOpen || com.sole.cinevault.glasses.capture.GlassesCapture.open
    DisposableEffect(window, awake && session.pad && shared.active, interactive, level.value) {
        val original = window?.attributes?.screenBrightness
        val dim = awake && session.pad && shared.active && window != null
        if (dim) window?.attributes = window?.attributes?.apply { screenBrightness = if (interactive) level.value else 0.02f }
        onDispose {
            if (dim && original != null) window?.attributes = window?.attributes?.apply { screenBrightness = original }
        }
    }
    CompositionLocalProvider(LocalAppGlassesSession provides session, content = content)
    com.sole.cinevault.glasses.capture.CapturePanel(shared.active)
    if (session.audioOpen && !session.outputProjected) {
        val ticket = session.panelRevision
        com.sole.cinevault.glasses.audio.OutputPanel(session.output) { session.closeOutput(ticket) }
    }
}

private val panelLevel = mutableStateOf(0.7f)

@Composable
internal fun rememberPadLevel(): androidx.compose.runtime.MutableState<Float> {
    val app = LocalContext.current.applicationContext
    LaunchedEffect(app) {
        panelLevel.value = app.getSharedPreferences("cinevault_glasses_pad", 0)
            .getFloat("interactive", .7f).coerceIn(.1f, 1f)
    }
    return panelLevel
}

@Composable
internal fun PadBrightnessSetting() {
    val app = LocalContext.current.applicationContext
    val level = rememberPadLevel()
    androidx.compose.material3.Text("Tablet panels · ${(level.value * 100).toInt()}%")
    androidx.compose.material3.Slider(value = level.value, onValueChange = { level.value = it },
        valueRange = .1f..1f, onValueChangeFinished = {
            app.getSharedPreferences("cinevault_glasses_pad", 0).edit().putFloat("interactive", level.value).apply()
        })
}
