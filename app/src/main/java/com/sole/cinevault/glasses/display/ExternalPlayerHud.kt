package com.sole.cinevault.glasses.display

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.TextBright
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import com.sole.cinevault.ui.theme.TextMuted

/**
 * What the glasses show on top of the film besides the picture and subtitles.
 *
 * The tablet owns the real controls (play, subtitles, Subtitle Studio, Audio Studio and so
 * on, shown on the tablet screen), so the glasses only mirror a quiet status: a bar with the
 * title and progress when controls are showing, short messages for gestures (speed, seek,
 * zoom ...) and the seek preview. Nothing here is clickable, so it can never fight the
 * touchpad gestures.
 */
internal object ExternalPlayerHudState {
    var controlsVisible by mutableStateOf(false)
    var title by mutableStateOf("")

    var gestureLabel by mutableStateOf("")
    var gestureValue by mutableStateOf<String?>(null)
    var gestureProgress by mutableStateOf<Int?>(null)
    var gestureStamp by mutableLongStateOf(0L)

    /** True when either native stereo or duplicated mono fills both eyes. */
    var sourceMode by mutableStateOf(com.sole.cinevault.glasses.stereo.StereoPlaybackMode.NORMAL_2D)
    var sbs by mutableStateOf(false)
    var swapAvailable by mutableStateOf(false)
    var fullFrame3d by mutableStateOf(false)
    var nativeStereoFilm by mutableStateOf(false)
    /** Glasses in 3D but the film can't be shown there (HDR, protected, unsupported): masked. */
    var maskedDual by mutableStateOf(false)
    /**
     * Player controls, menus and docks go into each eye whenever the window is split by the
     * glasses, playable or masked. b9 (1000247525): masked Dolby Vision drew the notice per eye
     * but the controls once across both, while Halo already mapped per eye.
     */
    val perEyeHud get() = fullFrame3d || maskedDual

    var stereoNotice by mutableStateOf<com.sole.cinevault.glasses.stereo.StereoNotice?>(null)

    var seekPreviewVisible by mutableStateOf(false)
    var seekPreviewMs by mutableLongStateOf(0L)
    var seekPreviewBitmap by mutableStateOf<Bitmap?>(null)

    fun showGesture(label: String, value: String?, progress: Int?) {
        gestureLabel = label
        gestureValue = value
        gestureProgress = progress
        gestureStamp = System.nanoTime()
    }

    /** The glasses asked to hide the controls (pointer tapped empty picture). */
    var hideRequested by mutableLongStateOf(0L)

    fun requestHide() {
        hideRequested = System.nanoTime()
    }

    fun reset() {
        sourceMode = com.sole.cinevault.glasses.stereo.StereoPlaybackMode.NORMAL_2D
        hideRequested = 0L
        controlsVisible = false
        stereoNotice = null
        fullFrame3d = false
        nativeStereoFilm = false
        maskedDual = false
        seekPreviewVisible = false
        seekPreviewBitmap = null
        gestureLabel = ""
        gestureValue = null
        gestureProgress = null
    }
}

/** The 3D note: shows for a few seconds when a film starts (or the choice changes). */
@Composable
internal fun ExternalStereoNoticeOverlay(modifier: Modifier = Modifier) {
    val hud = ExternalPlayerHudState
    var levelVisible by remember { mutableStateOf(false) }
    LaunchedEffect(hud.gestureStamp) {
        if (hud.gestureStamp != 0L && hud.gestureLabel.isNotEmpty()) {
            levelVisible = true
            delay(1300)
            levelVisible = false
        }
    }
    if (levelVisible) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GesturePill(hud.gestureLabel, hud.gestureValue, hud.gestureProgress)
    }
    // The 3D note shows for a few seconds when a film starts (or the choice changes).
    var noticeShown by remember { mutableStateOf(false) }
    LaunchedEffect(hud.stereoNotice) {
        if (hud.stereoNotice != null) {
            noticeShown = true
            delay(7000)
            noticeShown = false
        } else {
            noticeShown = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = com.sole.cinevault.glasses.stereo.stereoNoticeVisible(hud.stereoNotice, noticeShown, hud.controlsVisible),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 40.dp),
        ) {
            hud.stereoNotice?.let { n ->
                if (n.needsAction) com.sole.cinevault.CineExperiencePanel(
                    icon = androidx.compose.material.icons.Icons.Rounded.HdrOn,
                    accent = com.sole.cinevault.ui.theme.GelSky,
                    title = n.title, body = n.detail, steps = n.steps, actions = emptyList(),
                ) else Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(n.title, color = AmberCore, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(n.detail, color = TextBright, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun GesturePill(label: String, value: String?, progress: Int?) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = TextMuted, fontSize = 13.sp)
        if (value != null) {
            Text(value, color = AmberCore, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { (progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.width(180.dp).height(4.dp).clip(RoundedCornerShape(50)),
                color = AmberCore,
                trackColor = Color.White.copy(alpha = 0.22f),
            )
        }
    }
}

/**
 * After a reconnect the glasses can come back in 2D though they were in 3D before. Say so once
 * and leave the switch to the glasses' own button: CineVault sends no mode command.
 */
@Composable
internal fun GlassesReturnTo3dPrompt(show: Boolean, timing: String, modifier: Modifier = Modifier) {
    var visible by remember(show) { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            com.sole.cinevault.glasses.GlassesTrace.event("reconnect desired3d=true confirmed=false timing=$timing · prompt shown")
            delay(600)
            visible = true
            delay(15_000)
            visible = false
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.padding(top = 40.dp),
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Glasses came back in 2D", color = AmberCore, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("Switch the glasses to 3D with their own control to continue in 3D.", color = TextBright, fontSize = 13.sp)
        }
    }
}

/**
 * Keep guidance while unsupported single-eye output is masked. Hiding it by timer
 * would leave a black screen. A confirmed packed path removes it immediately.
 */
@Composable
internal fun GlassesReturnTo2dNote(show: Boolean, modifier: Modifier = Modifier) {
    var visible by remember(show) { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            delay(900)
            visible = true
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.padding(bottom = 48.dp),
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(com.sole.cinevault.GLASSES_3D_BLOCKED_TITLE, color = AmberCore, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                com.sole.cinevault.GLASSES_SWITCH_TO_2D,
                color = TextBright,
                fontSize = 13.sp,
            )
        }
    }
}
