package com.sole.cinevault.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.rememberCycle
import com.sole.cinevault.rememberLoop
import com.sole.cinevault.rememberMotionEnabled
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

private val MapGold = Color(0xFFFFC24D)
private val MapSky = Color(0xFF6FC3FF)
private val MapMint = Color(0xFF7CE0C3)
private val MapViolet = Color(0xFFC792FF)
private val MapCoral = Color(0xFFFF9F6E)

/** One place on the map: a device seen now, or a source saved earlier. */
internal class MapNode(
    val name: String, val detail: String, val icon: ImageVector, val accent: Color,
    val live: Boolean, val connected: Boolean = false, val enabled: Boolean = true, val onClick: () -> Unit,
)

internal const val MAP_SLOTS = 8

/**
 * Centres for up to eight places around the middle, as shares of the map. They follow a three by three
 * grid without its centre, so names can never run into each other or off the edge, on any screen.
 */
internal fun mapSlots(count: Int): List<Pair<Float, Float>> {
    val order = listOf(0 to 0, 2 to 2, 2 to 0, 0 to 2, 1 to 0, 1 to 2, 0 to 1, 2 to 1)
    val third = 1f / 3f
    return order.take(count.coerceIn(0, MAP_SLOTS)).map { (col, row) -> Pair(third * (col + 0.5f), third * (row + 0.5f)) }
}

internal fun deviceIcon(kind: NetworkDiscoveryKind): ImageVector = when (kind) {
    NetworkDiscoveryKind.CINEVAULT -> Icons.Rounded.Smartphone
    NetworkDiscoveryKind.DLNA -> Icons.Rounded.LiveTv
    NetworkDiscoveryKind.JELLYFIN, NetworkDiscoveryKind.EMBY -> Icons.Rounded.Dns
    NetworkDiscoveryKind.SMB, NetworkDiscoveryKind.WEBDAV -> Icons.Rounded.Storage
    NetworkDiscoveryKind.UNKNOWN -> Icons.Rounded.Wifi
}

internal fun deviceAccent(kind: NetworkDiscoveryKind): Color = when (kind) {
    NetworkDiscoveryKind.CINEVAULT -> MapMint
    NetworkDiscoveryKind.DLNA -> MapCoral
    NetworkDiscoveryKind.JELLYFIN, NetworkDiscoveryKind.EMBY -> MapViolet
    NetworkDiscoveryKind.SMB, NetworkDiscoveryKind.WEBDAV -> MapGold
    NetworkDiscoveryKind.UNKNOWN -> MapSky
}

/** This device in the middle, everything it can reach around it. Tap the middle to look, tap a place to open it. */
@Composable
internal fun NetworkMap(nodes: List<MapNode>, looking: Boolean, sharing: Boolean, onFind: () -> Unit, modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val sweep by rememberCycle(motion && looking, 1800)
    val flow by rememberCycle(motion, 2600)
    val shown = nodes.take(MAP_SLOTS)
    val slots = mapSlots(shown.size)
    BoxWithConstraints(modifier.fillMaxWidth().height(400.dp)) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val radius = minOf(size.width, size.height) / 2 - 4.dp.toPx()
            for (k in 1..3) drawCircle(MapSky.copy(alpha = 0.16f), radius * k / 3f, c, style = Stroke(1.dp.toPx()))
            if (looking || sharing) for (k in 0 until 3) {
                val p = (flow + k / 3f) % 1f
                drawCircle((if (looking) MapSky else MapMint).copy(alpha = (1f - p) * 0.45f), radius * p, c, style = Stroke(2.dp.toPx()))
            }
            if (looking) rotate(sweep * 360f, c) {
                drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.78f to Color.Transparent, 1f to MapSky.copy(alpha = 0.5f), center = c), radius, c)
            }
            shown.forEachIndexed { i, node ->
                val at = Offset(size.width * slots[i].first, size.height * slots[i].second)
                drawLine(node.accent.copy(alpha = if (node.connected) 1f else 0.55f), c, at, (if (node.connected) 3.5f else 1.6f).dp.toPx(),
                    pathEffect = if (node.live) null else PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx())))
                if (motion && node.live) {
                    val t = (flow + i * 0.17f) % 1f
                    drawCircle(Color.White, (if (node.connected) 4f else 2.8f).dp.toPx(), Offset(at.x + (c.x - at.x) * t, at.y + (c.y - at.y) * t))
                }
            }
        }
        shown.forEachIndexed { i, node ->
            val cellW = minOf(w / 3, 150.dp)
            Box(Modifier.offset(x = w * slots[i].first - cellW / 2, y = h * slots[i].second - 52.dp).width(cellW).height(104.dp), contentAlignment = Alignment.Center) {
                MapPlace(node, i, motion)
            }
        }
        Surface(
            onClick = onFind, enabled = !looking, shape = CircleShape, color = Color(0xFF10202C), contentColor = TextBright,
            border = BorderStroke(2.dp, MapSky), modifier = Modifier.align(Alignment.Center).size(104.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(if (looking) Icons.Rounded.Radar else Icons.Rounded.WifiTethering, null, tint = MapSky, modifier = Modifier.size(32.dp))
                Text(if (looking) "Looking…" else "Find devices", fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MapPlace(node: MapNode, index: Int, motion: Boolean) {
    val float by rememberLoop(motion, -3f, 3f, 1900 + index * 140)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        Modifier.graphicsLayer { translationY = float.dp.toPx() }.clip(RoundedCornerShape(16.dp))
            .then(if (focused) Modifier.border(2.dp, Color.White, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(interaction, indication = null, enabled = node.enabled, role = Role.Button, onClick = node.onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${node.name}, ${node.detail}" }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(50.dp).clip(CircleShape).background(if (node.connected) node.accent else Color(0xFF161A24))
            .border(2.dp, node.accent.copy(alpha = if (node.live) 1f else 0.5f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(node.icon, null, tint = if (node.connected) Color(0xFF14100A) else node.accent, modifier = Modifier.size(28.dp))
        }
        Text(node.name, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(node.detail, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The four things people come here to do. */
@Composable
internal fun NetworkActions(wide: Boolean, sharing: Boolean, onScan: () -> Unit, onShare: () -> Unit, onLink: () -> Unit, adding: Boolean, onAdd: () -> Unit) {
    val actions = listOf<@Composable (Modifier) -> Unit>(
        { NetworkAction(Icons.Rounded.QrCodeScanner, "Scan a code", "Join another CineVault", MapMint, false, it, onScan) },
        { NetworkAction(Icons.Rounded.Share, "Share my library", if (sharing) "On now" else "You choose what, you approve who", MapSky, sharing, it, onShare) },
        { NetworkAction(Icons.Rounded.AddLink, "Play a link", "Paste a web address", MapViolet, false, it, onLink) },
        { NetworkAction(Icons.Rounded.Add, "Add by hand", "Share, server or playlist", MapGold, adding, it, onAdd) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        actions.chunked(if (wide) 4 else 2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { it(Modifier.weight(1f)) } }
        }
    }
}

@Composable
private fun NetworkAction(icon: ImageVector, title: String, detail: String, accent: Color, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 112.dp), shape = RoundedCornerShape(18.dp), contentColor = TextBright,
        color = accent.copy(alpha = if (on) 0.30f else 0.11f), border = BorderStroke(if (on) 2.dp else 1.2.dp, accent.copy(alpha = if (on) 1f else 0.55f))) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(30.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text(detail, color = TextMuted, fontSize = 12.sp, lineHeight = 15.sp)
        }
    }
}
