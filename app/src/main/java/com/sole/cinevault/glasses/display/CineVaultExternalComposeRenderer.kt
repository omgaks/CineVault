package com.sole.cinevault.glasses.display

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.sole.cinevault.glasses.GlassesFilmOwner
import com.sole.cinevault.glasses.keyboard.GlassesKeyboardOverlay
import com.sole.cinevault.glasses.keyboard.GlassesKeyboardState
import com.sole.cinevault.glasses.keyboard.GlassesTextInputHost
import com.sole.cinevault.glasses.GlassesTrace
import androidx.compose.ui.layout.onSizeChanged
import android.app.Activity
import android.app.Presentation
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.sole.cinevault.CineVaultRoot
import com.sole.cinevault.GlassesCalibrationPrompt
import com.sole.cinevault.needsCalibration
import com.sole.cinevault.glasses.halo.HaloCanonicalCineVaultSurface
import com.sole.cinevault.glasses.halo.HaloRenderDestinationPolicy
import com.sole.cinevault.ui.theme.CineVaultTheme

/**
 * External rendering enters the SAME canonical CineVault session/root.
 *
 * R1 hardens Halo ownership at the render-destination boundary: only this
 * EXTERNAL_DISPLAY composition may enable the Halo cursor/receiver.
 */
internal class CineVaultExternalComposeRenderer(
    private val activity: Activity,
    private val session: com.sole.cinevault.glasses.AppGlassesSession,
) : ExternalCineVaultRenderer {

    private var presentation: CineVaultExternalPresentation? = null
    private var attachedDisplayId by mutableStateOf<Int?>(null)

    internal var lostWindow by mutableStateOf(0)
        private set

    override fun attach(displayId: Int) {
        if (attachedDisplayId == displayId && presentation?.isShowing == true) return
        detach()
        val window = openWindow(displayId) ?: return
        com.sole.cinevault.glasses.capture.GlassesCapture.window = window.window
        GlassesTrace.presentation = Integer.toHexString(System.identityHashCode(window))
        com.sole.cinevault.glasses.GlassesLinkState.presentationShowing = true
        GlassesTrace.log(activity, "presentation shown display=$displayId")
        presentation = window
        attachedDisplayId = displayId
        GlassesWindowRepair.handler = ::rebuild
    }

    /**
     * Replace the glasses window with a fresh one on the same display, the way unlocking the
     * tablet does, but WITHOUT ending the glasses session: the new window is shown before the
     * old one closes, so the film never hands back to the tablet and nothing pauses.
     */
    internal fun rebuild(reason: String) {
        val id = attachedDisplayId ?: return
        val old = presentation ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        GlassesTrace.log(activity, "presentation rebuild display=$id reason=$reason")
        val window = openWindow(id) ?: return
        com.sole.cinevault.glasses.capture.GlassesCapture.window = window.window
        GlassesTrace.presentation = Integer.toHexString(System.identityHashCode(window))
        com.sole.cinevault.glasses.GlassesLinkState.presentationShowing = true
        presentation = window
        // The old window's dismiss listener ignores it (it is no longer current), and its
        // stale generation leaves the shared glasses state to the new window.
        old.dismiss()
    }

    private fun openWindow(displayId: Int): CineVaultExternalPresentation? {
        val display = findDisplay(displayId) ?: return null
        if (!display.isValid || activity.isFinishing || activity.isDestroyed) return null
        val window = CineVaultExternalPresentation(activity, display, session)
        window.setOnDismissListener {
            // A queued dismissal from the previous display must not clear its successor.
            if (presentation === window) {
                presentation = null
                attachedDisplayId = null
                lostWindow++
            }
        }
        try {
            window.show()
        } catch (removed: android.view.WindowManager.InvalidDisplayException) {
            // The display vanished between enumeration and WindowManager.addView.
            window.dismiss()
            android.util.Log.w("CineVaultDisplay", "External display removed during attach")
            return null
        }
        return window
    }

    override fun detach() {
        if (GlassesWindowRepair.handler == ::rebuild) GlassesWindowRepair.handler = null
        if (presentation != null) GlassesTrace.log(activity, "app detach display=$attachedDisplayId")
        presentation?.dismiss()
        presentation = null
        attachedDisplayId = null
    }

    internal fun isAttachedTo(displayId: Int): Boolean =
        attachedDisplayId == displayId && presentation?.isShowing == true

    private fun findDisplay(displayId: Int): Display? {
        val manager = activity.getSystemService(DisplayManager::class.java)
        return manager?.displays?.firstOrNull { it.displayId == displayId }
    }
}

private class CineVaultExternalPresentation(
    private val hostActivity: Activity,
    display: Display,
    private val session: com.sole.cinevault.glasses.AppGlassesSession,
) : Presentation(hostActivity, display),
    LifecycleOwner,
    SavedStateRegistryOwner,
    ViewModelStoreOwner,
    OnBackPressedDispatcherOwner,
    ActivityResultRegistryOwner {

    private var generation = -1L
    private var timing by mutableStateOf(display.mode)

    private var lastChange: String? = null

    override fun onDisplayChanged() {
        super.onDisplayChanged()
        if (display.isValid && lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            val mode = display.mode
            // B10-03 evidence: b9 031445 lines 106-113 show display changes on the movie details
            // screen with no window geometry following. One line per distinct change: what the
            // display reports, what this window is laid out at, its generation and lifecycle.
            val decor = window?.decorView
            val line = presentationChangeLine(mode.modeId, mode.physicalWidth, mode.physicalHeight,
                decor?.width ?: -1, decor?.height ?: -1, generation, lifecycleRegistry.currentState.name)
            if (line != lastChange) {
                lastChange = line
                com.sole.cinevault.glasses.GlassesTrace.event(line)
            }
            val modeChanged = timing.modeId != mode.modeId
            if (timing.physicalWidth != mode.physicalWidth || timing.physicalHeight != mode.physicalHeight) {
                if (GlassesFilmOwner.isCurrent(generation)) GlassesDisplay3d.set(false)
            }
            timing = mode
            // A real mode change (2D <-> 3D) must re-measure this window; a repeat callback
            // with the same mode does nothing.
            if (modeChanged) decor?.requestLayout()
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    // A Presentation is a plain Dialog, so it has no back-button owner of its own. The
    // full CineVault tree uses BackHandler, which crashed with "No
    // OnBackPressedDispatcherOwner" the moment the glasses showed the real app.
    // Same story for launchers (rememberLauncherForActivityResult): borrow the phone
    // activity's registry so file pickers etc. work from the glasses copy too.
    override val activityResultRegistry: ActivityResultRegistry
        get() = (hostActivity as ComponentActivity).activityResultRegistry

    private val backDispatcher = OnBackPressedDispatcher()
    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = backDispatcher

    override fun onCreate(savedInstanceState: Bundle?) {
        savedStateController.performAttach()
        savedStateController.performRestore(savedInstanceState)
        super.onCreate(savedInstanceState)
        generation = com.sole.cinevault.glasses.GlassesFilmOwner.begin()
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        ExternalViewportSessionState.bindProfile(
            profileName = display.name,
            restoredTransform =
                ExternalViewportProfilePrefs.load(
                    context = context,
                    displayName = display.name,
                ),
            onTransformChanged = { transform ->
                ExternalViewportProfilePrefs.save(
                    context = context,
                    displayName = display.name,
                    transform = transform,
                )
            },
        )

        GlassesScreenSize.bind(context, display.name)
        com.sole.cinevault.glasses.halo.PadScrollPrefs.load(context)
        GlassesDisplay3d.set(false)
        GlassesDisplay3d.load(context)
        GlassesDisplay3d.wideDetected = looksLikeDualEyeDisplay(timing.physicalWidth, timing.physicalHeight)
        com.sole.cinevault.glasses.stereo.StereoModePrefs.load(context)
        GlassesBackBridge.handler = { backDispatcher.onBackPressed() }

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@CineVaultExternalPresentation)
            setViewTreeSavedStateRegistryOwner(this@CineVaultExternalPresentation)
            setViewTreeViewModelStoreOwner(this@CineVaultExternalPresentation)

            setContent {
                CineVaultTheme {
                    CompositionLocalProvider(
                        androidx.activity.compose.LocalActivity provides hostActivity,
                        com.sole.cinevault.glasses.LocalAppGlassesSession provides session,
                        com.sole.cinevault.glasses.LocalWindowGeneration provides generation,
                        LocalCineVaultRenderDestination provides
                            CineVaultRenderDestination.EXTERNAL_DISPLAY,
                        LocalOnBackPressedDispatcherOwner provides
                            this@CineVaultExternalPresentation,
                        LocalActivityResultRegistryOwner provides
                            this@CineVaultExternalPresentation,
                    ) {
                        CineVaultSessionRoot {
                            val configuration = LocalConfiguration.current
                            var showCalibration by remember(display.name) {
                                mutableStateOf(
                                    needsCalibration(
                                        context = context,
                                        displayName = display.name,
                                    )
                                )
                            }

                            // Settings -> "Recalibrate" shows the card again.
                            val recalibrateStamp = com.sole.cinevault.glasses.GlassesReplay.calibrationStamp
                            androidx.compose.runtime.LaunchedEffect(recalibrateStamp) {
                                if (recalibrateStamp != 0L) showCalibration = true
                            }

                            val haloEnabled =
                                HaloRenderDestinationPolicy.shouldOwnHalo(
                                    CineVaultRenderDestination.EXTERNAL_DISPLAY
                                )

                            // The glasses' own 3D mode makes their screen twice as wide. Watch for
                            // that so the app stays normal-looking without any switch to flip.
                            val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
                            val dualEyeWindow = outputLooksStereo(
                                timing.physicalWidth, timing.physicalHeight,
                                windowSize.width,
                                windowSize.height,
                                GlassesDisplay3d.wideDetected,
                            )
                            val display3dActive = GlassesDisplay3d.enabled ||
                                (GlassesDisplay3d.autoDetect && dualEyeWindow)
                            androidx.compose.runtime.LaunchedEffect(timing, windowSize, display3dActive) {
                                GlassesTrace.event("mode=${timing.modeId} timing=${timing.physicalWidth}x${timing.physicalHeight} refresh=${"%.2f".format(java.util.Locale.ROOT, timing.refreshRate)} window=$windowSize dual=$display3dActive forced=${GlassesDisplay3d.enabled} auto=${GlassesDisplay3d.autoDetect}")
                            }
                            androidx.compose.runtime.SideEffect {
                                if (GlassesFilmOwner.isCurrent(generation)) {
                                    GlassesDisplay3d.wideDetected = dualEyeWindow
                                    if (dualEyeWindow && GlassesDisplay3d.wanted3dOnReconnect) {
                                        GlassesDisplay3d.wanted3dOnReconnect = false
                                        GlassesTrace.event("glasses 3D confirmed again after reconnect")
                                    }
                                    if (GlassesDisplay3d.wanted3dOnReconnect && !GlassesFilmOwner.externalShowsPlayer &&
                                        com.sole.cinevault.CineVaultPlayerHolder.currentPlayer == null) {
                                        GlassesDisplay3d.wanted3dOnReconnect = false
                                    }
                                }
                            }
                            val filmActive = GlassesFilmOwner.externalShowsPlayer ||
                                com.sole.cinevault.CineVaultPlayerHolder.currentPlayer != null
                            // A projected SurfaceView always owns the entire packed window.
                            // Unsupported transitions are masked by PlayerVideoSurface. Never
                            // wrap the movie in the browsing UI's half-width duplication layer.
                            val fullFrameFilm = com.sole.cinevault.glasses.stereo.ownsPackedWindow(
                                display3dActive, com.sole.cinevault.glasses.PlayerOutput.external != null,
                                filmActive, ExternalPlayerHudState.fullFrame3d)

                            val eyeOutput = GlassesEyeOutputPolicy.resolve(
                                hardware3d = display3dActive,
                                filmActive = filmActive,
                                nativeStereoFilm = fullFrameFilm && ExternalPlayerHudState.nativeStereoFilm,
                            )
                            // WP1 evidence: one line whenever the glasses geometry decision changes, so
                            // the first correct frame can be compared with any later wrong output.
                            val eyeSplitNow = eyeOutput.interfaceLayer == GlassesEyeOutput.DUPLICATED_MONO && !fullFrameFilm
                            val stereoCursorNow = fullFrameFilm && eyeOutput.interfaceLayer == GlassesEyeOutput.DUPLICATED_MONO
                            val controlsNow = ExternalPlayerHudState.controlsVisible
                            androidx.compose.runtime.LaunchedEffect(display3dActive, filmActive, fullFrameFilm, eyeOutput,
                                eyeSplitNow, stereoCursorNow, controlsNow, windowSize, ExternalPlayerHudState.fullFrame3d,
                                ExternalPlayerHudState.nativeStereoFilm) {
                                GlassesTrace.event(geometryTraceLine(
                                    windowWidth = windowSize.width, windowHeight = windowSize.height, dual = display3dActive,
                                    film = filmActive, projected = com.sole.cinevault.glasses.PlayerOutput.external != null,
                                    packed = ExternalPlayerHudState.fullFrame3d, nativeStereo = ExternalPlayerHudState.nativeStereoFilm,
                                    fullFrameFilm = fullFrameFilm, video = eyeOutput.video.name, ui = eyeOutput.interfaceLayer.name,
                                    eyeSplit = eyeSplitNow, stereoCursor = stereoCursorNow, controls = controlsNow,
                                    scale = if (filmActive) GlassesScreenSizePolicy.effective(GlassesScreenSize.scale, fullFrameFilm)
                                        else GlassesScreenSize.scale))
                            }
                            // Both native stereo and GPU-duplicated mono require a full video surface.
                            // Browsing retains the existing interface eye duplication.
                            // Everything (the app, the film, the calibration card) lives INSIDE
                            // the Halo surface so the glasses pointer can reach all of it.
                            HaloCanonicalCineVaultSurface(
                                enabled = haloEnabled,
                                acceptRemoteInput = haloEnabled,
                                eyeSplit = eyeOutput.interfaceLayer == GlassesEyeOutput.DUPLICATED_MONO &&
                                    !fullFrameFilm,
                                autoHideCursor = filmActive && !session.intro,
                                stereoCursor = fullFrameFilm &&
                                    eyeOutput.interfaceLayer == GlassesEyeOutput.DUPLICATED_MONO,
                            ) {
                                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                                    // Shrunk toward the centre so edges the glasses crop stay visible.
                                    // Touch hit-testing follows the scaling, so the pointer stays accurate.
                                    // A 3D side-by-side film keeps the full frame (depth would break if
                                    // shrunk); everything else follows the chosen size.
                                    val appScale =
                                        if (filmActive) {
                                            GlassesScreenSizePolicy.effective(
                                                chosen = GlassesScreenSize.scale,
                                                fullFrame3d = fullFrameFilm,
                                            )
                                        } else {
                                            GlassesScreenSize.scale
                                        }
                                    // The glasses window has no system keyboard, so text fields in the
                                    // glasses copy type through the app's own on-screen keyboard.
                                    var keyboardHeight by remember(windowSize) { mutableStateOf(0) }
                                    val measured = with(androidx.compose.ui.platform.LocalDensity.current) { keyboardHeight.toDp() }
                                    val keyboardPadding =
                                        if (GlassesKeyboardState.visible && !fullFrameFilm) measured else 0.dp
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(bottom = keyboardPadding)
                                            .graphicsLayer {
                                                scaleX = appScale
                                                scaleY = appScale
                                            },
                                    ) {
                                        GlassesTextInputHost { ProjectedWindows { CineVaultRoot() } }
                                    }

                                    // Project the host-owned UI only, never a second player.
                                    com.sole.cinevault.glasses.PlayerOutput.external?.let { film ->
                                        // The movie owns its viewport. The app-size preference applies to navigation.
                                        // B13-09: the film needs its own dialog and typing hosts. Without them every
                                        // dialog opened from the projected player (Audio Output, subtitle choice)
                                        // found no window to draw in and showed on neither screen.
                                        GlassesTextInputHost {
                                            ProjectedWindows(frame = { ExternalFlatControlsLayer(duplicateEyes = fullFrameFilm, content = it) }) {
                                                Box(Modifier.fillMaxSize()) { film() }
                                            }
                                        }
                                    }

                                    if (filmActive) {
                                        if (fullFrameFilm) {
                                            ExternalFlatControlsLayer(duplicateEyes = true) {
                                                ExternalStereoNoticeOverlay()
                                            }
                                        } else {
                                            ExternalStereoNoticeOverlay()
                                        }
                                    }

                                    GlassesReturnTo3dPrompt(
                                        show = shouldPromptReturnTo3d(
                                            wanted = GlassesDisplay3d.wanted3dOnReconnect,
                                            dualNow = dualEyeWindow,
                                            filmShown = filmActive,
                                            filmIncompatibleIn3d = com.sole.cinevault.glasses.stereo.Blocked3dSession.incompatibleIn3d,
                                        ),
                                        timing = "${timing.physicalWidth}x${timing.physicalHeight}",
                                        modifier = Modifier.align(Alignment.TopCenter),
                                    )

                                    GlassesReturnTo2dNote(
                                        show = shouldShowReturnTo2dNote(
                                            display3dActive = display3dActive,
                                            filmShown = filmActive,
                                            fullFrame3dFilm = fullFrameFilm,
                                        ),
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                    )

                                    val keyboard: @androidx.compose.runtime.Composable () -> Unit = {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            GlassesKeyboardOverlay(modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { keyboardHeight = it.height })
                                        }
                                    }
                                    val calibration: @androidx.compose.runtime.Composable () -> Unit = {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            GlassesCalibrationPrompt(
                                                visible = showCalibration && !session.intro,
                                                displayName = display.name,
                                                isLandscape =
                                                    configuration.orientation ==
                                                        android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                                                onDone = { showCalibration = false },
                                                modifier = Modifier.align(Alignment.Center),
                                            )
                                        }
                                    }
                                    if (fullFrameFilm && GlassesKeyboardState.visible) {
                                        ExternalFlatControlsLayer(duplicateEyes = true, content = keyboard)
                                    } else {
                                        keyboard()
                                    }
                                    if (session.showTutorial) {
                                        ExternalFlatControlsLayer(duplicateEyes = fullFrameFilm) {
                                            androidx.activity.compose.BackHandler { session.finishTutorial() }
                                            com.sole.cinevault.glasses.tutorial.GlassesFirstRunTutorial(
                                                visible = true, onDismiss = { session.finishTutorial() }
                                            )
                                        }
                                    }
                                    if (fullFrameFilm && showCalibration) {
                                        ExternalFlatControlsLayer(duplicateEyes = true, content = calibration)
                                    } else {
                                        calibration()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        setContentView(composeView)
    }

    override fun onStart() {
        super.onStart()
        if (lifetime.canStart(lifecycleRegistry.currentState == Lifecycle.State.DESTROYED)) {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }
    }

    private fun detachCapture() {
        val capture = com.sole.cinevault.glasses.capture.GlassesCapture
        if (capture.window === window) {
            // Record Trace is separate and keeps recording through window changes.
            capture.stop("window stopped")
            capture.window = null
        }
    }

    override fun onStop() {
        detachCapture()
        // A late onStop after teardown must never resurrect a destroyed lifecycle.
        if (lifetime.canStop(lifecycleRegistry.currentState == Lifecycle.State.DESTROYED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
        super.onStop()
    }

    private val lifetime = PresentationLifetime()

    override fun dismiss() {
        if (!lifetime.beginDismiss()) return
        detachCapture()
        GlassesTrace.log(context, "dismiss display=${display.displayId} valid=${display.isValid}")
        // Only the current window may release the shared controls and per-display viewport.
        if (com.sole.cinevault.glasses.GlassesFilmOwner.end(generation)) {
            GlassesTrace.presentation = "-"
            com.sole.cinevault.glasses.GlassesLinkState.presentationShowing = false
            GlassesBackBridge.handler = null
            ExternalViewportSessionState.unbindProfile(display.name)
            if (GlassesDisplay3d.wideDetected && com.sole.cinevault.CineVaultPlayerHolder.currentPlayer != null) {
                // A film that can't play in 3D was the reason to leave it; don't ask to return.
                val incompatible = com.sole.cinevault.glasses.stereo.Blocked3dSession.incompatibleIn3d
                GlassesDisplay3d.wanted3dOnReconnect = !incompatible
                GlassesTrace.event("glasses left in 3D during playback · desired3d=${!incompatible} filmIncompatibleIn3d=$incompatible")
            }
            GlassesDisplay3d.wideDetected = false
        }
        try {
            super.dismiss() // Android calls onStop while the lifecycle is still alive.
        } finally {
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            }
            viewModelStore.clear()
        }
    }
}

/**
 * One privacy-safe line describing how the glasses window is laid out right now: window size,
 * per-eye viewport width, and which content is drawn once, per eye, or duplicated.
 */
internal fun geometryTraceLine(
    windowWidth: Int, windowHeight: Int, dual: Boolean, film: Boolean, projected: Boolean, packed: Boolean,
    nativeStereo: Boolean, fullFrameFilm: Boolean, video: String, ui: String, eyeSplit: Boolean,
    stereoCursor: Boolean, controls: Boolean, scale: Float,
): String {
    val eyeWidth = if (dual) windowWidth / 2 else windowWidth
    return "geometry window=${windowWidth}x$windowHeight eye=${eyeWidth}x$windowHeight dual=$dual film=$film " +
        "projected=$projected packed=$packed nativeStereo=$nativeStereo fullFrameFilm=$fullFrameFilm " +
        "video=$video ui=$ui uiDuplicated=$eyeSplit haloPerEye=$stereoCursor controls=$controls " +
        "scale=${"%.2f".format(java.util.Locale.ROOT, scale)}"
}

internal fun presentationChangeLine(modeId: Int, modeWidth: Int, modeHeight: Int, windowWidth: Int, windowHeight: Int,
                                    generation: Long, lifecycle: String): String {
    val matches = windowWidth <= 0 || (kotlin.math.abs(windowWidth - modeWidth) <= 2 && kotlin.math.abs(windowHeight - modeHeight) <= 2)
    return "presentation display changed mode=$modeId timing=${modeWidth}x$modeHeight window=${windowWidth}x$windowHeight " +
        "matches=$matches generation=$generation lifecycle=$lifecycle"
}
