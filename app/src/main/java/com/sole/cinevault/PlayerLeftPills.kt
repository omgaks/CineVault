package com.sole.cinevault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

private val PillMint = Color(0xFF7CE0C3)
private val PillGold = Color(0xFFFFC94D)
private val PillSky = Color(0xFF6FC3FF)
private val PillViolet = Color(0xFFC792FF)
private val PillRose = Color(0xFFFF6E8C)
private val PillGrey = Color(0xFFA8A6A0)

/**
 * Left-hand pill column, top to bottom: HW (opens playback info), autoplay, audio
 * track, sound FX, subtitles. These used to be icon buttons in the bottom bar; they do
 * exactly what they did there. Audio and subtitle menus still anchor from these pills.
 */
@Composable
internal fun PlayerLeftPills(
    isLandscape: Boolean,
    hwLabel: String,
    hwNeedsAttention: Boolean,
    hwSoftware: Boolean,
    onHwClick: () -> Unit,
    autoPlayEnabled: Boolean,
    onToggleAutoplay: () -> Unit,
    audioActive: Boolean,
    onAudioClick: () -> Unit,
    onAudioCenterMeasured: (Float) -> Unit,
    onAudioFxClick: () -> Unit,
    subtitleActive: Boolean,
    isStreamMedia: Boolean,
    onSubtitleClick: () -> Unit,
    onSubtitleLongClick: () -> Unit,
    onSubtitleCenterMeasured: (Float) -> Unit,
    isPlaying: Boolean = false,
) {
    val motion = rememberMotionEnabled()
    val spin by rememberLoop(motion && autoPlayEnabled, 0f, 360f, 3000, rest = 0f)
    val bars by rememberLoop(motion && isPlaying, 0.8f, 1.15f, 480, rest = 1f)
    val hwBlink = hwNeedsAttention
    val audioSession = com.sole.cinevault.glasses.LocalAppGlassesSession.current
    Column(
        verticalArrangement = Arrangement.spacedBy(PlayerPillMetrics.gap(isLandscape)),
        horizontalAlignment = Alignment.Start,
    ) {
        NeonPill(
            icon = Icons.Rounded.Memory,
            label = hwLabel,
            accent = when {
                hwNeedsAttention -> PillGold
                hwSoftware -> PillRose
                else -> PillMint
            },
            contentDescription = "Playback info",
            compact = isLandscape,
            highlighted = hwNeedsAttention,
            activeDot = hwNeedsAttention,
            blink = hwBlink,
            bobPhaseMs = 200,
            onClick = onHwClick,
        )
        NeonPill(
            icon = Icons.Rounded.AllInclusive,
            label = if (autoPlayEnabled) "AUTOPLAY ON" else "AUTOPLAY OFF",
            accent = if (autoPlayEnabled) PillGold else PillGrey,
            contentDescription = "Autoplay next episode",
            compact = isLandscape,
            highlighted = autoPlayEnabled,
            iconModifier = Modifier.graphicsLayer { rotationZ = spin },
            bobPhaseMs = 650,
            onClick = onToggleAutoplay,
        )
        NeonPill(
            icon = Icons.Rounded.Audiotrack,
            label = "AUDIO",
            accent = PillSky,
            contentDescription = "Audio track",
            compact = isLandscape,
            highlighted = audioActive,
            bobPhaseMs = 1100,
            modifier = Modifier.onGloballyPositioned {
                onAudioCenterMeasured(it.positionInRoot().x + it.size.width / 2f)
            },
            onClick = onAudioClick,
        )
        NeonPill(
            icon = Icons.Rounded.Equalizer,
            label = "SOUND FX",
            accent = PillViolet,
            contentDescription = "Sound effects",
            compact = isLandscape,
            iconModifier = Modifier.graphicsLayer { scaleY = bars },
            bobPhaseMs = 1550,
            onClick = onAudioFxClick,
        )
        if (audioSession != null) {
            val projected = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
                com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY
            val output = com.sole.cinevault.glasses.audio.reportedOutput(audioSession.output?.receiver)
            NeonPill(
                icon = output.icon, label = output.name, accent = PillSky,
                modifier = Modifier.widthIn(max = if (isLandscape) 152.dp else 136.dp),
                contentDescription = "Choose audio output. Reported route: ${output.name}",
                compact = isLandscape,
                onClick = { audioSession.openOutput(projected) },
            )
            // B12-10: invoked in the glasses, the selector opens in the glasses player (per-eye
            // in stereo, through the projected window stack), not on the tablet.
            if (projected && audioSession.audioOpen && audioSession.outputProjected) {
                val ticket = audioSession.panelRevision
                com.sole.cinevault.glasses.audio.OutputPanel(audioSession.output) { audioSession.closeOutput(ticket) }
            }
        }
        NeonPill(
            icon = Icons.Rounded.Subtitles,
            label = "SUBS",
            accent = PillGold,
            contentDescription = if (isStreamMedia) "Network subtitle controls" else "Subtitle controls",
            compact = isLandscape,
            highlighted = subtitleActive,
            bobPhaseMs = 2000,
            modifier = Modifier.onGloballyPositioned {
                onSubtitleCenterMeasured(it.positionInRoot().x + it.size.width / 2f)
            },
            onClick = onSubtitleClick,
            onLongClick = onSubtitleLongClick,
        )
    }
}
