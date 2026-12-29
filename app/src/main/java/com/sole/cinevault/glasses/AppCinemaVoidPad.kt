package com.sole.cinevault.glasses

import com.sole.cinevault.glasses.halo.haloSpeedHoldGestures
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.glasses.display.ScreenFit
import com.sole.cinevault.glasses.display.GlassesScreenSize
import com.sole.cinevault.glasses.display.GlassPill
import com.sole.cinevault.glasses.display.GlassesBackBridge
import com.sole.cinevault.glasses.display.GlassSizeCapsule
import com.sole.cinevault.glasses.display.ExternalPlayerHudState
import com.sole.cinevault.glasses.display.ExternalViewportSessionState
import com.sole.cinevault.glasses.display.GlassesDisplay3d
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.glasses.stereo.StereoModePrefs

private const val FIVE_FINGER_SPREAD = 1.35f

@Composable
private fun GlassesDisplayModePill(context: android.content.Context) {
    val label = when {
        GlassesDisplay3d.enabled -> "Display: forced"
        GlassesDisplay3d.autoDetect -> if (GlassesDisplay3d.active) "Display: auto (on)" else "Display: auto (off)"
        else -> "Display: off"
    }
    GlassPill(label) {
        when {
            GlassesDisplay3d.enabled -> {
                GlassesDisplay3d.setAutoDetect(context, false)
                GlassesDisplay3d.set(false)
            }
            GlassesDisplay3d.autoDetect -> GlassesDisplay3d.set(true)
            else -> GlassesDisplay3d.setAutoDetect(context, true)
        }
    }
}

/**
 * The tablet as a touchpad on EVERY screen while glasses are connected, not just inside a
 * film. Without it nothing on the tablet can move the glasses pointer outside playback.
 *
 * It is never a trap: "Use tablet" hides it, a small chip brings it back, and a five-finger
 * spread temporarily returns tablet control. Hidden only while the tablet shows the player screen (it has its own pad).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppCinemaVoidPad(tablet: TabletNavigation, selectTablet: (Boolean) -> Unit) {
    val session = LocalAppGlassesSession.current ?: return
    // Only when the tablet itself shows the player screen (which has its own pad). Music or a
    // film shown on the glasses must not take the touchpad away.
    val filmPlaying = GlassesFilmOwner.hostShowsPlayer
    val externalFilmPlaying = PlayerOutput.external != null
    val nativeStereo = GlassesDisplay3d.active && ExternalPlayerHudState.nativeStereoFilm
    val canTransformVideo = externalFilmPlaying && (!nativeStereo || ExternalPlayerHudState.swapAvailable)
    androidx.compose.runtime.LaunchedEffect(externalFilmPlaying) {
        if (!externalFilmPlaying) PlayerOutput.panelOpen = false
    }
    // Resets whenever a different pair of glasses is connected.
    val padOn = tablet.showPad
    var formats by remember(externalFilmPlaying) { mutableStateOf(false) }
    var adjust by remember(externalFilmPlaying) { mutableStateOf(false) }
    var holdRate by remember { mutableIntStateOf(2) }
    val traceContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(session.active, filmPlaying, externalFilmPlaying, padOn) {
        GlassesTrace.log(traceContext, "app pad: active=${session.active} localView=$filmPlaying projectedFilm=$externalFilmPlaying padOn=$padOn")
    }
    if (!session.active || (filmPlaying && !externalFilmPlaying)) return

    androidx.compose.runtime.DisposableEffect(session, padOn, formats, adjust) {
        session.interacting = padOn && (formats || adjust)
        onDispose { session.interacting = false }
    }
    if (padOn) {
        Box(modifier = Modifier.fillMaxSize()) {
            val film = com.sole.cinevault.CineVaultPlayerHolder.currentPlayer
            val speed = if (externalFilmPlaying && film != null) {
                var original by remember(film) { mutableStateOf<Float?>(null) }
                Modifier.haloSpeedHoldGestures(film to holdRate) { detected ->
                    val held = if (detected == 2f) holdRate.toFloat() else detected
                    if (held != null && original == null) original = film.playbackParameters.speed
                    if (com.sole.cinevault.CineVaultPlayerHolder.currentPlayer === film) {
                        (held ?: original)?.let { film.setPlaybackSpeed(it) }
                    }
                    if (held == null) original = null
                }
            } else Modifier
            CinemaVoidControllerSurface(
                modifier = Modifier.fillMaxSize().fiveFingerReturn { selectTablet(true) }.then(speed),
                inPlayer = externalFilmPlaying,
                adjusting = adjust,
                showCard = false,
                onTwoFingerTap = { GlassesBackBridge.handler?.invoke() },
                // A film on the glasses: two fingers zoom (50% to 200%) and move the picture.
                // A 3D side-by-side film keeps its full frame, so it is not zoomed.
                onPinchPan = if (canTransformVideo) {
                    { zoom, fx, fy -> ExternalViewportSessionState.applyPadGesture(zoom, fx, fy) }
                } else {
                    null
                },
            )
            PlatinumPad(
                movie = externalFilmPlaying, transformable = canTransformVideo,
                onTablet = { selectTablet(true) },
                zoom = adjust, stereo = formats,
                onZoom = { adjust = !adjust; formats = false },
                onStereo = { formats = !formats; adjust = false },
            ) {
                // B12-14: two panels. Every b11 control is still here; see the roadmap inventory.
                if (formats) {
                    if (externalFilmPlaying) {
                        if (StereoModePrefs.needsReconfirmation) Text("Earlier choice has no matching revision. Confirm this file again.", color = AmberCore)
                        Text("Auto clears this film’s manual layout. Suggestions are never saved as confirmations.", color = androidx.compose.ui.graphics.Color.White)
                        StereoModePrefs.evidence?.let { found ->
                            // B12-16: source evidence, separate from the glasses' hardware 2D/3D mode.
                            Text("Source · " + found.status + if (GlassesDisplay3d.active) " · glasses in 3D" else " · glasses in 2D",
                                color = if (found.kind.needsConfirmation) AmberCore else androidx.compose.ui.graphics.Color.White)
                        }
                        PackingChoice.entries.forEach { choice ->
                            GlassPill(choice.label, selected = if (StereoModePrefs.autoSelected)
                                choice == PackingChoice.AUTO else choice == StereoModePrefs.packing) {
                                StereoModePrefs.selectPacking(traceContext, choice)
                                ExternalViewportSessionState.reset()
                                // B12-16: a harmless setting change keeps the panel open.
                            }
                        }
                        if (StereoModePrefs.packing != PackingChoice.AUTO) {
                            GlassPill("Forget saved ${StereoModePrefs.packing.label}", selected = false) {
                                StereoModePrefs.forgetPacking(traceContext)
                                ExternalViewportSessionState.reset()
                            }
                        }
                        if (ExternalPlayerHudState.swapAvailable) {
                            GlassPill("Eye Swap", selected = StereoModePrefs.swapEyesSelected) {
                                if (ExternalPlayerHudState.swapAvailable) StereoModePrefs.setSwapEyes(traceContext, !StereoModePrefs.swapEyesSelected)
                            }
                        } else Text(when {
                            !GlassesDisplay3d.active -> "Eye Swap · switch glasses to hardware 3D first"
                            ExternalPlayerHudState.sourceMode == com.sole.cinevault.glasses.stereo.StereoPlaybackMode.NORMAL_2D ->
                                "Eye Swap · select an SBS or top/bottom layout"
                            else -> "Eye Swap requires an active, compatible SDR stereo processor. HDR stays protected."
                        }, color = AmberCore)
                    }
                    Text("Glasses hardware mode", color = androidx.compose.ui.graphics.Color.LightGray)
                    GlassesDisplayModePill(traceContext)
                }
                if (adjust) {
                    val view = ExternalViewportSessionState
                    if (canTransformVideo) {
                        val zoomPercent = (view.transform.scale * 100f).toInt()
                        Text("Film picture · $zoomPercent%", color = androidx.compose.ui.graphics.Color.White)
                        GlassPill("Auto Fit", selected = view.fit == ScreenFit.AUTO) { view.reset() }
                        GlassPill("Fill", selected = view.fit == ScreenFit.FILL) { view.select(ScreenFit.FILL, GlassesDisplay3d.active) }
                        GlassPill("Original", selected = view.fit == ScreenFit.ORIGINAL) { view.select(ScreenFit.ORIGINAL, GlassesDisplay3d.active) }
                        GlassPill("Stretch", selected = view.fit == ScreenFit.STRETCH) { view.select(ScreenFit.STRETCH, GlassesDisplay3d.active) }
                        GlassPill("Back row") { view.size(.70f) }
                        GlassPill("Middle row") { view.size(.85f) }
                        GlassPill("Front row") { view.size(1f) }
                    }
                    Text("Advanced", color = androidx.compose.ui.graphics.Color.LightGray)
                    if (canTransformVideo) {
                        Text("Film zoom (50–200%)", color = androidx.compose.ui.graphics.Color.LightGray)
                        androidx.compose.material3.Slider(
                            value = view.transform.scale.coerceIn(.5f, 2f),
                            onValueChange = { view.size(it) }, valueRange = .5f..2f,
                            modifier = Modifier.width(160.dp)
                        )
                        GlassPill("−") { view.size(view.transform.scale - .05f) }
                        GlassPill("+") { view.size(view.transform.scale + .05f) }
                        GlassPill("←") { view.applyPadGesture(1f,-.03f,0f) }
                        GlassPill("→") { view.applyPadGesture(1f,.03f,0f) }
                        GlassPill("↑") { view.applyPadGesture(1f,0f,-.03f) }
                        GlassPill("↓") { view.applyPadGesture(1f,0f,.03f) }
                        GlassPill("Reset picture") { view.reset() }
                    }
                    Text("Glasses screen size (75–100%)", color = androidx.compose.ui.graphics.Color.LightGray)
                    GlassSizeCapsule(
                        scale = GlassesScreenSize.scale,
                        onSmaller = { GlassesScreenSize.smaller(traceContext) },
                        onReset = { GlassesScreenSize.set(traceContext, 1f) },
                        onBigger = { GlassesScreenSize.bigger(traceContext) },
                    )
                    if (externalFilmPlaying) GlassPill("2-finger hold · ${holdRate}×") {
                        holdRate = nextHoldRate(holdRate)
                        ExternalPlayerHudState.showGesture("Hold two fingers for ${holdRate}×", "Avoid system screenshot gestures", null)
                    }
                }
            }
            com.sole.cinevault.glasses.keyboard.TabletKeyboardField(Modifier.align(Alignment.TopCenter).padding(top = 48.dp, start = 16.dp, end = 16.dp))
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            com.sole.cinevault.glasses.keyboard.TabletKeyboardField(Modifier.align(Alignment.TopCenter).padding(top = 48.dp, start = 16.dp, end = 16.dp))
            FlowRow(
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassSizeCapsule(
                    scale = GlassesScreenSize.scale,
                    onSmaller = { GlassesScreenSize.smaller(traceContext) },
                    onReset = { GlassesScreenSize.set(traceContext, 1f) },
                    onBigger = { GlassesScreenSize.bigger(traceContext) },
                )
                GlassesDisplayModePill(traceContext)
                GlassPill("Back to Glasses") { selectTablet(false) }
                if (!com.sole.cinevault.profiles.ParentalPolicy.isKids) {
                    GlassPill(com.sole.cinevault.glasses.capture.GlassesCapture.indicator) {
                        session.openCapture()
                    }
                }
            }
        }
    }
}

/** Five fingers spreading apart = give the tablet back. Observes only; never consumes. */
@Composable
private fun Modifier.fiveFingerReturn(onReturn: () -> Unit): Modifier {
    val latestReturn by rememberUpdatedState(onReturn)
    return pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val escape = FiveFingerEscape()
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.count { it.pressed }
            if (escape.sample(pressed, if (pressed >= 5) event.calculateZoom() else 1f)) latestReturn()
        } while (event.changes.any { it.pressed })
    }
    }
}


internal class FiveFingerEscape {
    private var spread = 1f
    private var fired = false

    fun sample(pressed: Int, zoom: Float): Boolean {
        if (fired) return false
        if (pressed < 5 || !zoom.isFinite() || zoom <= 0f) {
            spread = 1f
            return false
        }
        spread *= zoom
        if (spread < FIVE_FINGER_SPREAD) return false
        fired = true
        return true
    }
}
