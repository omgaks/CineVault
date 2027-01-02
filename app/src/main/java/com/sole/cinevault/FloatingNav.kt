package com.sole.cinevault

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.TextBright
import kotlin.math.roundToInt

/**
 * Where the floating buttons are, as a share of the free space (0 = left or top edge, 1 = right or
 * bottom edge). Shares instead of pixels means a rotation, a resize or the second button appearing can
 * never leave a button off the screen.
 */
internal data class FloatSpot(val x: Float, val y: Float) {
    fun coerced() = FloatSpot(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

internal object FloatingNavMath {
    /** Top-left corner for a stack of [stackW] by [stackH] inside an area, always fully inside it. */
    fun corner(spot: FloatSpot, areaW: Float, areaH: Float, stackW: Float, stackH: Float, margin: Float): Pair<Float, Float> {
        val s = spot.coerced()
        val freeW = (areaW - stackW - 2 * margin).coerceAtLeast(0f)
        val freeH = (areaH - stackH - 2 * margin).coerceAtLeast(0f)
        return Pair(
            (margin + freeW * s.x).coerceIn(0f, (areaW - stackW).coerceAtLeast(0f)),
            (margin + freeH * s.y).coerceIn(0f, (areaH - stackH).coerceAtLeast(0f)),
        )
    }

    /** The spot after a drag of ([dx], [dy]) pixels. */
    fun dragged(spot: FloatSpot, dx: Float, dy: Float, areaW: Float, areaH: Float, stackW: Float, stackH: Float, margin: Float): FloatSpot {
        val freeW = (areaW - stackW - 2 * margin).coerceAtLeast(1f)
        val freeH = (areaH - stackH - 2 * margin).coerceAtLeast(1f)
        return FloatSpot(spot.x + dx / freeW, spot.y + dy / freeH).coerced()
    }
}

/** Shared so the library tools can open on the side the buttons are not. */
internal object FloatingNavState {
    var spot by mutableStateOf<FloatSpot?>(null)
}

/** What the blue button opens; only the Library shows it. */
internal object LibraryToolsUi {
    var open by mutableStateOf(false)
    /** A filter is on, so the button carries a dot. */
    var filtered by mutableStateOf(false)
}

private fun navPrefs(context: Context) = context.getSharedPreferences("cinevault_floating_nav", Context.MODE_PRIVATE)

private class NavPlace(val label: String, val icon: ImageVector, val tab: Int)

private val NavPlaces = listOf(
    NavPlace("Home", Icons.Rounded.Home, 0),
    NavPlace("Library", Icons.Rounded.VideoLibrary, 1),
    NavPlace("Settings", Icons.Rounded.Settings, 3),
)

private val NavGold = Color(0xFFFFC24D)
private val NavBlue = Color(0xFF6FC3FF)
private const val BUTTON = 58
private const val GAP = 12

/**
 * One gold button for going places, movable anywhere. In the Library a blue one for the library
 * tools sits on top of it and the two move as a pair.
 */
@Composable
internal fun FloatingNav(selectedTab: Int, inLibrary: Boolean, onTabSelected: (Int) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val motion = rememberMotionEnabled()
    val prefs = remember(context) { navPrefs(context) }
    val spot = FloatingNavState.spot ?: FloatSpot(prefs.getFloat("x", 1f), prefs.getFloat("y", 0.94f)).coerced()
    LaunchedEffect(Unit) { if (FloatingNavState.spot == null) FloatingNavState.spot = spot }
    val latestSpot by rememberUpdatedState(spot)
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(inLibrary) { if (!inLibrary) LibraryToolsUi.open = false }
    androidx.activity.compose.BackHandler(enabled = open) { open = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val areaW = constraints.maxWidth.toFloat()
        val areaH = constraints.maxHeight.toFloat()
        val buttonPx = with(density) { BUTTON.dp.toPx() }
        val gapPx = with(density) { GAP.dp.toPx() }
        val margin = with(density) { 14.dp.toPx() }
        val stackH = if (inLibrary) buttonPx * 2 + gapPx else buttonPx
        val (x, y) = FloatingNavMath.corner(spot, areaW, areaH, buttonPx, stackH, margin)

        // A tap beside the open menu only closes it; it never reaches the film underneath.
        if (open) Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close menu") { open = false },
        )

        val latest by rememberUpdatedState(Offset(areaW, areaH))
        val stack by rememberUpdatedState(stackH)
        val drag = Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { open = false },
                onDragEnd = { prefs.edit().putFloat("x", latestSpot.x).putFloat("y", latestSpot.y).apply() },
            ) { change, by ->
                change.consume()
                FloatingNavState.spot = FloatingNavMath.dragged(FloatingNavState.spot ?: latestSpot, by.x, by.y, latest.x, latest.y, buttonPx, stack, margin)
            }
        }

        Column(
            Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.then(drag),
            verticalArrangement = Arrangement.spacedBy(GAP.dp),
        ) {
            if (inLibrary) RoundNav(
                Icons.Rounded.Tune, if (LibraryToolsUi.open) "Close library tools" else "Library tools", NavBlue,
                lit = LibraryToolsUi.open, dot = LibraryToolsUi.filtered, motion = motion,
            ) {
                open = false
                LibraryToolsUi.open = !LibraryToolsUi.open
            }
            val here = NavPlaces.firstOrNull { it.tab == selectedTab } ?: NavPlaces.first()
            RoundNav(
                if (open) Icons.Rounded.Close else here.icon, if (open) "Close menu" else "Menu, now in ${here.label}", NavGold,
                lit = open, dot = false, motion = motion,
            ) {
                LibraryToolsUi.open = false
                open = !open
            }
        }

        // The three places open toward the side with more room and stay inside the screen.
        if (open) {
            val itemH = with(density) { 54.dp.toPx() } + with(density) { 8.dp.toPx() }
            val menuH = itemH * NavPlaces.size
            val menuW = with(density) { 168.dp.toPx() }
            val toLeft = x + buttonPx / 2 > areaW / 2
            val menuX = (if (toLeft) x - menuW - gapPx else x + buttonPx + gapPx).coerceIn(0f, (areaW - menuW).coerceAtLeast(0f))
            val menuY = (y + stackH - menuH).coerceIn(margin.coerceAtMost((areaH - menuH).coerceAtLeast(0f)), (areaH - menuH - margin).coerceAtLeast(0f).coerceAtLeast(margin.coerceAtMost((areaH - menuH).coerceAtLeast(0f))))
            Column(
                Modifier.offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NavPlaces.forEachIndexed { index, place ->
                    NavItem(place, place.tab == selectedTab, toLeft, (NavPlaces.size - 1 - index) * 45L, motion) {
                        open = false
                        LibraryToolsUi.open = false
                        onTabSelected(place.tab)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundNav(icon: ImageVector, label: String, accent: Color, lit: Boolean, dot: Boolean, motion: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val turn by animateFloatAsState(if (lit) 90f else 0f, if (motion) spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow) else tween(0), label = "navTurn")
    Box(
        Modifier.size(BUTTON.dp)
            .shadow(14.dp, CircleShape, ambientColor = accent, spotColor = accent)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(accent, accent.copy(red = accent.red * 0.72f, green = accent.green * 0.66f, blue = accent.blue * 0.6f))))
            .border(if (focused) 3.dp else 1.5.dp, if (focused) Color.White else Color.White.copy(alpha = 0.5f), CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label; if (dot) stateDescription = "A filter is on" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color(0xFF14100A), modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = if (icon == Icons.Rounded.Close) 90f - turn else turn })
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(11.dp).background(Color(0xFFFF5D5D), CircleShape).border(1.5.dp, Color.White, CircleShape))
    }
}

@Composable
private fun NavItem(place: NavPlace, here: Boolean, fromRight: Boolean, delayMs: Long, motion: Boolean, onClick: () -> Unit) {
    val p = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) {
            kotlinx.coroutines.delay(delayMs)
            p.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium))
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        Modifier.size(width = 168.dp, height = 54.dp)
            .graphicsLayer {
                alpha = p.value.coerceIn(0f, 1f)
                translationX = (if (fromRight) 40f else -40f) * density * (1f - p.value)
            }
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(if (here) NavGold else Color(0xF01A1D28))
            .border(if (focused) 3.dp else 1.2.dp, if (focused) Color.White else NavGold.copy(alpha = 0.7f), CircleShape)
            .clickable(interaction, indication = null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ink = if (here) Color(0xFF14100A) else TextBright
        Icon(place.icon, null, tint = if (here) ink else NavGold, modifier = Modifier.size(24.dp))
        Text(place.label, color = ink, fontSize = CineType.Body, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
