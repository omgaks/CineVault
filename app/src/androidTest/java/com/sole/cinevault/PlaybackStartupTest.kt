package com.sole.cinevault

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.common.Player
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.library.VideoFile
import com.sole.cinevault.picture.*
import com.sole.cinevault.profiles.ProfileStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** A real local movie, Compose player, Media3 and per-title preferences on a disposable device. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackStartupTest {
    @get:Rule val compose = createComposeRule()

    /** Does the film start fail, or the test's own effect dispatcher? Records which thread an effect goes on with. */
    @Test fun filmStartKeepsToThePlayersThread() {
        fun log(text: String) { android.util.Log.i("CineStartupTest", text) }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val round = mutableStateOf(-1)
        val movie = mutableStateOf<VideoFile?>(null)
        val resumed = java.util.concurrent.ConcurrentHashMap<Int, String>()
        val waits = listOf(0L, 1L, 5L, 40L)
        compose.setContent {
            val item = movie.value
            if (item != null) VideoPlayerScreen(item, emptyList(), onBack = {}, onPlayNext = {})
            val n = round.value
            androidx.compose.runtime.LaunchedEffect(n) {
                if (n < 0) return@LaunchedEffect
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Thread.sleep(waits[n % waits.size]) }
                resumed[n] = if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) "main" else "other"
            }
        }
        repeat(80) { n ->
            compose.runOnIdle { round.value = n }
            compose.waitUntil(5_000) { resumed.containsKey(n) }
        }
        for ((i, wait) in waits.withIndex())
            log("effect resumed after ${wait}ms " + resumed.filterKeys { it % waits.size == i }.values.groupingBy { it }.eachCount())
        compose.runOnIdle { round.value = -1 }
        var stuck = 0
        repeat(30) { n ->
            val file = File(context.filesDir, "start-$n.mp4")
            InstrumentationRegistry.getInstrumentation().context.assets.open("startup-mono.mp4").use { src -> file.outputStream().use { src.copyTo(it) } }
            compose.runOnIdle { movie.value = VideoFile(file.name, file.path, context.filesDir.path) }
            val until = android.os.SystemClock.elapsedRealtime() + 8_000
            var items = 0
            while (items == 0 && android.os.SystemClock.elapsedRealtime() < until) {
                compose.mainClock.advanceTimeByFrame()
                Thread.sleep(10)
                items = compose.runOnUiThread { CineVaultPlayerHolder.currentPlayer?.mediaItemCount ?: 0 }
            }
            if (items == 0) {
                stuck++
                val texts = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("text") {
                    androidx.compose.ui.semantics.SemanticsProperties.Text in it.config
                }).fetchSemanticsNodes().flatMap { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text] }.map { it.text }
                log("start $n never loaded, screen says: " + texts.filter { it.length > 20 }.joinToString(" | ").take(600))
            }
            compose.runOnIdle { movie.value = null }
            compose.waitForIdle()
            file.delete()
        }
        log("starts=30 neverLoaded=$stuck")
    }

    @Test fun openDisposeAndReopenMovies() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val prefs = ProfileStore.prefsFor(context, "cinevault_picture_memory")
        val movie = mutableStateOf<VideoFile?>(null)
        compose.setContent {
            val item = movie.value
            if (item == null) androidx.compose.material3.Text("Library")
            else VideoPlayerScreen(item, emptyList(), onBack = {}, onPlayNext = {})
        }
        var previous: PictureEnhanceController? = null
        // b12 stored seven fields. OFF normally removes the key, also exercise an explicit OFF row.
        val cases = listOf(null, "OFF", "ADAPTIVE", "CINEMA", "SHARP")
        for ((index, preset) in cases.withIndex()) {
            val stereo = index >= 3
            val asset = if (stereo) "startup-HSBS.mp4" else "startup-mono.mp4"
            val file = File(context.filesDir, "smoke-$index-$asset")
            instrumentation.context.assets.open(asset).use { src -> file.outputStream().use { src.copyTo(it) } }
            val key = PictureMemory.key(file.path)
            try {
                val row = preset?.let { "$it,AUTO,0.6,0.4,0.2,0.3,0.0" }
                prefs.edit().putString(key, row).apply()
                compose.runOnIdle { movie.value = VideoFile(file.name, file.path, context.filesDir.path) }
                compose.waitForIdle()
                var last = ""
                compose.waitUntil(timeoutMillis = 45_000) {
                    var playing = false
                    instrumentation.runOnMainSync {
                        val player = CineVaultPlayerHolder.currentPlayer
                        check(player?.playerError == null) { "Playback failed: ${player?.playerError?.errorCodeName}" }
                        check(file.exists())
                        // A video-effect restart can clear Player.videoSize even after first-frame delivery.
                        // Check the active decoder itself and the fixture format, not the UI size cache.
                        val counters = player?.videoDecoderCounters
                        counters?.ensureUpdated()
                        val rendered = (counters?.renderedOutputBufferCount ?: 0) > 0
                        val state = "case=$index state=${player?.playbackState} ready=${player?.playWhenReady} " +
                            "width=${player?.videoFormat?.width} rendered=$rendered suppression=${player?.playbackSuppressionReason} " +
                            "active=${PictureEnhanceRegistry.current != null} items=${player?.mediaItemCount}"
                        if (state != last) android.util.Log.i("CineStartupTest", state)
                        last = state
                        playing = player != null && player.playbackState == Player.STATE_READY &&
                            player.videoFormat?.width == 160 && rendered && player.currentPosition > 0
                    }
                    playing
                }
                compose.runOnIdle {
                    val controller = checkNotNull(PictureEnhanceRegistry.current)
                    assertNotSame(previous, controller)
                    previous = controller
                    assertTrue(controller.ownsPlayer(checkNotNull(CineVaultPlayerHolder.currentPlayer)))
                    val capture = checkNotNull(com.sole.cinevault.glasses.capture.GlassesCapture.source)
                    assertTrue(capture.localScreen && capture.player === CineVaultPlayerHolder.currentPlayer)
                    assertFalse(capture.fullValid())
                    assertEquals(PicturePreset.valueOf(preset ?: "OFF"), controller.settings.preset)
                    if (stereo) {
                        val owner = Any()
                        controller.project(owner, enabled = true, topBottom = false, nativeSbs = true)
                        assertTrue(controller.stereoLooks)
                        controller.unproject(owner)
                    }
                }
                if (index == 0) kotlinx.coroutines.runBlocking {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        val player = checkNotNull(CineVaultPlayerHolder.currentPlayer)
                        val owner = checkNotNull(player.currentMediaItem)
                        fun owns() = player === CineVaultPlayerHolder.currentPlayer && player.currentMediaItem === owner
                        com.sole.cinevault.glasses.capture.withLabPause(player, ::owns) {
                            assertFalse(player.playWhenReady)
                        }
                        assertTrue(player.playWhenReady)
                        com.sole.cinevault.glasses.capture.withLabPause(player, ::owns) {
                            player.play()
                            player.pause()
                        }
                        assertFalse(player.playWhenReady)
                        com.sole.cinevault.glasses.capture.withLabPause(player, ::owns) { fail("Already paused") }
                        assertFalse(player.playWhenReady)
                        player.play()
                        val start = player.currentPosition
                        val result = com.sole.cinevault.glasses.capture.playbackCycle(
                            player, com.sole.cinevault.glasses.capture.LabPlan.quick.copy(
                                positionMs = 10000, timeoutMs = 10000)
                        ) { player === CineVaultPlayerHolder.currentPlayer && player.currentMediaItem === owner }
                        assertTrue(result, result.startsWith("PASS"))
                        assertTrue(player.playWhenReady)
                        assertTrue(kotlin.math.abs(player.currentPosition - start) < 1000)
                    }
                }
            } catch (e: Throwable) {
                com.sole.cinevault.glasses.GlassesTrace.currentText().lines().takeLast(32).forEach {
                    android.util.Log.i("CineStartupTest", it)
                }
                throw e
            } finally {
                compose.runOnIdle { movie.value = null }
                compose.runOnIdle {
                    assertNull(PictureEnhanceRegistry.current)
                    assertNull(CineVaultPlayerHolder.currentPlayer)
                    assertNull(com.sole.cinevault.glasses.capture.GlassesCapture.source)
                }
                prefs.edit().remove(key).apply()
                file.delete()
            }
        }
    }
}
