package com.sole.cinevault.glasses

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.glasses.capture.GlassesCapture
import com.sole.cinevault.glasses.display.*
import com.sole.cinevault.glasses.keyboard.GlassesKeyboardState
import com.sole.cinevault.profiles.ParentalPolicy
import kotlinx.coroutines.delay

private fun Modifier.platinum(lit: Boolean = false): Modifier {
    val edge = RoundedCornerShape(30.dp)
    return clip(edge).background(Brush.verticalGradient(listOf(
        if (lit) Color(0xff727274) else Color(0xff303032), Color(0xff09090a), Color(0xff212123)
    ))).border(1.dp, Brush.verticalGradient(listOf(Color.LightGray, Color.DarkGray, Color.Gray)), edge)
}

@Composable
private fun Key(label: String, image: ImageVector, lit: Boolean = false, action: () -> Unit) {
    Row(Modifier.platinum(lit).semantics {
        if (label == "In" || label == "Out") contentDescription = "Zoom $label"
        if (label in listOf("Fit", "Fill", "Original", "3D", "Zoom", "Swap Eyes")) selected = lit
    }.clickable(role = Role.Button, onClick = action)
        .sizeIn(minHeight = 56.dp, minWidth = 56.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(image, null, Modifier.size(26.dp), Color.White)
        Text(label, color = Color.White, fontSize = 17.sp)
    }
}

// Siblings of the Halo input layer. Only the actual controls participate in hit testing.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlatinumPad(
    movie: Boolean, transformable: Boolean, onTablet: () -> Unit,
    zoom: Boolean, stereo: Boolean, onZoom: () -> Unit, onStereo: () -> Unit,
    options: @Composable FlowRowScope.() -> Unit,
) {
    val context = LocalContext.current
    val session = LocalAppGlassesSession.current
    val view = ExternalViewportSessionState
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    var guide by remember(movie) { mutableStateOf(true) }
    var manual by remember(movie) { mutableStateOf(false) }
    LaunchedEffect(guide, movie, manual) { if (guide && movie && !manual) { delay(12000); guide = false } }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
        val wide = maxWidth >= 800.dp * fontScale && maxHeight >= 540.dp * fontScale
        val expanded = zoom || stereo
        if (guide && !manual && !expanded && wide) Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * .08f
            val ink = Color.White.copy(.68f)
            for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = center.x + sx * size.width * .33f
                val y = center.y + sy * size.height * .25f + size.height * .035f
                val arm = 28.dp.toPx()
                val corner = Path().apply {
                    moveTo(x - sx * arm, y)
                    cubicTo(x, y, x, y, x, y - sy * arm)
                }
                drawPath(corner, ink, style = Stroke(1.dp.toPx()))
            }
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(.22f), Color.Transparent), center, r), r)
            drawCircle(Color.White.copy(.08f), r * 3, style = Stroke(1f))
            drawCircle(Color.LightGray, r, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 6.dp.toPx())
            repeat(18) { i ->
                val path = Path().apply {
                    moveTo(0f, size.height * (.79f + i * .009f))
                    cubicTo(size.width * .22f, size.height * 1.1f, size.width * .76f,
                        size.height * 1.05f, size.width, size.height * (.91f - i * .01f))
                }
                drawPath(path, Color.White.copy(.13f), style = Stroke(1f))
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (wide) Box(Modifier.fillMaxWidth()) {
                Text("▷  CineVault    │    C i n e m a   V o i d", Modifier.align(Alignment.CenterStart),
                    color = Color.White, fontSize = 17.sp)
                PadBattery(Modifier.align(Alignment.CenterEnd))
                Text("Glasses Connected  ●", Modifier.align(Alignment.Center).platinum().padding(12.dp, 6.dp),
                    color = Color.White, fontSize = 16.sp)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(if (wide) 22.dp else 6.dp)) {
                Key("Use Tablet", Icons.Outlined.Tablet, true, onTablet)
                if (movie && ExternalPlayerHudState.swapAvailable) {
                    val prefs = com.sole.cinevault.glasses.stereo.StereoModePrefs
                    Key("Swap Eyes", Icons.Outlined.SwapHoriz, prefs.swapEyesSelected) {
                        if (ExternalPlayerHudState.swapAvailable) prefs.setSwapEyes(context, !prefs.swapEyesSelected)
                    }
                }
                Key("Zoom", Icons.Outlined.ZoomIn, zoom, onZoom)
                Key("Keyboard", Icons.Outlined.Keyboard) { GlassesKeyboardState.toggleManual() }
                Key("Audio Output", Icons.Outlined.VolumeUp) { session?.openOutput() }
                Key("3D", Icons.Outlined.ViewInAr, stereo, onStereo)
            }
            if (expanded) FlowRow(
                Modifier.fillMaxWidth().weight(1f, fill = false).padding(bottom = 68.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = options
            )
        }
        if (wide && !expanded && (transformable || !movie)) {
            val scale = if (movie) view.transform.scale else GlassesScreenSize.scale
            Column(Modifier.align(Alignment.CenterStart).platinum().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Zoom", color = Color.White)
                Key("In", Icons.Outlined.Add) {
                    if (movie) view.size(scale + .05f) else GlassesScreenSize.bigger(context)
                }
                if (this@BoxWithConstraints.maxHeight >= 640.dp * fontScale) ZoomRail(scale, movie) {
                    if (movie) view.size(it) else GlassesScreenSize.set(context, it)
                }
                Text("${(scale * 100).toInt()}%", Modifier.padding(8.dp), color = Color.White)
                Key("Out", Icons.Outlined.Remove) {
                    if (movie) view.size(scale - .05f) else GlassesScreenSize.smaller(context)
                }
            }
            if (movie) Column(Modifier.align(Alignment.CenterEnd).platinum().padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Screen", color = Color.White)
                Key("Fit", Icons.Outlined.FitScreen, view.fit == ScreenFit.AUTO) { view.reset() }
                Key("Fill", Icons.Outlined.CropFree, view.fit == ScreenFit.FILL) {
                    view.select(ScreenFit.FILL, GlassesDisplay3d.active)
                }
                Key("Original", Icons.Outlined.AspectRatio, view.fit == ScreenFit.ORIGINAL) { view.select(ScreenFit.ORIGINAL, GlassesDisplay3d.active) }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (!ParentalPolicy.isKids) Key(GlassesCapture.indicator, Icons.Outlined.CameraAlt) { session?.openCapture() }
            if (guide && !manual && !expanded && wide) {
                Row(Modifier.weight(1f, false).platinum().padding(14.dp, 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Hint(Icons.Outlined.TouchApp, "One finger", "Move pointer")
                    Hint(Icons.Outlined.PanTool, "Two fingers", "Back")
                    if (transformable) Hint(Icons.Outlined.ZoomIn, "Pinch", "Zoom")
                    Hint(Icons.Outlined.BackHand, "Five fingers", "Use tablet")
                }
            }
            Key("Guide", Icons.Outlined.Info, manual) {
                if (zoom) onZoom()
                if (stereo) onStereo()
                manual = !manual
                guide = manual
            }
        }
        if (guide && !expanded && manual) Box(Modifier.align(Alignment.Center).heightIn(max = maxHeight * .45f)
            .verticalScroll(rememberScrollState()).platinum().padding(12.dp)) {
            CinemaVoidGuide(rows = if (movie) PLAYER_GUIDE_ROWS else APP_GUIDE_ROWS, autoHideMs = null)
        }
    }
}

internal fun railScale(fractionFromTop: Float, movie: Boolean): Float {
    val t = 1f - fractionFromTop.coerceIn(0f, 1f)
    return if (movie) .5f + 1.5f * t else GlassesScreenSizePolicy.snap(.75f + .25f * t)
}

@Composable
private fun ZoomRail(scale: Float, movie: Boolean, change: (Float) -> Unit) {
    val apply by rememberUpdatedState(change)
    val range = if (movie) .5f..2f else .75f..1f
    val current = scale.coerceIn(range)
    Canvas(Modifier.size(56.dp, 106.dp).semantics {
        contentDescription = "Zoom"
        progressBarRangeInfo = ProgressBarRangeInfo(current, range)
        setProgress { apply(it.coerceIn(range)); true }
    }.pointerInput(movie) {
        detectVerticalDragGestures { event, _ ->
            event.consume()
            apply(railScale(event.position.y / size.height.coerceAtLeast(1), movie))
        }
    }) {
        drawLine(Color.Gray, Offset(center.x, 0f), Offset(center.x, size.height), 4.dp.toPx())
        val fraction = (range.endInclusive - current) / (range.endInclusive - range.start)
        drawCircle(Brush.linearGradient(listOf(Color.White, Color.Gray, Color.White)), 10.dp.toPx(),
            Offset(center.x, size.height * fraction))
    }
}

@Composable
private fun Hint(icon: ImageVector, title: String, action: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(25.dp), tint = Color.LightGray)
        Column(Modifier.padding(start = 6.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(action, color = Color.LightGray, fontSize = 13.sp)
        }
    }
}

@Composable
private fun PadBattery(modifier: Modifier) {
    val context = LocalContext.current
    val session = LocalAppGlassesSession.current
    val level by produceState(-1, context) {
        val manager = context.getSystemService(android.os.BatteryManager::class.java) ?: return@produceState
        while (true) {
            value = manager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            delay(60_000)
        }
    }
    if (level in 0..100) Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("$level%", color = Color.White, fontSize = 16.sp)
        Canvas(Modifier.padding(start = 6.dp).size(28.dp, 14.dp)) {
            drawRect(Color.White, style = Stroke(1.dp.toPx()))
            drawRect(Color.White, size = size.copy(width = size.width * level / 100f))
        }
    }
}
