package com.sole.cinevault.subtitles

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Wraps any Studio window content in free-drag behavior, reachable to any
 * part of the screen — the shared requirement across Quick HUD, the
 * Studio pill, and every category window (Download, Power Tools, Style,
 * Settings, Dual Subs). One implementation instead of seven copies of the
 * same clamp-to-bounds math.
 *
 * `dragHandle` content (a grip icon + title row, typically) is where the
 * drag gesture is attached — not the whole window — so sliders, buttons,
 * and other interactive content inside the window still receive their own
 * touch events instead of being swallowed by a drag listener covering the
 * entire surface. Pass `Modifier` through to whatever you want to be the
 * grabbable region.
 *
 * `containerSize` is the bounds the window is clamped within — pass the
 * player's own measured size, not the device screen, so a window can
 * never be dragged out under the system status bar or nav gesture area.
 *
 * Position starts at `initialOffset` and is remembered across
 * recompositions but NOT across the window being closed and reopened —
 * each open starts fresh at `initialOffset`, since a window that
 * "remembers where you left it" across sessions was not part of what was
 * asked for, and silently persisting position is a bigger behavior change
 * than this component should decide on its own.
 */
@Composable
fun DraggableStudioWindow(
    initialOffset: Offset,
    containerSize: IntSize,
    modifier: Modifier = Modifier,
    // B11-06: keep the window's top edge (and right edge) still while its content changes height,
    // e.g. switching Sub Deck tabs; it moves only if the new size would leave the screen.
    keepTopWhileResizing: Boolean = false,
    content: @Composable (dragHandleModifier: Modifier) -> Unit
) {
    var offset by remember(initialOffset) { mutableStateOf(initialOffset) }
    var userMoved by remember(initialOffset) { mutableStateOf(false) }
    var windowSize by remember { mutableStateOf(IntSize.Zero) }

    // Every subtitle window now opens on the Lumen right rail (bottom right, clear of the right
    // pills and above the seek bar) until the user drags it somewhere else.
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Keep clear of the wider job pills (AI Translate, Syncing) that stack at the top right.
    val floating = com.sole.cinevault.PlayerPillMetrics.widestFloating()
    val railEndDp = if (floating > 0.dp) {
        maxOf(
            com.sole.cinevault.LumenRailState.endInset,
            floating + com.sole.cinevault.PlayerPillMetrics.end + 10.dp,
        )
    } else {
        com.sole.cinevault.LumenRailState.endInset
    }
    val railEndPx = with(density) { railEndDp.toPx() }
    val railBottomPx = with(density) { com.sole.cinevault.lumenBottomInsetFor(containerSize.height.toDp()).toPx() }
    val topMarginPx = with(density) { 12.dp.toPx() }
    val measured = windowSize != IntSize.Zero
    val anchored = !userMoved && measured
    // The top the window settled at while anchored; cleared by a drag, a reset or a new container.
    var lockedTop by remember(containerSize) { mutableStateOf<Float?>(null) }
    val effective = if (anchored) {
        anchoredWindowOffset(
            containerWidth = containerSize.width.toFloat(), containerHeight = containerSize.height.toFloat(),
            windowWidth = windowSize.width.toFloat(), windowHeight = windowSize.height.toFloat(),
            railEndPx = railEndPx, railBottomPx = railBottomPx, topMarginPx = topMarginPx,
            lockedTop = if (keepTopWhileResizing) lockedTop else null,
        )
    } else {
        offset
    }
    if (keepTopWhileResizing) {
        LaunchedEffect(anchored, effective.y) {
            if (!anchored) lockedTop = null
            else {
                val top = lockedTop
                // Only ever moves up (a taller tab needed room); a shorter tab never drops it back.
                if (top == null || effective.y < top) {
                    lockedTop = effective.y
                    com.sole.cinevault.glasses.GlassesTrace.event(
                        "studio window anchored top=${effective.y.toInt()} height=${windowSize.height} first=${top == null}")
                }
            }
        }
    }

    // Fall back to the rail when the window is no longer fully on screen (rotation, split-screen,
    // a taller window opened after a drag): it slides home instead of hiding behind an edge.
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(containerSize, windowSize) {
        if (userMoved && measured) {
            val off = offset
            val outside = off.x < 0f || off.y < 0f ||
                off.x + windowSize.width > containerSize.width ||
                off.y + windowSize.height > containerSize.height
            if (outside) { slidingHome = true; userMoved = false }
        }
    }
    val stereo = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
        com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY &&
        com.sole.cinevault.glasses.display.GlassesDisplay3d.active
    // The first placement after measuring is a jump, not a slide: animating it made every window
    // glide in from its provisional spot near the lower left (b8 Subtitle Master).
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(measured) { if (measured) settled = true }
    LaunchedEffect(slidingHome) { if (slidingHome) { kotlinx.coroutines.delay(300); slidingHome = false } }
    // A move caused by the content changing size is a jump, never a replayed slide.
    var slidingHome by remember { mutableStateOf(false) }
    val instant = stereo || dragging || !settled || (keepTopWhileResizing && anchored && !slidingHome)
    val shownX by animateFloatAsState(
        targetValue = effective.x,
        animationSpec = if (instant) snap() else tween(250),
        label = "windowSnapX",
    )
    val shownY by animateFloatAsState(
        targetValue = effective.y,
        animationSpec = if (instant) snap() else tween(250),
        label = "windowSnapY",
    )

    val dragModifier = Modifier
        .pointerInput(Unit) {
            // Double-tap the header to send the window back to the rail.
            detectTapGestures(onDoubleTap = { slidingHome = true; userMoved = false })
        }
        .pointerInput(containerSize, windowSize, anchored) {
        detectDragGestures(
            onDragStart = { dragging = true },
            onDragEnd = { dragging = false },
            onDragCancel = { dragging = false },
        ) { change, dragAmount ->
            change.consume()
            val maxX = (containerSize.width - windowSize.width).coerceAtLeast(0).toFloat()
            val maxY = (containerSize.height - windowSize.height).coerceAtLeast(0).toFloat()
            val base = if (anchored) effective else offset
            userMoved = true
            offset = Offset(
                x = (base.x + dragAmount.x).coerceIn(0f, maxX),
                y = (base.y + dragAmount.y).coerceIn(0f, maxY)
            )
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { windowSize = it.size }
            // Stay invisible for the one frame before the window has been measured, so an
            // anchored window never flashes at the wrong spot.
            .graphicsLayer(alpha = if (!measured) 0f else 1f)
            .offset {
                if (stereo || !settled) IntOffset(effective.x.roundToInt(), effective.y.roundToInt())
                else IntOffset(shownX.roundToInt(), shownY.roundToInt())
            }
    ) {
        content(dragModifier)
    }
}

/**
 * Where an anchored studio window sits: right edge against the rail, bottom above the seek bar.
 * With [lockedTop] (the top it first settled at) the top stays put when the content grows or
 * shrinks, and moves up only as far as needed to stay above the bottom inset.
 */
internal fun anchoredWindowOffset(
    containerWidth: Float, containerHeight: Float, windowWidth: Float, windowHeight: Float,
    railEndPx: Float, railBottomPx: Float, topMarginPx: Float, lockedTop: Float?,
): Offset {
    val x = (containerWidth - windowWidth - railEndPx).coerceAtLeast(0f)
    val lowest = containerHeight - windowHeight - railBottomPx
    val y = (lockedTop?.let { minOf(it, lowest) } ?: lowest).coerceAtLeast(topMarginPx)
    return Offset(x, y)
}

