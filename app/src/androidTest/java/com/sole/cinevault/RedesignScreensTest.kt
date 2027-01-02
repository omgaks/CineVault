package com.sole.cinevault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.audiofx.AudioFxController
import com.sole.cinevault.audiofx.AudioFxDashboard
import com.sole.cinevault.audiofx.SoundFxUi
import com.sole.cinevault.audiofx.SoundTab
import com.sole.cinevault.library.VideoFile
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Draws the redesigned screens with made-up titles on a disposable emulator, so their layout can be
 * looked at without a tablet. Nothing here reads a real library.
 */
class RedesignScreensTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val shown = mutableStateOf<Triple<String, Pair<Int, Int>, @Composable BoxScope.() -> Unit>?>(null)
    private var ready = false

    @After fun reset() {
        compose.runOnIdle {
            shown.value = null
            PlayerRailState.close()
        }
    }

    private fun shot(name: String, width: Int, height: Int, content: @Composable BoxScope.() -> Unit) {
        if (!ready) {
            ready = true
            compose.setContent {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val item = shown.value
                    if (item != null) key(item.first) {
                        val (w, h) = item.second
                        val scale = minOf(constraints.maxWidth.toFloat() / w, constraints.maxHeight.toFloat() / h)
                        CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
                            Box(Modifier.size(w.dp, h.dp).testTag("screen")
                                .background(Brush.linearGradient(listOf(Color(0xFF20364F), Color(0xFF6B4A2A), Color(0xFF14202E)))),
                                content = item.third)
                        }
                    }
                }
            }
        }
        compose.runOnIdle { shown.value = Triple(name, width to height, content) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2500)
        compose.waitForIdle()
        val image = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { File(it) } ?: context.cacheDir
        dir.mkdirs()
        File(dir, "fixture-$name.png").outputStream().use {
            check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private val film = VideoWithMetadata(
        VideoFile("Harbour Lights", "/fixture/harbour.mkv"), "Harbour Lights", "", null, null, null, "A made-up film.", 7.8,
        "8.1", "91%", type = "movie")

    @Composable private fun BoxScope.Chrome(landscape: Boolean) {
        PlayerTopControlCluster(
            isLandscape = landscape, topRowVisible = true, topClusterPaddingTop = 10.dp, sidePadding = 14.dp,
            bottomReserve = 130.dp, currentMeta = film, title = film.title, fileName = "harbour.2160p.mkv",
            diagnostics = buildPlaybackDiagnosticsSnapshot(PlayerPlaybackRecoveryState()), onClusterHeightMeasured = {},
            studios = { width, room ->
                StudiosPillGroup(
                    isLandscape = landscape, width = width, itemsMaxHeight = room, onPictureClick = {}, onConnectClick = {},
                    onStereoClick = {}, onCaptureClick = {}, audioActive = false, onAudioClick = {}, onAudioCenterMeasured = {},
                    audioFxActive = false, onAudioFxClick = {}, isPlaying = true, subtitleActive = false, isStreamMedia = false,
                    onSubtitleClick = {}, onSubtitleLongClick = {}, onSubtitleCenterMeasured = {})
            },
            leftPills = { sizes, room ->
                PlaybackPillGroup(
                    isLandscape = landscape, width = sizes.playback, itemsMaxHeight = room, hwLabel = "HARDWARE",
                    hwNeedsAttention = false, hwSoftware = false, onHwClick = {}, autoPlayEnabled = true, onToggleAutoplay = {},
                    playbackSpeed = 1.5f, showSpeedMenu = false, onSpeedClick = {}, sleepTimerActive = false,
                    sleepTimerRemainingMs = 0, sleepTimerMinutes = 0, showSleepMenu = false, onSleepClick = {}, onPipClick = {}, onLockClick = {})
                GlassesPillGroup(landscape, if (sizes.iconOnly) 56.dp else 164.dp, 176.dp, room, sizes.iconOnly, {})
            },
        )
    }

    @Test fun playerPills() {
        shot("player-closed", 1067, 711) { Chrome(true) }
        compose.runOnIdle { PlayerRailState.toggle(PlayerRail.PLAYBACK) }
        shot("player-playback", 1067, 711) { Chrome(true) }
        compose.runOnIdle { PlayerRailState.toggle(PlayerRail.STUDIOS) }
        shot("player-studios", 1067, 711) { Chrome(true) }
        shot("player-studios-phone", 360, 780) { Chrome(false) }
        shot("player-studios-side", 780, 360) { Chrome(true) }
        compose.runOnIdle { PlayerRailState.toggle(PlayerRail.GLASSES) }
        shot("player-glasses", 1067, 711) { Chrome(true) }
    }

    @Test fun windows() {
        val fx = compose.runOnUiThread { AudioFxController(context) }
        val screens = listOf(Triple("tablet", 1067, 711), Triple("phone", 360, 780), Triple("side", 780, 360))
        for (tab in SoundTab.entries) for ((device, w, h) in screens) {
            if (tab != SoundTab.SOUND && device != "tablet") continue
            compose.runOnIdle { SoundFxUi.tab = tab; fx.enabled = true }
            shot("soundfx-${tab.name.lowercase()}-$device", w, h) {
                LumenWindow(true, LumenViolet, "Sound FX", null, LumenSize.L, w > h, 130.dp, onClose = {},
                    action = { LumenSwitch(fx.enabled, {}) },
                    tabs = { LumenTabs(SoundTab.entries.map { it.label }, tab.ordinal, LumenViolet) {} }) { AudioFxDashboard(fx) }
            }
        }
        for ((device, w, h) in screens) shot("audio-$device", w, h) {
            SrtAndAudioTrackPopups(false, emptyList(), 300.dp, 300.dp, 0.dp, 0, {}, {}, {}, {}, true,
                listOf(TrackPopupRowData("English", "5.1", {}, true), TrackPopupRowData("French", "Stereo", {}, false)),
                300.dp, 0.dp, 0, 0, {}, {}, {}, w > h, 130.dp)
        }
        shot("layout-drawings", 360, 480) { com.sole.cinevault.glasses.LayoutPicker({}) }
        compose.runOnIdle { fx.release() }
    }
}
