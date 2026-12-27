package com.sole.cinevault

import androidx.media3.common.util.GlUtil
import com.sole.cinevault.picture.PictureLiveParams
import com.sole.cinevault.picture.PictureShaderParams
import com.sole.cinevault.picture.PictureShaderProgram
import java.nio.ByteBuffer
import android.graphics.SurfaceTexture
import android.opengl.GLES20
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.picture.PictureClassification
import com.sole.cinevault.picture.PictureEnhanceController
import com.sole.cinevault.picture.stereo.HalfSbsRebuildEffect
import com.sole.cinevault.picture.stereo.HalfSbsReference
import com.sole.cinevault.picture.stereo.StereoDeviceCheck
import com.sole.cinevault.picture.stereo.StereoLayoutProof
import com.sole.cinevault.picture.stereo.StereoRebuildCheck
import com.sole.cinevault.picture.stereo.StereoRebuildPolicy
import com.sole.cinevault.picture.stereo.StereoRebuildState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** The real passes on this device's real GL driver. No film, glasses, network or permission is needed. */
@RunWith(AndroidJUnit4::class)
class StereoRebuildDeviceTest {
    private fun draw(film: IntArray, w: Int, h: Int) = StereoRebuildCheck.onGpu { StereoRebuildCheck.draw(film, w, h) }
    private fun both(eye: IntArray, w: Int, h: Int) = IntArray(w * 2 * h) { eye[it / (w * 2) * w + it % (w * 2) % w] }
    private fun eye(out: IntArray, w: Int, h: Int, right: Boolean) = IntArray(w * h) { out[it / w * w * 2 + it % w + if (right) w else 0] }

    @Test fun theGpuDrawsWhatTheReferenceSays() {
        for ((w, h) in listOf(64 to 48, 128 to 72, 62 to 45)) {
            val (worst, all) = StereoRebuildCheck.onGpu { StereoRebuildCheck.worstError(w, h) to StereoRebuildCheck.errors(w, h) }
            val bad = all.indices.filter { all[it] > StereoRebuildCheck.MAX_ERROR }
            assertTrue("$w x $h differs by $worst steps; ${bad.size} of ${all.size} pixels, first " +
                bad.take(12).joinToString { "${it % (w * 2)},${it / (w * 2)}:${all[it]}" }, worst <= StereoRebuildCheck.MAX_ERROR)
        }
    }

    @Test fun noLightCrossesFromOneEyeToTheOther() {
        val w = 64; val h = 32
        val out = draw(IntArray(w * h) { if (it % w < w / 2) 0x000000 else 0xFFFFFF }, w, h)
        assertTrue("left eye stays black", eye(out, w, h, false).all { it == 0x000000 })
        assertTrue("right eye stays white", eye(out, w, h, true).all { it == 0xFFFFFF })
    }

    @Test fun equalEyesStayEqualAndSwappedEyesStaySwapped() {
        val w = 96; val h = 54; val half = w / 2
        val picture = HalfSbsReference.testPicture(w, h)
        val one = IntArray(half * h) { picture[it / half * w + it % half] }
        val same = draw(both(one, half, h), w, h)
        assertArrayEquals(eye(same, w, h, false), eye(same, w, h, true))
        val swapped = IntArray(w * h) { picture[it / w * w + (it % w + half) % w] }
        val a = draw(picture, w, h)
        val b = draw(swapped, w, h)
        assertArrayEquals(eye(a, w, h, false), eye(b, w, h, true))
        assertArrayEquals(eye(a, w, h, true), eye(b, w, h, false))
    }

    /** What the player's GPU thread relies on: its framebuffer and viewport survive, and a new film size works. */
    @Test fun thePassLeavesTheCallersTargetBoundAndCanChangeSize() = StereoRebuildCheck.onGpu {
        for ((w, h) in listOf(64 to 36, 128 to 72, 64 to 36)) StereoRebuildCheck.draw(HalfSbsReference.testPicture(w, h), w, h)
        assertEquals(GLES20.GL_NO_ERROR, GLES20.glGetError())
    }

    @Test fun theDeviceCheckGivesAnAnswerWithARealTime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val gpu = StereoRebuildCheck.run(context)
        assertTrue("fault=${gpu.fault}", gpu.works)
        assertNull(gpu.fault)
        assertNotNull(gpu.frameMs)
        assertTrue(gpu.frameMs!! > 0f)
        // A software GL driver: this shows that the measurement works, not how fast a phone is.
        android.util.Log.i("StereoRebuildTest", "pass alone 1920x1080 ms=${gpu.frameMs}")
    }

    /** Decoder, Media3's own effect chain and this pass together: frames are shown, the pass really drew them, and a seek does not break it. */
    @OptIn(UnstableApi::class)
    @Test fun aHalfSideBySideClipPlaysThroughTheRealPlayer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.cacheDir, "rebuild-hsbs.mp4")
        instrumentation.context.assets.open("startup-HSBS.mp4").use { src -> file.outputStream().use { src.copyTo(it) } }
        val drawn = AtomicLong()
        val lastTime = AtomicLong(C.TIME_UNSET)
        val fault = AtomicReference<PlaybackException?>()
        val shown = CountDownLatch(1)
        val texture = SurfaceTexture(false).apply { setDefaultBufferSize(1920, 540) }
        val surface = Surface(texture)
        val player = AtomicReference<ExoPlayer>()
        try {
            instrumentation.runOnMainSync {
                player.set(ExoPlayer.Builder(context).build().apply {
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) { fault.set(error); shown.countDown() }
                        override fun onRenderedFirstFrame() { shown.countDown() }
                    })
                    setVideoEffects(listOf(HalfSbsRebuildEffect { time -> drawn.incrementAndGet(); lastTime.set(time) }))
                    setVideoSurface(surface)
                    // A bare surface has no size the player could know, and without one effects never draw.
                    for (i in 0 until rendererCount) if (getRendererType(i) == C.TRACK_TYPE_VIDEO)
                        createMessage(getRenderer(i)).setType(Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION).setPayload(Size(1920, 540)).send()
                    volume = 0f
                    setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
                    prepare()
                    play()
                })
            }
            val first = shown.await(30, TimeUnit.SECONDS)
            assertNull("${fault.get()?.errorCodeName}", fault.get())
            assertTrue("a frame is shown", first)
            instrumentation.runOnMainSync { player.get().seekTo(0) }
            val until = android.os.SystemClock.elapsedRealtime() + 20_000L
            while (drawn.get() < 30 && fault.get() == null && android.os.SystemClock.elapsedRealtime() < until) Thread.sleep(50)
            assertNull("${fault.get()?.errorCodeName}", fault.get())
            assertTrue("frames drawn: ${drawn.get()}", drawn.get() >= 30)
            assertTrue(lastTime.get() != C.TIME_UNSET)
            android.util.Log.i("StereoRebuildTest", "player frames=${drawn.get()}")
        } finally {
            instrumentation.runOnMainSync { player.get()?.release() }
            surface.release()
            texture.release()
            file.delete()
        }
    }

    /** Freeze one packed source and PTS. Only uSharpen changes in the fifth arm. */
    @Test
    @OptIn(UnstableApi::class)
    fun fiveConfigurationsUseTheSamePackedFrame() {
        StereoRebuildCheck.onGpu {
            val w = 320
            val h = 180
            val film = HalfSbsReference.testPicture(w, h)
            val frozen = film.copyOf()
            val rebuilt = StereoRebuildCheck.draw(film, w, h)
            val off = PictureShaderParams.OFF
            val natural = PictureShaderParams(.9f, .5f, .5f, .15f, 0f)
            fun render(input: IntArray, params: PictureShaderParams): ByteArray {
                val live = PictureLiveParams().apply { layout = 1; current = params }
                val program = PictureShaderProgram(live)
                val width = input.size / h
                val tex = upload(input, width, h)
                try {
                    val size = program.configure(width, h)
                    val output = GlUtil.createTexture(size.width, size.height, false)
                    val target = GlUtil.createFboForTexture(output)
                    try {
                        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
                        GLES20.glViewport(0, 0, size.width, size.height)
                        program.drawFrame(tex, 1_000_000L)
                        val bytes = ByteBuffer.allocateDirect(size.width * size.height * 4)
                        GLES20.glReadPixels(0, 0, size.width, size.height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes)
                        GlUtil.checkGlError()
                        assertEquals(1L, live.frames)
                        bytes.rewind()
                        return ByteArray(bytes.capacity()).also { bytes.get(it) }
                    } finally {
                        GlUtil.deleteFbo(target)
                        GlUtil.deleteTexture(output)
                    }
                } finally {
                    GlUtil.deleteTexture(tex)
                    program.release()
                }
            }
            val original = render(film, off)
            val prism = render(film, natural)
            val advanced = render(rebuilt, off)
            val both = render(rebuilt, natural)
            val softer = render(rebuilt, natural.copy(sharpen = natural.sharpen * .5f))
            fun compare(label: String, a: ByteArray, b: ByteArray) {
                assertEquals(a.size, b.size)
                var sum = 0L
                var changed = 0
                for (i in a.indices) if (i % 4 != 3) {
                    val delta = kotlin.math.abs((a[i].toInt() and 255) - (b[i].toInt() and 255))
                    sum += delta
                    if (delta != 0) changed++
                }
                android.util.Log.i("StereoRebuildTest", "$label changed=$changed meanAbs=${sum * 4.0 / (3 * a.size)}")
                assertTrue(label, changed > 0)
            }
            compare("PRISM", original, prism)
            compare("rebuild", original, advanced)
            compare("combined", advanced, both)
            compare("half-sharpen", both, softer)
            assertArrayEquals(frozen, film)
            assertArrayEquals(original, render(film, off))
        }
    }

    private fun upload(film: IntArray, w: Int, h: Int): Int {
        val b = ByteBuffer.allocateDirect(w * h * 4)
        for (c in film) b.put((c shr 16).toByte()).put((c shr 8).toByte()).put(c.toByte()).put(-1)
        b.rewind()
        val t = GlUtil.createTexture(w, h, false)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b)
        GlUtil.checkGlError()
        return t
    }

    /**
     * The app's own controller, switch and saved layout, from start to end: an unconfirmed film is refused, a film
     * confirmed as Half is really rebuilt, and the same film marked Full stops being rebuilt.
     */
    @OptIn(UnstableApi::class)
    @Test fun onlyAConfirmedHalfFilmIsRebuiltByTheRealController() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.cacheDir, "rebuild-controller.mp4")
        instrumentation.context.assets.open("startup-HSBS.mp4").use { src -> file.outputStream().use { src.copyTo(it) } }
        val texture = SurfaceTexture(false).apply { setDefaultBufferSize(1920, 540) }
        val surface = Surface(texture)
        lateinit var player: ExoPlayer
        lateinit var picture: PictureEnhanceController
        val owner = Any()
        fun state(): StereoRebuildState { lateinit var s: StereoRebuildState; instrumentation.runOnMainSync { s = picture.rebuildState() }; return s }
        fun until(what: String, seconds: Int, ok: (StereoRebuildState) -> Boolean): StereoRebuildState {
            val end = android.os.SystemClock.elapsedRealtime() + seconds * 1000L
            var s = state()
            while (!ok(s) && android.os.SystemClock.elapsedRealtime() < end) { Thread.sleep(100); s = state() }
            assertTrue("$what: ${s.report()}", ok(s))
            return s
        }
        fun choose(choice: PackingChoice) = instrumentation.runOnMainSync {
            StereoModePrefs.selectPacking(context, choice)
            // What the player screen does when the layout for the film changes.
            picture.project(owner, enabled = true, topBottom = false, nativeSbs = true)
        }
        try {
            instrumentation.runOnMainSync {
                StereoModePrefs.bindTitle(context, file.path)
                StereoModePrefs.selectPacking(context, PackingChoice.AUTO)
                player = ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setVideoSurface(surface)
                    for (i in 0 until rendererCount) if (getRendererType(i) == C.TRACK_TYPE_VIDEO)
                        createMessage(getRenderer(i)).setType(Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION).setPayload(Size(1920, 540)).send()
                    setMediaItem(MediaItem.fromUri(file.path))
                }
                picture = PictureEnhanceController(context, player)
                picture.bindVideo(file.path, PictureClassification.SAFE_FALLBACK)
                assertFalse("off by default", picture.rebuildState().requested)
                picture.project(owner, enabled = true, topBottom = false, nativeSbs = true)
                player.prepare()
                player.play()
            }
            until("the film's format", 30) { it.eyes.isNotEmpty() }
            instrumentation.runOnMainSync { picture.setRebuild(true) }
            val refused = until("refused with a reason", 15) { it.requested && it.layout == StereoLayoutProof.PENDING && it.reason == StereoRebuildPolicy.CONFIRM }
            assertFalse(refused.effective)
            assertEquals("the GPU isn't asked for a film that can't use it", 0L, refused.playback.framesRebuilt)

            choose(PackingChoice.HALF_SBS)
            val on = until("rebuilt after confirming", 60) { it.effective && it.playback.framesRebuilt > 0 }
            assertEquals(StereoLayoutProof.CONFIRMED_HALF, on.layout)
            assertEquals(StereoDeviceCheck.PASSED, on.deviceCheck)
            assertNotNull(on.benchmark)
            assertEquals(on.eyes[0][2] * 4, on.outputWidth)
            android.util.Log.i("StereoRebuildTest", "controller ${on.report()}")

            choose(PackingChoice.FULL_SBS)
            until("stopped after choosing Full, and playing on", 30) { !it.effective && it.layout == StereoLayoutProof.FULL }
            Thread.sleep(1_500)
            assertFalse("it stays off", state().effective)
            assertNull(player.playerErrorOnMain(instrumentation))
        } finally {
            instrumentation.runOnMainSync {
                picture.setRebuild(false)
                StereoModePrefs.selectPacking(context, PackingChoice.AUTO)
                StereoModePrefs.bindTitle(context, null)
                picture.unproject(owner)
                picture.release()
                player.release()
            }
            surface.release()
            texture.release()
            file.delete()
        }
    }

    private fun ExoPlayer.playerErrorOnMain(on: android.app.Instrumentation): PlaybackException? {
        var e: PlaybackException? = null
        on.runOnMainSync { e = playerError }
        return e
    }
}
