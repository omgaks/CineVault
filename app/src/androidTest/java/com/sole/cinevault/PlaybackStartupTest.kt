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
import com.sole.cinevault.glasses.stereo.*

/** A real local movie, Compose player, Media3 and per-title preferences on a disposable device. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackStartupTest {
    @get:Rule val compose = createComposeRule()

    @Test fun layoutBelongsToOneRevisionAndAutoReallyClearsConfirmation() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("layout", ".mp4", ctx.cacheDir)
        val path = file.absolutePath
        val prefs = StereoModePrefs
        try {
            file.writeText("first")
            val old = prefs.bindTitle(ctx, path)
            prefs.selectPacking(ctx, PackingChoice.HALF_SBS)
            prefs.bindTitle(ctx, path)
            prefs.unbind(ctx, old)
            assertTrue(prefs.confirmsHalfSbs(path))
            assertFalse(prefs.confirmsHalfSbs("$path.other"))
            prefs.selectPacking(ctx, PackingChoice.AUTO)
            prefs.bindTitle(ctx, path)
            assertEquals(PackingChoice.AUTO, prefs.packing)
            assertFalse(prefs.confirmsHalfSbs(path))
            prefs.selectPacking(ctx, PackingChoice.HALF_SBS)
            file.appendText("changed")
            prefs.bindTitle(ctx, path)
            assertTrue(prefs.needsReconfirmation)
            assertFalse(prefs.confirmsHalfSbs(path))
        } finally {
            prefs.bindTitle(ctx, null)
            file.delete()
        }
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
