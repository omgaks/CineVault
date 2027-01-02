package com.sole.cinevault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sole.cinevault.glasses.CinemaVoidGuide
import com.sole.cinevault.glasses.PLAYER_GUIDE_ROWS
import com.sole.cinevault.glasses.display.ExternalPlayerHudState
import com.sole.cinevault.glasses.display.ExternalViewportSessionState
import com.sole.cinevault.glasses.display.GlassesDisplay3d
import com.sole.cinevault.glasses.display.ScreenFit
import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.ui.theme.TextMuted

/** Cinema Void controls that also open inside the glasses player. */
internal enum class GlassesPanel { SIZE, LAYOUT, GUIDE }

internal object GlassesPanelState {
    var open by mutableStateOf<GlassesPanel?>(null)
    fun toggle(panel: GlassesPanel) { open = if (open == panel) null else panel }
}

internal val ScreenFit.label: String
    get() = when (this) {
        ScreenFit.AUTO -> "Auto fit"
        ScreenFit.FILL -> "Fill"
        ScreenFit.ORIGINAL -> "Original"
        ScreenFit.STRETCH -> "Stretch"
    }

/** Same state and same calls as the Cinema Void rail; only the place they are shown in is new. */
@Composable
internal fun BoxScope.PlayerGlassesPanels(isLandscape: Boolean, bottomInset: Dp) {
    val context = LocalContext.current
    val view = ExternalViewportSessionState
    val close = { GlassesPanelState.open = null }
    val native = GlassesDisplay3d.active && ExternalPlayerHudState.nativeStereoFilm
    val canTransform = !native || ExternalPlayerHudState.swapAvailable
    LumenWindow(
        visible = GlassesPanelState.open == GlassesPanel.SIZE, accent = LumenGold, title = "Screen Size",
        icon = Icons.Rounded.AspectRatio, size = LumenSize.L, isLandscape = isLandscape, bottomInset = bottomInset, onClose = close,
    ) {
        if (!canTransform) Text("This 3D film keeps its full frame, so its size can't change.", color = TextMuted, fontSize = LumenType.body)
        else {
            ScreenFit.entries.forEach { fit ->
                LumenOptionRow(fit.label, view.fit == fit, LumenGold) {
                    if (fit == ScreenFit.AUTO) view.reset() else view.select(fit, GlassesDisplay3d.active)
                }
            }
            LumenSectionLabel("Film ${(view.transform.scale * 100).toInt()}%", LumenGold)
            LumenSlider(view.transform.scale.coerceIn(.5f, 2f), { view.size(it) }, .5f..2f, Modifier.fillMaxWidth(), LumenGold)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                listOf("Back row" to .70f, "Middle" to .85f, "Front" to 1f).forEach { (name, scale) ->
                    LumenChip(name, false, LumenGold) { view.size(scale) }
                }
            }
        }
    }
    LumenWindow(
        visible = GlassesPanelState.open == GlassesPanel.LAYOUT, accent = LumenViolet, title = "3D Layout",
        icon = Icons.Rounded.ViewInAr, size = LumenSize.L, isLandscape = isLandscape, bottomInset = bottomInset, onClose = close,
    ) {
        StereoModePrefs.evidence?.let { Text(it.status, color = TextMuted, fontSize = LumenType.body) }
        PackingChoice.entries.forEach { choice ->
            val selected = if (StereoModePrefs.autoSelected) choice == PackingChoice.AUTO else choice == StereoModePrefs.packing
            LumenOptionRow(choice.label, selected, LumenViolet) {
                StereoModePrefs.selectPacking(context, choice)
                view.reset()
            }
        }
        if (ExternalPlayerHudState.swapAvailable) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Swap Eyes", color = com.sole.cinevault.ui.theme.TextBright, fontSize = LumenType.body, modifier = Modifier.weight(1f))
            LumenSwitch(StereoModePrefs.swapEyesSelected, { StereoModePrefs.setSwapEyes(context, it) })
        }
    }
    LumenWindow(
        visible = GlassesPanelState.open == GlassesPanel.GUIDE, accent = LumenSky, title = "Guide",
        icon = Icons.Rounded.Info, size = LumenSize.L, isLandscape = isLandscape, bottomInset = bottomInset, onClose = close,
    ) { CinemaVoidGuide(rows = PLAYER_GUIDE_ROWS, autoHideMs = null) }
}
