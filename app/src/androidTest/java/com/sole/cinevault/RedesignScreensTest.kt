package com.sole.cinevault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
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
        measure(name, width, height)
        val image = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { File(it) } ?: context.cacheDir
        dir.mkdirs()
        File(dir, "fixture-$name.png").outputStream().use {
            check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    /** Every button must be whole on the screen and big enough for a finger; clipped ones are inside a scrolling list. */
    private fun measure(name: String, width: Int, height: Int) {
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val unit = screen.width / width
        val problems = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().mapNotNull { node ->
            val at = node.positionInRoot
            val w = node.size.width / unit
            val h = node.size.height / unit
            val seen = node.boundsInRoot
            if (seen.width <= 0f || seen.height <= 0f) return@mapNotNull null
            val label = (node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?:
                node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }).orEmpty().take(40)
            val x = (at.x - screen.left) / unit
            val y = (at.y - screen.top) / unit
            when {
                seen.width < node.size.width - 2f -> "CUT '$label' in a sideways list"
                x < -1f || x + w > width + 1f -> "OFF SIDE '$label' x=$x w=$w"
                w < 44f || h < 44f -> "SMALL '$label' ${w}x$h"
                seen.height / unit < 20f -> "CUT '$label' y=$y shown=${seen.height / unit}"
                else -> null
            }
        }.distinct()
        android.util.Log.i("CineStartupTest", "screen $name ${if (problems.isEmpty()) "ok" else problems.joinToString(" | ").take(3500)}")
        check(problems.none { it.startsWith("OFF SIDE") }) { "$name: $problems" }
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
            compose.runOnIdle { SoundFxUi.tab = tab; fx.updateEnabled(true) }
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

    private val films = listOf("Harbour Lights", "The Long Way Home to the Island at the End of the Sea", "Red Kite", "Night Ferry", "Paper Moon Station",
        "Salt", "Two Rivers", "The Clockmaker", "Blue Season", "Afterglow", "Lantern", "Low Tide").mapIndexed { i, title ->
        film.copy(video = VideoFile("$title.${2000 + i}.2160p.mkv", "/fixture/$i.mkv"), title = title,
            backdropUrl = if (i % 2 == 0) "fixture" else null, genres = listOf(if (i % 3 == 0) "Drama" else "Comedy"))
    }

    private fun tools(style: LibraryViewMode, upright: Boolean, query: String = "") = LibraryToolsModel(
        query, {}, {}, emptyList(), false, "", "08:10 PM", {}, {}, "All", {}, LibrarySort.TITLE, false, {},
        listOf(GenreTile("Comedy", 8, null), GenreTile("Drama", 4, null)), "Drama", {}, SearchFilters(fourKOrHdr = true), {}, style, {}, upright)

    @Test fun libraryTools() {
        shot("tools-tablet", 1067, 711) {
            LibraryTools(tools(LibraryViewMode.Classic, false), {}, Modifier.align(androidx.compose.ui.Alignment.CenterEnd).width(440.dp))
            FloatingNav(1, true) {}
        }
        shot("tools-phone", 360, 780) {
            LibraryTools(tools(LibraryViewMode.Mosaic, true, "harbour"), {}, Modifier.fillMaxWidth().padding(8.dp))
            FloatingNav(1, true) {}
        }
        for ((device, w, h) in listOf(Triple("tablet", 1067, 711), Triple("phone", 360, 780))) shot("mosaic-$device", w, h) {
            val cells: List<VideoWithMetadata?> = listOf(null) + films
            val aspects = cells.mapIndexed { i, f -> mosaicAspect(i, f?.backdropUrl != null) }
            androidx.compose.foundation.layout.Column {
                FilterLabel("Drama \u00B7 4K or HDR") {}
                mosaicRows(aspects, w.toFloat(), mosaicTargetHeight(w.toFloat())).forEach { row ->
                    MosaicRowView(cells.subList(row.start, row.start + row.count), aspects.subList(row.start, row.start + row.count), row.heightDp, {}, {},
                        leading = { fill -> Cinema3dTile(films, emptyList(), wide = false, modifier = fill ?: Modifier, height = null) {} }) { _, content -> content() }
                }
            }
            FloatingNav(1, true) {}
        }
    }

    @Test fun homeSettingsAndNetwork() {
        val devices = listOf(Triple("tablet", 1067, 711), Triple("phone", 360, 780))
        for ((device, w, h) in devices) shot("home-$device", w, h) {
            Box(Modifier.padding(16.dp)) { HomeTonightSection(films, "EVENING", w > 600, {}, {}) }
            FloatingNav(0, false) {}
        }
        for ((device, w, h) in devices) shot("settings-$device", w, h) {
            SettingsScreen(onOpenScanSources = {}, onOpenNetworkHub = {}, onOpenStreamUrl = {}, onOpenGlassesGestureTutorial = {})
            FloatingNav(3, false) {}
        }
        for ((device, w, h) in devices) shot("network-$device", w, h) {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                com.sole.cinevault.network.NetworkMap(listOf("Living room TV", "Home NAS", "Phone", "Attic server", "Old tablet with a long name").mapIndexed { i, name ->
                    val kind = com.sole.cinevault.network.NetworkDiscoveryKind.entries[i % com.sole.cinevault.network.NetworkDiscoveryKind.entries.size]
                    com.sole.cinevault.network.MapNode(name, "Ready", com.sole.cinevault.network.deviceIcon(kind), com.sole.cinevault.network.deviceAccent(kind), i < 3, i == 0) {}
                }, looking = false, sharing = true, onFind = {})
                com.sole.cinevault.network.NetworkActions(w > 600, true, {}, {}, {}, false, {})
            }
        }
    }
}
