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

/**
 * B12-14 Platinum Command A2 (owner-approved, right-handed): status header on top, a compact left
 * rail of six pills, and the rest of the tablet left as one uninterrupted Halo pad. Panels open
 * inward from the rail, one at a time. Every b11 control keeps its handler; see the inventory in
 * DECEMBER_ROADMAP (B12-14). Siblings of the Halo input layer: only real controls hit-test.
 */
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
    var manual by remember(movie) { mutableStateOf(false) }
    val phone = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CinemaVoidHeader(session?.display?.isConnected == true, wide, Modifier.fillMaxWidth())
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // The rail: width fitted to its labels, not a fixed share of the screen.
                Column(Modifier.width(IntrinsicSize.Max).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val fit = when (view.fit) {
                        ScreenFit.AUTO -> "Fit"; ScreenFit.FILL -> "Fill"
                        ScreenFit.ORIGINAL -> "Original"; ScreenFit.STRETCH -> "Stretch"
                    }
                    val sizeStatus = if (movie && transformable) "$fit · ${(view.transform.scale * 100).toInt()}%"
                        else "Glasses ${(GlassesScreenSize.scale * 100).toInt()}%"
                    RailPill("Screen Size", Icons.Outlined.AspectRatio, RailAmber, zoom, sizeStatus) {
                        manual = false; onZoom()
                    }
                    RailPill("3D Layout", Icons.Outlined.ViewInAr, RailViolet, stereo,
                        if (movie) com.sole.cinevault.glasses.stereo.StereoModePrefs.packing.label
                        else if (GlassesDisplay3d.active) "Glasses 3D" else "Glasses 2D") { manual = false; onStereo() }
                    if (!ParentalPolicy.isKids) {
                        val recording = GlassesCapture.active != null || GlassesCapture.tracing
                        RailPill("Capture Studio", Icons.Outlined.CameraAlt, if (recording) RailRec else RailCyan,
                            recording, if (recording) GlassesCapture.indicator else null) { session?.openCapture() }
                        RailPill("Test Lab", Icons.Outlined.Science, RailCyan, false, null) { session?.openCapture(lab = true) }
                    }
                    RailPill("Keyboard", Icons.Outlined.Keyboard, RailMint, false, null) { GlassesKeyboardState.toggleManual() }
                    RailPill(if (phone) "Use Phone" else "Use Tablet", if (phone) Icons.Outlined.PhoneAndroid else Icons.Outlined.Tablet,
                        RailCopper, false, null, onTablet)
                    RailPill("Guide", Icons.Outlined.Info, RailPlatinum, manual, null) {
                        if (zoom) onZoom()
                        if (stereo) onStereo()
                        manual = !manual
                    }
                }
                // One panel at a time, opening inward from the rail; the rest stays Halo pad.
                if (zoom || stereo) FlowRow(
                    Modifier.widthIn(max = 520.dp).platinum().padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = options
                ) else if (manual) Box(Modifier.widthIn(max = 520.dp).platinum().padding(12.dp)
                    .verticalScroll(rememberScrollState())) {
                    CinemaVoidGuide(rows = if (movie) PLAYER_GUIDE_ROWS else APP_GUIDE_ROWS, autoHideMs = null)
                }
            }
        }
    }
}

// Approved A2 accents: soft outlines, never bright fills.
private val RailAmber = Color(0xffe0a64a)
private val RailViolet = Color(0xffa58bff)
private val RailCyan = Color(0xff63d2e6)
private val RailRec = Color(0xffff6b6b)
private val RailMint = Color(0xff72e0b4)
private val RailCopper = Color(0xffd08b5b)
private val RailPlatinum = Color(0xffd9d9de)

@Composable
private fun RailPill(label: String, image: ImageVector, accent: Color, lit: Boolean, status: String?, action: () -> Unit) {
    val edge = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().clip(edge)
        .background(Brush.verticalGradient(listOf(if (lit) Color(0xff3a3a3e) else Color(0xff232326), Color(0xff0c0c0d))))
        .border(1.dp, accent.copy(alpha = if (lit) .95f else .55f), edge)
        .semantics { selected = lit; if (status != null) stateDescription = status }
        .clickable(role = Role.Button, onClick = action)
        .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(image, null, Modifier.size(22.dp), accent)
        Column {
            Text(label, color = Color.White, fontSize = 15.sp, maxLines = 1)
            if (status != null) Text(status, color = accent, fontSize = 12.sp, maxLines = 1)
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
