package com.sole.cinevault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.glasses.stereo.StereoEvidence
import com.sole.cinevault.glasses.stereo.StereoEvidenceKind
import com.sole.cinevault.glasses.stereo.StereoPlaybackMode

/** The roll-down pill groups of the player. Only one is open at a time. */
internal enum class PlayerRail { PLAYBACK, STUDIOS, GLASSES }

/**
 * Which group is rolled down. Empty space closes one layer at a time: first a window, then the
 * group, and only then the controls, so a tap never does two things at once.
 */
internal object PlayerRailState {
    var open by mutableStateOf<PlayerRail?>(null)
        private set

    /** The four screen sizes shown above the transport bar. */
    var sizes by mutableStateOf(false)

    val anyOpen: Boolean get() = open != null || sizes

    fun toggle(rail: PlayerRail) {
        sizes = false
        open = if (open == rail) null else rail
    }

    /** True when a group or the size row was open and this call closed it. */
    fun close(): Boolean {
        val wasOpen = anyOpen
        open = null
        sizes = false
        return wasOpen
    }
}

/** What one tap on the empty film area does. */
internal enum class EmptyTap { CLOSE_WINDOW, CLOSE_RAIL, HIDE_CONTROLS, SHOW_CONTROLS }

internal fun emptyTap(windowOpen: Boolean, railOpen: Boolean, controlsShown: Boolean): EmptyTap = when {
    windowOpen -> EmptyTap.CLOSE_WINDOW
    controlsShown && railOpen -> EmptyTap.CLOSE_RAIL
    controlsShown -> EmptyTap.HIDE_CONTROLS
    else -> EmptyTap.SHOW_CONTROLS
}

/** StereoVision has a pill only for a film known, marked or chosen as 3D, never for ordinary 2D. */
internal fun showsStereoPill(evidence: StereoEvidence?): Boolean = when (evidence?.kind) {
    null, StereoEvidenceKind.ORDINARY_2D -> false
    StereoEvidenceKind.CONFIRMED -> evidence.suggested != StereoPlaybackMode.NORMAL_2D
    else -> true
}

/** The closed Playback pill still says what was changed: speed first, then the sleep timer. */
internal fun playbackBadge(speed: Float, sleepMinutesLeft: Int): String? = when {
    speed != 1f -> speedText(speed) + "×"
    sleepMinutesLeft > 0 -> "${sleepMinutesLeft}m"
    else -> null
}

internal fun speedText(speed: Float): String =
    if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0').trimEnd('.')

/**
 * One closed pill that rolls its own pills down when tapped. The pills inside keep their handlers;
 * this only owns showing them.
 */
@Composable
internal fun PillGroup(
    rail: PlayerRail,
    label: String,
    icon: ImageVector,
    accent: Color,
    width: Dp,
    itemsMaxHeight: Dp,
    compact: Boolean,
    modifier: Modifier = Modifier,
    badge: String? = null,
    iconOnly: Boolean = false,
    itemsWidth: Dp = width,
    iconContent: (@Composable () -> Unit)? = null,
    items: List<@Composable () -> Unit>,
) {
    val motion = rememberMotionEnabled()
    val open = PlayerRailState.open == rail
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(if (motion) 300 else 0), label = "railChevron")
    Column(modifier) {
        NeonPill(
            icon = icon,
            label = if (iconOnly) "" else label,
            accent = accent,
            contentDescription = label,
            compact = compact,
            highlighted = open,
            modifier = Modifier.width(width).semantics { stateDescription = if (open) "Open" else "Closed" },
            iconContent = iconContent,
            trailing = if (iconOnly) null else ({
                if (badge != null && !open) Text(badge, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Icon(
                    Icons.Rounded.KeyboardArrowDown, null, tint = accent,
                    modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn },
                )
            }),
            onClick = { PlayerRailState.toggle(rail) },
        )
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(60)),
            exit = if (motion) fadeOut(tween(140)) + shrinkVertically(tween(180)) else fadeOut(tween(80)),
        ) {
            Column(
                Modifier.width(itemsWidth).heightIn(max = itemsMaxHeight).verticalScroll(rememberScrollState())
                    .padding(top = PlayerPillMetrics.gap(compact), bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(PlayerPillMetrics.gap(compact)),
            ) {
                items.forEachIndexed { index, item -> RollItem(index, motion, item) }
            }
        }
    }
}

/** Swings one pill down from its top edge, a little after the one above it. */
@Composable
private fun RollItem(index: Int, motion: Boolean, content: @Composable () -> Unit) {
    val roll = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) {
            kotlinx.coroutines.delay(index * 45L)
            roll.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            val p = roll.value
            transformOrigin = TransformOrigin(0.5f, 0f)
            rotationX = -90f * (1f - p)
            translationY = -24.dp.toPx() * (1f - p)
            alpha = p.coerceIn(0f, 1f)
            cameraDistance = 10f * density
        },
    ) { content() }
}

/**
 * The "glasses are connected" sign: a small robot that pops up, puts its glasses on, then only
 * blinks now and then. The lenses are coloured while the glasses are in 3D.
 */
@Composable
internal fun GlassesRobot(stereo: Boolean, modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val arrive = remember { Animatable(if (motion) 0f else 1f) }
    val wear = remember { Animatable(if (motion) 0f else 1f) }
    val lids = remember { Animatable(1f) }
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        arrive.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
        wear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
        while (true) {
            kotlinx.coroutines.delay(6500)
            lids.animateTo(0.08f, tween(90))
            lids.animateTo(1f, tween(120))
        }
    }
    Canvas(modifier) {
        val unit = size.minDimension / 40f
        scale(unit, unit, pivot = Offset.Zero) {
            val s = arrive.value
            translate(top = 26f * (1f - s)) {
                scale(s.coerceAtLeast(0.05f), s.coerceAtLeast(0.05f), pivot = Offset(20f, 36f)) { robotHead(lids.value) }
            }
            translate(top = -26f * (1f - wear.value)) { if (wear.value > 0.02f) robotGlasses(stereo) }
        }
    }
}

private fun DrawScope.robotHead(lid: Float) {
    val ear = Color(0xFF8D6FC4)
    drawLine(LumenViolet, Offset(20f, 8f), Offset(20f, 4f), 2f)
    drawCircle(Color(0xFFFFC24D), 2.6f, Offset(20f, 3.6f))
    drawRoundRect(ear, Offset(2f, 17f), Size(4f, 9f), CornerRadius(2f))
    drawRoundRect(ear, Offset(34f, 17f), Size(4f, 9f), CornerRadius(2f))
    drawRoundRect(Color(0xFFEFE8FF), Offset(5f, 8f), Size(30f, 27f), CornerRadius(10f))
    drawRoundRect(Color(0xFF1A1430), Offset(8.5f, 12f), Size(23f, 18f), CornerRadius(7f))
    for (x in listOf(15f, 25f)) drawOval(LumenMint, Offset(x - 2.1f, 20f - 2.8f * lid), Size(4.2f, 5.6f * lid))
    drawArc(LumenMint, 20f, 140f, false, Offset(16.3f, 22.6f), Size(7.4f, 5f), style = Stroke(1.7f, cap = StrokeCap.Round))
    for (x in listOf(10.8f, 29.2f)) drawCircle(Color(0xFFFF9FB4), 1.6f, Offset(x, 31.6f))
}

private fun DrawScope.robotGlasses(stereo: Boolean) {
    val frame = Color(0xFFFFC24D)
    drawLine(Color(0xFF0B0D13), Offset(3f, 18f), Offset(37f, 18f), 2.4f)
    listOf(7.4f to Color(0xE0FF5D73), 21f to Color(0xE04FC8FF)).forEach { (x, lens) ->
        drawRoundRect(if (stereo) lens else Color(0xB010131B), Offset(x, 14.6f), Size(11.6f, 9.6f), CornerRadius(3.6f))
        drawRoundRect(frame, Offset(x, 14.6f), Size(11.6f, 9.6f), CornerRadius(3.6f), style = Stroke(1.8f))
    }
}
