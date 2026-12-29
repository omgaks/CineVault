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
import com.sole.cinevault.picture.LiveGpuTiming
import com.sole.cinevault.picture.PictureContent
import com.sole.cinevault.picture.PictureEyeSource
import com.sole.cinevault.picture.PicturePreset
import com.sole.cinevault.picture.PictureProfiles
import com.sole.cinevault.picture.PictureSettings
import com.sole.cinevault.picture.PictureSourceQuality
import com.sole.cinevault.picture.PictureEnhanceController
import com.sole.cinevault.picture.stereo.HalfSbsRebuildEffect
import com.sole.cinevault.picture.stereo.HalfSbsReference
import com.sole.cinevault.picture.stereo.StereoArm
import com.sole.cinevault.picture.stereo.StereoComparison
import com.sole.cinevault.picture.stereo.StereoDeviceCheck
import com.sole.cinevault.picture.stereo.StereoGpu
import com.sole.cinevault.picture.stereo.StereoLayoutProof
import com.sole.cinevault.picture.stereo.StereoRebuildCheck
import com.sole.cinevault.picture.stereo.StereoRebuildPolicy
import com.sole.cinevault.picture.stereo.StereoRebuildState
import com.sole.cinevault.picture.stereo.StereoTier
import com.sole.cinevault.picture.stereo.StereoTiming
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
    private fun draw(film: IntArray, w: Int, h: Int, tier: StereoTier = StereoTier.BALANCED) = StereoRebuildCheck.onGpu { StereoRebuildCheck.draw(film, w, h, tier) }
    private fun both(eye: IntArray, w: Int, h: Int) = IntArray(w * 2 * h) { eye[it / (w * 2) * w + it % (w * 2) % w] }
    private fun eye(out: IntArray, w: Int, h: Int, right: Boolean) = IntArray(w * h) { out[it / w * w * 2 + it % w + if (right) w else 0] }

    @Test fun theGpuDrawsWhatTheReferenceSays() {
        for (tier in StereoTier.entries) for ((w, h) in listOf(64 to 48, 128 to 72, 62 to 45)) {
            val (worst, all) = StereoRebuildCheck.onGpu { StereoRebuildCheck.worstError(w, h, tier) to StereoRebuildCheck.errors(w, h, tier) }
            val bad = all.indices.filter { all[it] > StereoRebuildCheck.MAX_ERROR }
            assertTrue("$tier $w x $h differs by $worst steps; ${bad.size} of ${all.size} pixels, first " +
                bad.take(12).joinToString { "${it % (w * 2)},${it / (w * 2)}:${all[it]}" }, worst <= StereoRebuildCheck.MAX_ERROR)
        }
    }

    @Test fun noLightCrossesFromOneEyeToTheOther() {
        val w = 64; val h = 32
        for (tier in StereoTier.entries) {
            val out = draw(IntArray(w * h) { if (it % w < w / 2) 0x000000 else 0xFFFFFF }, w, h, tier)
            assertTrue("$tier left eye stays black", eye(out, w, h, false).all { it == 0x000000 })
            assertTrue("$tier right eye stays white", eye(out, w, h, true).all { it == 0xFFFFFF })
        }
    }

    @Test fun equalEyesStayEqualAndSwappedEyesStaySwapped() {
        val w = 96; val h = 54; val half = w / 2
        val picture = HalfSbsReference.testPicture(w, h)
        val one = IntArray(half * h) { picture[it / half * w + it % half] }
        val swapped = IntArray(w * h) { picture[it / w * w + (it % w + half) % w] }
        for (tier in StereoTier.entries) {
            val same = draw(both(one, half, h), w, h, tier)
            assertArrayEquals(eye(same, w, h, false), eye(same, w, h, true))
            val a = draw(picture, w, h, tier)
            val b = draw(swapped, w, h, tier)
            assertArrayEquals(eye(a, w, h, false), eye(b, w, h, true))
            assertArrayEquals(eye(a, w, h, true), eye(b, w, h, false))
        }
    }

    /** What the player's GPU thread relies on: its framebuffer and viewport survive, and a new film size works. */
    @Test fun thePassLeavesTheCallersTargetBoundAndCanChangeSize() = StereoRebuildCheck.onGpu {
        for ((w, h) in listOf(64 to 36, 128 to 72, 64 to 36)) for (tier in StereoTier.entries) StereoRebuildCheck.draw(HalfSbsReference.testPicture(w, h), w, h, tier)
        assertEquals(GLES20.GL_NO_ERROR, GLES20.glGetError())
    }

    @Test fun theDeviceCheckTimesEveryTierAndKeepsOneTimeWorkApart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val gpu = measured { StereoRebuildCheck.run(context) }
        assertEquals(StereoTier.entries, gpu.timings.map { it.tier })
        for (t in gpu.timings) {
            assertTrue("$t", t.typicalMs > 0f && t.slowMs >= t.typicalMs && t.setupMs > 0f && t.firstMs > 0f && t.samples >= StereoTiming.MIN_SAMPLES)
            assertTrue("handing over is part of the whole: $t", t.submitMs <= t.slowMs * 1.5f)
            // A software GL driver: this shows that the measurement works, not how fast a phone is.
            android.util.Log.i("StereoRebuildTest", "isolated $t")
        }
        assertEquals("a good answer is remembered", gpu, StereoRebuildCheck.stored(context))
        StereoRebuildCheck.forget(context)
        assertNull(StereoRebuildCheck.stored(context))
    }

    @Test fun theDeviceCheckMakesWayWhenAFilmStarts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        StereoRebuildCheck.forget(context)
        var asked = 0
        assertNull("no answer, neither pass nor fail", StereoRebuildCheck.run(context) { ++asked < 5 })
        assertNull("and nothing is remembered", StereoRebuildCheck.stored(context))
        assertTrue("it stopped at once", asked <= 5)
    }

    /** A shared build machine can be busy, which the check rightly calls unsteady: it may be asked again. */
    private fun measured(ask: () -> StereoGpu?): StereoGpu {
        var g: StereoGpu? = null
        repeat(4) { if (g?.works != true) g = ask() }
        assertTrue("fault=${g?.fault} ${g?.timings}", g?.works == true)
        return g!!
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
        var tier = StereoTier.BALANCED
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
                    setVideoEffects(listOf(HalfSbsRebuildEffect({ tier }) { time -> drawn.incrementAndGet(); lastTime.set(time) }))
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
            // A lighter tier takes over between two frames: the film goes on, without a restart or a fault.
            val before = drawn.get()
            tier = StereoTier.LITE
            val later = android.os.SystemClock.elapsedRealtime() + 20_000L
            while (drawn.get() < before + 20 && fault.get() == null && android.os.SystemClock.elapsedRealtime() < later) Thread.sleep(50)
            assertNull("${fault.get()?.errorCodeName}", fault.get())
            assertTrue("frames after the change: ${drawn.get() - before}", drawn.get() >= before + 20)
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
            val rebuilt = StereoRebuildCheck.draw(film, w, h, StereoTier.BALANCED)
            val off = PictureShaderParams.OFF
            val natural = PictureShaderParams(.9f, .5f, .5f, .15f, 0f)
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

    /** One packed frame through the app's own picture pass, as it goes to the glasses. The caller has a GPU context. */
    @OptIn(UnstableApi::class)
    private fun render(input: IntArray, params: PictureShaderParams, h: Int = 180): ByteArray {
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

    private fun recipe(look: PicturePreset, eye: PictureEyeSource?, rebuilt: Boolean = true) = PictureProfiles.toShaderParams(
        PictureProfiles.withPreset(PictureSettings(), look, PictureContent.FILM, eye = eye), false, true, stereo = true, eye = eye, rebuilt = rebuilt)

    /** PRISM-10 on this driver: the 3D looks really differ, and nothing in them favours or mixes an eye. */
    @Test fun the3dLooksDifferAndTreatBothEyesAlike() {
        StereoRebuildCheck.onGpu {
            val w = 320; val h = 180
            val eye = PictureEyeSource(960, 1080, PictureEyeSource.Squeeze.COLUMNS, PictureSourceQuality.HIGH)
            val film = StereoRebuildCheck.draw(HalfSbsReference.testPicture(w, h), w, h, StereoTier.BALANCED)
            val same = both(HalfSbsReference.testPicture(w, h), w, h)
            fun apart(a: ByteArray, b: ByteArray): Double {
                var sum = 0L
                for (i in a.indices) sum += kotlin.math.abs((a[i].toInt() and 255) - (b[i].toInt() and 255))
                return sum * 4.0 / 3 / a.size      // alpha is equal and adds nothing
            }
            fun look(p: PicturePreset, input: IntArray = film) = render(input, recipe(p, eye))
            val looks = listOf(PicturePreset.ADAPTIVE, PicturePreset.NATURAL, PicturePreset.CINEMA, PicturePreset.SHARP, PicturePreset.COMFORT)
            val drawn = looks.associateWith { look(it) }
            val before = apart(render(film, recipe(PicturePreset.NATURAL, null)), render(film, recipe(PicturePreset.SHARP, null)))
            val now = apart(drawn.getValue(PicturePreset.NATURAL), drawn.getValue(PicturePreset.SHARP))
            android.util.Log.i("StereoRebuildTest", "Crystal against Natural: b16 $before, now $now")
            assertTrue("Crystal against Natural: $before -> $now", now > before * 1.5)
            for (a in looks) for (b in looks) if (a < b) assertTrue("$a and $b", apart(drawn.getValue(a), drawn.getValue(b)) > .5)
            /** How far two equal eyes end up apart: the largest step, and the share of values more than one step apart. */
            fun eyesApart(o: ByteArray): Pair<Int, Double> {
                val row = 3840 * 4; val half = row / 2      // the pass draws at least 1080 rows, whatever the film's size
                assertEquals(row * 1080, o.size)
                var worst = 0; var over = 0
                for (i in o.indices) if (i % row < half) {
                    val d = kotlin.math.abs((o[i].toInt() and 255) - (o[i + half].toInt() and 255))
                    worst = maxOf(worst, d); if (d > 1) over++
                }
                return worst to over * 100.0 / (o.size / 2)
            }
            // At a real film's size, as after the rebuild: 1920 columns and 1080 rows for each eye.
            val real = both(HalfSbsReference.testPicture(1920, 1080), 1920, 1080)
            val apartNow = looks.associateWith { eyesApart(render(real, recipe(it, eye), 1080)) }
            val apartBefore = listOf(PicturePreset.NATURAL, PicturePreset.SHARP).associateWith { eyesApart(render(real, recipe(it, null), 1080)) }
            android.util.Log.i("StereoRebuildTest", "equal eyes, steps and % over one: now $apartNow, b16 looks $apartBefore, small film ${looks.map { eyesApart(look(it, same)) }}")
            for (p in looks) {
                // The driver's own rounding, the same in b16: on CI's emulator one value of 8.3 million is 2 or 3 steps off.
                val (worst, over) = apartNow.getValue(p)
                assertTrue("$p: equal eyes: now $apartNow, b16 looks $apartBefore", worst <= maxOf(1, apartBefore.values.maxOf { it.first }) && over <= .001)
                val edge = look(p, IntArray(w * 2 * h) { if (it % (w * 2) < w) 0 else 0xFFFFFF })
                var light = 0
                for (i in edge.indices) if (i % 4 != 3 && i % (3840 * 4) < 1920 * 4) light = maxOf(light, edge[i].toInt() and 255)
                assertEquals("$p: light crosses into the black eye", 0, light)
            }
        }
    }

    /** The fair comparison: five pictures from one frozen frame, each what the player's own passes give. */
    @Test fun oneFrozenFrameGivesFiveComparablePictures() {
        val w = 640; val h = 360
        val pixels = HalfSbsReference.testPicture(w, h)
        val eye = PictureEyeSource(960, 1080, PictureEyeSource.Squeeze.COLUMNS, PictureSourceQuality.HIGH)
        val look = StereoComparison.Look(PicturePreset.SHARP, recipe(PicturePreset.SHARP, eye, false), recipe(PicturePreset.SHARP, eye, true), eye)
        val arms = mutableListOf<StereoArm>()
        var player: ByteArray? = null
        fun run() = StereoComparison.run(StereoComparison.Frame(pixels, w, h, 1_000_000L), look, StereoTier.BALANCED) { p ->
            arms += p.arm
            assertEquals(p.width * p.height * 4, p.rgba.remaining())
            if (p.arm == StereoArm.PLAYER) player = ByteArray(p.rgba.remaining()).also { p.rgba.get(it) }
        }
        val record = run()
        android.util.Log.i("StereoRebuildTest", "comparison $record")
        assertEquals(StereoArm.entries.toList(), arms)
        assertEquals("$record", "true", record["valid"])
        val hashes = StereoArm.entries.map { record.getValue("${it.name.lowercase()}.sha256") }
        assertEquals("five different pictures", 5, hashes.toSet().size)
        assertEquals("one size for all", 1, StereoArm.entries.map { record.getValue("${it.name.lowercase()}.size") }.toSet().size)
        assertEquals("0.50", record["combined.sharpen"]); assertEquals("0.25", record["player.sharpen"]); assertEquals("0.00", record["rebuilt.strength"])
        assertEquals("repeatable to the last bit", hashes, run().let { r -> StereoArm.entries.map { r.getValue("${it.name.lowercase()}.sha256") } })
        // The player's picture, made by hand from the same two passes.
        StereoRebuildCheck.onGpu {
            val full = StereoRebuildCheck.draw(pixels, w, h, StereoTier.BALANCED)
            assertArrayEquals(render(full, look.together, h), player)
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

    /** The app's own controller with a real Half side-by-side file, as the player screen uses it. */
    @OptIn(UnstableApi::class)
    private inner class Film(saved: PackingChoice, switchedOn: Boolean) {
        private val instrumentation = InstrumentationRegistry.getInstrumentation()
        private val context = instrumentation.targetContext
        private val file = File(context.cacheDir, "rebuild-controller.mp4")
        private val texture = SurfaceTexture(false).apply { setDefaultBufferSize(1920, 540) }
        private val surface = Surface(texture)
        private val owner = Any()
        private var player: ExoPlayer? = null
        private var picture: PictureEnhanceController? = null

        init {
            instrumentation.context.assets.open("startup-HSBS.mp4").use { src -> file.outputStream().use { src.copyTo(it) } }
            instrumentation.runOnMainSync {
                StereoModePrefs.bindTitle(context, file.path)
                StereoModePrefs.selectPacking(context, saved)
                val p = ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setVideoSurface(surface)
                    for (i in 0 until rendererCount) if (getRendererType(i) == C.TRACK_TYPE_VIDEO)
                        createMessage(getRenderer(i)).setType(Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION).setPayload(Size(1920, 540)).send()
                    setMediaItem(MediaItem.fromUri(file.path))
                }
                player = p
                val c = PictureEnhanceController(context, p)
                picture = c
                assertFalse("off by default", c.rebuildState().requested)
                if (switchedOn) c.setRebuild(true)
                c.bindVideo(file.path, PictureClassification.SAFE_FALLBACK)
                c.project(owner, enabled = true, topBottom = false, nativeSbs = true)
                p.prepare()
                p.play()
            }
        }

        fun state(): StereoRebuildState { lateinit var s: StereoRebuildState; instrumentation.runOnMainSync { s = picture!!.rebuildState() }; return s }
        fun look(preset: PicturePreset): Map<String, String> { lateinit var r: Map<String, String>
            instrumentation.runOnMainSync { picture!!.selectPreset(preset); r = picture!!.lookReport() }; return r }
        fun switchOn() = instrumentation.runOnMainSync { picture!!.setRebuild(true) }
        fun choose(choice: PackingChoice) = instrumentation.runOnMainSync {
            StereoModePrefs.selectPacking(context, choice)
            // What the player screen does when the layout for the film changes.
            picture!!.project(owner, enabled = true, topBottom = false, nativeSbs = true)
        }
        /** Only reads the state, as nobody has the Lab open: the rebuild has to start by itself. */
        fun until(what: String, seconds: Int, ok: (StereoRebuildState) -> Boolean): StereoRebuildState {
            val end = android.os.SystemClock.elapsedRealtime() + seconds * 1000L
            var s = state()
            while (!ok(s) && android.os.SystemClock.elapsedRealtime() < end) { Thread.sleep(100); s = state() }
            assertTrue("$what: ${s.report()}", ok(s))
            return s
        }
        fun play(on: Boolean) = instrumentation.runOnMainSync { player!!.playWhenReady = on }
        fun playing(): Boolean { var on = false; instrumentation.runOnMainSync { on = player!!.playWhenReady }; return on }
        fun again() = instrumentation.runOnMainSync { picture!!.measureRebuild() }
        /** What the owner does the first time: pause for a moment. The test must not start or continue the film itself. */
        fun pauseToMeasure() {
            play(false)
            repeat(4) {
                val s = until("the device is measured", 60) { it.effective || it.deviceCheck !in setOf(StereoDeviceCheck.NOT_CHECKED, StereoDeviceCheck.CHECKING) }
                if (s.deviceCheck == StereoDeviceCheck.UNSTEADY) again()
            }
            until("ready while still paused", 30) { it.effective }
            assertFalse("the film stays paused", playing())
            play(true)
        }
        fun error() = player!!.playerErrorOnMain(instrumentation)
        fun close() {
            instrumentation.runOnMainSync {
                picture?.setRebuild(false)
                StereoModePrefs.selectPacking(context, PackingChoice.AUTO)
                StereoModePrefs.bindTitle(context, null)
                picture?.unproject(owner)
                picture?.release()
                player?.release()
            }
            surface.release()
            texture.release()
            file.delete()
        }
    }

    /** From start to end: an unconfirmed film is refused, confirmed as Half it is really rebuilt, marked Full it stops. */
    @Test fun onlyAConfirmedHalfFilmIsRebuiltByTheRealController() {
        StereoRebuildCheck.forget(InstrumentationRegistry.getInstrumentation().targetContext)
        val film = Film(PackingChoice.AUTO, switchedOn = false)
        try {
            film.until("the film's format", 30) { it.eyes.isNotEmpty() }
            film.switchOn()
            val refused = film.until("refused with a reason", 15) { it.requested && it.layout == StereoLayoutProof.PENDING && it.reason == StereoRebuildPolicy.CONFIRM }
            assertFalse(refused.effective)
            assertEquals("the GPU isn't asked for a film that can't use it", 0L, refused.playback.framesRebuilt)

            film.choose(PackingChoice.HALF_SBS)
            film.until("not tested while the film plays", 15) { it.reason == StereoRebuildPolicy.PAUSE && it.deviceCheck == StereoDeviceCheck.NOT_CHECKED }
            film.pauseToMeasure()
            val on = film.until("rebuilt after confirming", 60) { it.effective && it.playback.framesRebuilt > 0 && it.outputWidth != null }
            assertEquals(StereoLayoutProof.CONFIRMED_HALF, on.layout)
            assertEquals(StereoDeviceCheck.PASSED, on.deviceCheck)
            assertNotNull(on.benchmark)
            assertNotNull(on.tier)
            assertEquals(on.eyes[0][2] * 4, on.outputWidth)
            android.util.Log.i("StereoRebuildTest", "controller ${on.report()}")

            film.choose(PackingChoice.FULL_SBS)
            film.until("stopped after choosing Full, and playing on", 30) { !it.effective && it.layout == StereoLayoutProof.FULL }
            Thread.sleep(1_500)
            assertFalse("it stays off", film.state().effective)
            assertNull(film.error())
        } finally { film.close() }
    }

    /** The everyday case: the device was measured once before, the switch is on and the film confirmed. */
    @Test fun aConfirmedFilmStartsRebuiltWhenTheSwitchWasAlreadyOn() {
        measured { StereoRebuildCheck.run(InstrumentationRegistry.getInstrumentation().targetContext) }
        val film = Film(PackingChoice.HALF_SBS, switchedOn = true)
        try {
            film.until("rebuilt from the start, without a pause", 60) { it.effective && it.playback.framesRebuilt > 0 }
            val look = film.look(PicturePreset.SHARP)
            assertEquals("${look}", listOf("SHARP", "3D", "COLUMNS", "true"), listOf("look", "look.recipe", "eye.squeeze", "sharpen.halvedForRebuild").map { look[it] })
            assertTrue("$look", look.getValue("clarity").toFloat() > 0f)
            film.until("still rebuilt with a look on", 60) { it.effective && it.playback.framesRebuilt > 0 }
            // Timing the film's own passes must not disturb it, and gives real times or says that it can't.
            LiveGpuTiming.start()
            val from = film.state().playback.framesRebuilt
            film.until("rebuilt while it is timed", 90) { it.effective && it.playback.framesRebuilt >= from + 30 }
            val times = LiveGpuTiming.report()
            LiveGpuTiming.stop()
            android.util.Log.i("StereoRebuildTest", "live gpu supported=${LiveGpuTiming.supported} $times")
            assertTrue("$times", LiveGpuTiming.supported != null)
            if (LiveGpuTiming.supported == false) assertEquals("no graphics clock on this device", times["live.rebuild.gpuTypicalMs"])
            assertNull(film.error())
        } finally { film.close() }
    }

    private fun ExoPlayer.playerErrorOnMain(on: android.app.Instrumentation): PlaybackException? {
        var e: PlaybackException? = null
        on.runOnMainSync { e = playerError }
        return e
    }
}
