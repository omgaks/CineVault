package com.sole.cinevault

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sole.cinevault.glasses.capture.CapturePage
import com.sole.cinevault.glasses.capture.GlassesCapture
import com.sole.cinevault.glasses.keyboard.GlassesKeyboardState
import com.sole.cinevault.profiles.ParentalPolicy

private val PillMint = Color(0xFF7CE0C3)
private val PillGold = Color(0xFFFFC94D)
private val PillSky = Color(0xFF6FC3FF)
private val PillViolet = Color(0xFFC792FF)
private val PillRose = Color(0xFFFF6E8C)
private val PillCoral = Color(0xFFFF9F6E)
private val PillGrey = Color(0xFFA8A6A0)

/** The Playback group, top left: Hardware, Autoplay, Speed, Sleep, PIP and Lock, in the approved order. */
@Composable
internal fun PlaybackPillGroup(
    isLandscape: Boolean,
    width: Dp,
    itemsMaxHeight: Dp,
    hwLabel: String,
    hwNeedsAttention: Boolean,
    hwSoftware: Boolean,
    onHwClick: () -> Unit,
    autoPlayEnabled: Boolean,
    onToggleAutoplay: () -> Unit,
    playbackSpeed: Float,
    showSpeedMenu: Boolean,
    onSpeedClick: () -> Unit,
    sleepTimerActive: Boolean,
    sleepTimerRemainingMs: Long,
    sleepTimerMinutes: Int,
    showSleepMenu: Boolean,
    onSleepClick: () -> Unit,
    onPipClick: () -> Unit,
    onLockClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = rememberMotionEnabled()
    val wide = Modifier.fillMaxWidth()
    val sleepLeft = if (sleepTimerActive && sleepTimerRemainingMs > 0) ((sleepTimerRemainingMs + 59_999L) / 60_000L).toInt() else 0
    val items = listOf<@Composable () -> Unit>(
        {
            NeonPill(
                icon = Icons.Rounded.Memory, label = hwLabel,
                accent = when {
                    hwNeedsAttention -> PillGold
                    hwSoftware -> PillRose
                    else -> PillMint
                },
                contentDescription = "Playback info", compact = isLandscape, modifier = wide,
                highlighted = hwNeedsAttention, activeDot = hwNeedsAttention, blink = hwNeedsAttention,
                bobPhaseMs = 200, onClick = onHwClick,
            )
        },
        {
            val spin by rememberLoop(motion && autoPlayEnabled, 0f, 360f, 3000, rest = 0f)
            NeonPill(
                icon = Icons.Rounded.AllInclusive, label = if (autoPlayEnabled) "AUTOPLAY ON" else "AUTOPLAY OFF",
                accent = if (autoPlayEnabled) PillGold else PillGrey, contentDescription = if (autoPlayEnabled)
                    "Autoplay next episode, on" else "Autoplay next episode, off",
                compact = isLandscape, modifier = wide, highlighted = autoPlayEnabled,
                iconModifier = Modifier.graphicsLayer { rotationZ = spin }, bobPhaseMs = 650, onClick = onToggleAutoplay,
            )
        },
        {
            // The dial needle leans to the chosen speed.
            val needle by animateFloatAsState(
                targetValue = (playbackSpeed.coerceIn(0.25f, 3f) - 1f) * 20f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                label = "speedNeedle",
            )
            val flutter by rememberLoop(motion && playbackSpeed != 1f, -2.5f, 2.5f, 260)
            NeonPill(
                icon = Icons.Rounded.Speed, label = "SPEED ${speedText(playbackSpeed)}×", accent = PillGold,
                contentDescription = "Playback speed, ${speedText(playbackSpeed)}", compact = isLandscape, modifier = wide,
                highlighted = playbackSpeed != 1f || showSpeedMenu,
                iconModifier = Modifier.graphicsLayer { rotationZ = if (motion) needle + flutter else 0f },
                bobPhaseMs = 450, onClick = onSpeedClick,
            )
        },
        {
            // Counts down in the label; a ring sweeps round the pill showing the time left.
            val swing by rememberLoop(motion && sleepTimerActive, -9f, 9f, 1400)
            NeonPill(
                icon = Icons.Rounded.Timer, label = if (sleepLeft > 0) "SLEEP ${sleepLeft}m" else "SLEEP", accent = PillViolet,
                contentDescription = if (sleepLeft > 0) "Sleep timer, $sleepLeft minutes left" else "Sleep timer, off",
                compact = isLandscape, modifier = wide, highlighted = sleepTimerActive || showSleepMenu,
                iconModifier = Modifier.graphicsLayer { rotationZ = swing },
                progress = if (sleepLeft > 0 && sleepTimerMinutes > 0) {
                    { sleepTimerRemainingMs.toFloat() / (sleepTimerMinutes * 60_000f) }
                } else null,
                onClick = onSleepClick,
            )
        },
        {
            // The inner window shrinks to the corner when tapped.
            var taps by remember { mutableIntStateOf(0) }
            val kick by rememberKick(trigger = taps, enabled = motion, durationMs = 520)
            NeonPill(
                icon = Icons.Rounded.PictureInPictureAlt, label = "PIP", accent = PillMint, contentDescription = "Picture in picture",
                compact = isLandscape, modifier = wide, bobPhaseMs = 1800,
                iconModifier = Modifier.graphicsLayer {
                    val s = 1f - 0.4f * kick
                    scaleX = s
                    scaleY = s
                    translationX = 5.dp.toPx() * kick
                    translationY = 5.dp.toPx() * kick
                },
                onClick = {
                    taps++
                    onPipClick()
                },
            )
        },
        {
            NeonPill(
                icon = Icons.Rounded.Lock, label = "LOCK", accent = PillCoral, contentDescription = "Lock controls",
                compact = isLandscape, modifier = wide, bobPhaseMs = 1200, onClick = onLockClick,
            )
        },
    )
    PillGroup(
        rail = PlayerRail.PLAYBACK, label = "Playback", icon = Icons.Rounded.PlayCircle, accent = if (hwNeedsAttention) PillCoral else PillGold,
        width = width, itemsMaxHeight = itemsMaxHeight, compact = isLandscape, modifier = modifier,
        badge = playbackBadge(playbackSpeed, sleepLeft), items = items,
    )
}

/**
 * Only while glasses are connected, in the player that is drawn in them: screen size, 3D layout,
 * Capture Studio, Test Lab, keyboard and the gesture guide, so none of them needs a look at the tablet.
 */
@Composable
internal fun GlassesPillGroup(
    isLandscape: Boolean,
    width: Dp,
    itemsWidth: Dp,
    itemsMaxHeight: Dp,
    iconOnly: Boolean,
    onOpenPanel: (GlassesPanel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wide = Modifier.fillMaxWidth()
    val stereo = com.sole.cinevault.glasses.display.GlassesDisplay3d.active
    val items = buildList<@Composable () -> Unit> {
        add {
            NeonPill(Icons.Rounded.AspectRatio, "SCREEN SIZE", PillGold, "Screen size", wide, compact = isLandscape,
                highlighted = GlassesPanelState.open == GlassesPanel.SIZE) { onOpenPanel(GlassesPanel.SIZE) }
        }
        add {
            NeonPill(Icons.Rounded.ViewInAr, "3D LAYOUT", PillViolet, "3D layout", wide, compact = isLandscape,
                highlighted = GlassesPanelState.open == GlassesPanel.LAYOUT) { onOpenPanel(GlassesPanel.LAYOUT) }
        }
        if (!ParentalPolicy.isKids) {
            add {
                NeonPill(Icons.Rounded.PhotoCamera, "CAPTURE", PillSky, "Capture Studio", wide, compact = isLandscape) {
                    GlassesCapture.page = CapturePage.STUDIO
                    GlassesCapture.open = !GlassesCapture.open
                }
            }
            add {
                NeonPill(Icons.Rounded.Science, "TEST LAB", PillSky, "Test Lab", wide, compact = isLandscape) {
                    GlassesCapture.page = CapturePage.LAB
                    GlassesCapture.open = !GlassesCapture.open
                }
            }
        }
        add {
            NeonPill(Icons.Rounded.Keyboard, "KEYBOARD", PillMint, "Keyboard", wide, compact = isLandscape) { GlassesKeyboardState.toggleManual() }
        }
        add {
            NeonPill(Icons.Rounded.Info, "GUIDE", PillGrey, "Gesture guide", wide, compact = isLandscape,
                highlighted = GlassesPanelState.open == GlassesPanel.GUIDE) { onOpenPanel(GlassesPanel.GUIDE) }
        }
    }
    PillGroup(
        rail = PlayerRail.GLASSES, label = "Glasses", icon = Icons.Rounded.ViewInAr, accent = PillViolet,
        width = width, itemsWidth = itemsWidth, itemsMaxHeight = itemsMaxHeight, compact = isLandscape, modifier = modifier,
        iconOnly = iconOnly, iconContent = { GlassesRobot(stereo, Modifier.size(34.dp)) }, items = items,
    )
}
