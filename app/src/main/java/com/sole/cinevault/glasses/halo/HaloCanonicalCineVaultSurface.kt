package com.sole.cinevault.glasses.halo

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import com.sole.cinevault.glasses.display.drawForBothEyes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Canonical CineVault surface for Halo.
 *
 * Feedback closes the activation pipeline by routing confirmed outcomes through
 * the canonical feedback policy before rendering success feedback.
 * Android/Compose still owns the real target hit test. The surface no longer
 * defines success semantics itself; HaloActivationFeedbackPolicy owns that contract.
 */
@Composable
fun HaloCanonicalCineVaultSurface(
    enabled: Boolean = true,
    acceptRemoteInput: Boolean = false,
    onActivity: (HaloActivityEvent) -> Unit = {},
    /** Glasses in their own 3D display mode: lay out in the left half, draw again for the right eye. */
    eyeSplit: Boolean = false,
    /** Hide the pointer a moment after it stops moving (used while a film plays). */
    autoHideCursor: Boolean = false,
    modifier: Modifier = Modifier,
    /** Duplicate only the cursor over a full-width stereo film. */
    stereoCursor: Boolean = false,
    content: @Composable () -> Unit,
) {
    androidx.compose.runtime.DisposableEffect(eyeSplit, stereoCursor) {
        HaloSurfaceBounds.widthFraction = if (eyeSplit || stereoCursor) 0.5f else 1f
        onDispose { HaloSurfaceBounds.widthFraction = 1f }
    }
    var lastMoveStamp by remember { mutableStateOf(0L) }
    var cursorIdle by remember { mutableStateOf(false) }
    LaunchedEffect(lastMoveStamp, autoHideCursor) {
        cursorIdle = false
        if (autoHideCursor) {
            delay(2500L)
            cursorIdle = true
        }
    }
    val coordinator = remember { HaloInteractionCoordinator() }
    val clock = remember { HaloEventClock() }
    val pulseController = remember { HaloClickPulseController() }
    val rootView = LocalView.current
    val syntheticGuard = remember { HaloSyntheticDispatchGuard() }
    val targetDispatcher = remember(rootView) { HaloCanonicalTargetDispatcher(rootView) }
    val dragDispatcher = remember(rootView, syntheticGuard) {
        HaloCanonicalDragDispatcher(rootView, syntheticGuard)
    }

    var haloPosition by remember { mutableStateOf<HaloVector?>(null) }
    var haloStable by remember { mutableStateOf(false) }
    var awareness by remember {
        mutableStateOf(
            HaloTargetAwareness(
                HaloTargetPresence.UNAVAILABLE,
                HaloFocusConfidence.NONE,
                false,
            )
        )
    }
    var miss by remember { mutableStateOf(false) }
    var pulseGeneration by remember { mutableStateOf(0) }
    var pulseProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pulseGeneration) {
        if (pulseGeneration == 0) return@LaunchedEffect
        while (true) {
            val progress = pulseController.progress(SystemClock.uptimeMillis())
            pulseProgress = progress
            if (progress <= 0f) break
            delay(16L)
        }
    }

    val processSample: (HaloPointerSample) -> Unit = { sample ->
        if (!syntheticGuard.isDispatching() &&
            !targetDispatcher.isDispatchingSyntheticClick()
        ) {
            val now = SystemClock.uptimeMillis()
            val frame = coordinator.update(
                sample = sample,
                eventTimeMillis = now,
                deltaTimeMillis = clock.deltaMillis(now),
                holdTarget = { point ->
                    CompareBounds.contains(rootView, point.x * HaloSurfaceBounds.projectedWidthPx(rootView.width),
                        point.y * rootView.height)
                },
            )

            com.sole.cinevault.glasses.GlassesTrace.pointer(
                frame.position.x, frame.position.y, sample.pressed, sample.moveOnly)
            haloPosition = frame.position
            HaloSeekGeometry.pointerAt(
                frame.position.x * HaloSurfaceBounds.projectedWidthPx(rootView.width), frame.position.y * rootView.height)
            haloStable = frame.stability.isStable
            lastMoveStamp = now

            val currentAwareness = HaloTargetAwarenessResolver.resolve(
                position = frame.position,
                widthPx = HaloSurfaceBounds.projectedWidthPx(rootView.width),
                heightPx = rootView.height,
                focusConfidence = frame.focusConfidence,
            )
            awareness = currentAwareness

            frame.activity?.let(onActivity)
            frame.dragEvents.forEach {
                if (it.type != HaloDragEventType.DRAG) com.sole.cinevault.glasses.GlassesTrace.event("pointer=${it.type}")
                dragDispatcher.dispatch(it)
            }

            val dragging = frame.dragEvents.isNotEmpty()

            frame.clickEvents
                .firstOrNull { it.type == HaloClickEventType.CLICK }
                ?.let { click ->
                    val decision = HaloTargetActivationPolicy.decide(
                        awareness = currentAwareness,
                        clickQualified = true,
                        dragging = dragging,
                    )

                    val dispatchHandled =
                        if (decision == HaloTargetActivationDecision.DISPATCH) {
                            targetDispatcher.dispatchClick(click.position)
                        } else {
                            null
                        }

                    val outcome = HaloTargetActivationOutcomeResolver.resolve(
                        decision = decision,
                        dispatchHandled = dispatchHandled,
                    )

                    val feedback = HaloActivationFeedbackPolicy.resolve(
                        outcome = outcome,
                        visualPulseRequested = click.feedback.visualPulse,
                    )

                    com.sole.cinevault.glasses.GlassesTrace.event("halo activation=$outcome decision=$decision")
                    miss = outcome == HaloTargetActivationOutcome.UNHANDLED || outcome == HaloTargetActivationOutcome.BLOCKED
                    if (feedback.showSuccessPulse || miss) {
                        pulseController.trigger(now)
                        pulseProgress = 1f
                        pulseGeneration += 1
                    }
                }
        }
    }

    // Two-finger scroll from the tablet becomes mouse-wheel ticks under the Halo, so the pointer
    // never moves, there is no edge to run out of, and a slider is never dragged by accident.
    val wheelDispatcher = remember(rootView, syntheticGuard) { HaloWheelDispatcher(rootView, syntheticGuard) }
    val processScroll: (HaloRemoteInputSession.ScrollPhase, Float, Float) -> Unit = { phase, dx, dy ->
        val origin = haloPosition ?: HaloVector(0.5f, 0.5f)
        lastMoveStamp = SystemClock.uptimeMillis()
        when (phase) {
            HaloRemoteInputSession.ScrollPhase.START -> wheelDispatcher.hover(origin)
            HaloRemoteInputSession.ScrollPhase.MOVE -> {
                val density = rootView.resources.displayMetrics.density.coerceAtLeast(1f)
                // Finger up = see what is below = wheel down (negative); finger left = wheel right.
                wheelDispatcher.scroll(
                    position = origin,
                    vScroll = scrollSign(PadScrollPrefs.reversed) * wheelUnits(dy, rootView.height / density),
                    hScroll = -scrollSign(PadScrollPrefs.reversed) * wheelUnits(dx, HaloSurfaceBounds.projectedWidthPx(rootView.width) / density),
                )
            }
            HaloRemoteInputSession.ScrollPhase.END -> Unit
        }
    }

    val latestSample by rememberUpdatedState(processSample)
    val latestScroll by rememberUpdatedState(processScroll)
    DisposableEffect(enabled, acceptRemoteInput, dragDispatcher) {
        if (enabled && acceptRemoteInput) {
            HaloRemoteInputSession.setReceiver { latestSample(it) }
            HaloRemoteInputSession.setScrollReceiver { phase, dx, dy -> latestScroll(phase, dx, dy) }
            HaloRemoteInputSession.setCancelReceiver {
                com.sole.cinevault.glasses.GlassesTrace.event("pointer cancel")
                dragDispatcher.cancel()
                coordinator.reset(haloPosition)
                clock.reset()
            }
        }

        onDispose {
            if (acceptRemoteInput) {
                HaloRemoteInputSession.setScrollReceiver(null)
                HaloRemoteInputSession.setCancelReceiver(null)
                HaloRemoteInputSession.setReceiver(null)
                HaloRemoteInputSession.clearTargetViewport()
            }
            dragDispatcher.cancel()
            coordinator.reset()
            clock.reset()
            pulseController.reset()
            pulseProgress = 0f
            awareness = HaloTargetAwareness(
                HaloTargetPresence.UNAVAILABLE,
                HaloFocusConfidence.NONE,
                false,
            )
        }
    }

    var measuredSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    LaunchedEffect(measuredSize, eyeSplit, stereoCursor, acceptRemoteInput) {
        if (acceptRemoteInput && measuredSize.width > 0 && measuredSize.height > 0) {
            HaloRemoteInputSession.updateTargetViewport(
                widthPx = (measuredSize.width * if (eyeSplit || stereoCursor) 0.5f else 1f).toInt().coerceAtLeast(1),
                heightPx = measuredSize.height,
            )
        }
    }
    HaloInputSurface(
        enabled = enabled,
        modifier =
            modifier
                .fillMaxSize()
                .onSizeChanged { measuredSize = it },
        onSample = processSample,
    ) {
        Box(
            if (eyeSplit) Modifier.fillMaxSize().drawForBothEyes() else Modifier.fillMaxSize(),
        ) {
            Box(
                if (eyeSplit) {
                    Modifier.fillMaxHeight().fillMaxWidth(0.5f)
                } else {
                    Modifier.fillMaxSize()
                },
            ) {
                content()
                if (enabled && !cursorIdle && !stereoCursor) {
                    haloPosition?.let {
                        HaloCursor(
                            position = it,
                            stable = haloStable,
                            awareness = awareness,
                            pulseProgress = pulseProgress,
                            miss = miss,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            if (enabled && !cursorIdle && stereoCursor && !eyeSplit) {
                haloPosition?.let {
                    Box(Modifier.fillMaxSize().drawForBothEyes()) {
                        HaloCursor(
                            position = it,
                            stable = haloStable,
                            awareness = awareness,
                            pulseProgress = pulseProgress,
                            miss = miss,
                            modifier = Modifier.fillMaxHeight().fillMaxWidth(0.5f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HaloCursor(
    position: HaloVector,
    stable: Boolean,
    awareness: HaloTargetAwareness,
    pulseProgress: Float,
    miss: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val normalRadius = with(density) { 9.dp.toPx() }
    val precisionRadius = with(density) { 6.dp.toPx() }
    val normalRing = with(density) { 15.dp.toPx() }
    val precisionRing = with(density) { 12.dp.toPx() }
    val confidenceRing = with(density) { 18.dp.toPx() }
    val pulseExpansion = with(density) { 8.dp.toPx() }
    val stroke = with(density) { 2.dp.toPx() }
    val tick = with(density) { 4.dp.toPx() }

    Canvas(modifier) {
        val centre = Offset(
            position.x.coerceIn(0f, 1f) * size.width,
            position.y.coerceIn(0f, 1f) * size.height,
        )
        val radius = if (stable) precisionRadius else normalRadius

        drawCircle(
            Color.White.copy(alpha = if (stable) 1f else .95f),
            radius,
            centre,
        )
        drawCircle(
            Color.Black.copy(alpha = .72f),
            radius,
            centre,
            style = Stroke(stroke),
        )

        if (stable) {
            drawCircle(
                Color.White.copy(alpha = .78f),
                precisionRing,
                centre,
                style = Stroke(stroke),
            )

            val confidence =
                if (awareness.canPresentFocusFeedback) awareness.focusConfidence
                else HaloFocusConfidence.NONE

            val alpha = when (confidence) {
                HaloFocusConfidence.NONE -> 0f
                HaloFocusConfidence.SETTLING -> .45f
                HaloFocusConfidence.READY -> .72f
                HaloFocusConfidence.STRONG -> 1f
            }

            if (alpha > 0f) {
                val c = Color.White.copy(alpha = alpha)
                drawLine(
                    c,
                    Offset(centre.x - precisionRing - tick, centre.y),
                    Offset(centre.x - precisionRing, centre.y),
                    stroke,
                )
                drawLine(
                    c,
                    Offset(centre.x + precisionRing, centre.y),
                    Offset(centre.x + precisionRing + tick, centre.y),
                    stroke,
                )
                drawLine(
                    c,
                    Offset(centre.x, centre.y - precisionRing - tick),
                    Offset(centre.x, centre.y - precisionRing),
                    stroke,
                )
                drawLine(
                    c,
                    Offset(centre.x, centre.y + precisionRing),
                    Offset(centre.x, centre.y + precisionRing + tick),
                    stroke,
                )
            }

            if (
                confidence == HaloFocusConfidence.READY ||
                confidence == HaloFocusConfidence.STRONG
            ) {
                val confidenceAlpha =
                    if (confidence == HaloFocusConfidence.STRONG) .58f else .30f
                drawCircle(
                    Color.White.copy(alpha = confidenceAlpha),
                    confidenceRing,
                    centre,
                    style = Stroke(stroke),
                )
            }
        }

        val pulse = pulseProgress.coerceIn(0f, 1f)
        if (pulse > 0f) {
            val base = if (stable) precisionRing else normalRing
            drawCircle(
                (if (miss) Color(0xFFFF5555) else Color(0xFFFFC15A)).copy(alpha = .65f * pulse),
                base + pulseExpansion * (1f - pulse),
                centre,
                style = Stroke(stroke),
            )
        }
    }
}

internal class HaloEventClock {
    private var previousMillis: Long? = null

    fun deltaMillis(nowMillis: Long): Long {
        val previous = previousMillis
        previousMillis = nowMillis
        return if (previous == null) {
            16L
        } else {
            (nowMillis - previous).coerceAtLeast(1L)
        }
    }

    fun reset() {
        previousMillis = null
    }
}
