package com.sole.cinevault.picture.stereo

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.opengl.GLES30
import android.os.Build
import android.util.Base64
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Asks this device's GPU, away from any film: does it draw the right picture, and how long does each tier take?
 *
 * The first version (b15) measured while the film played and the decoder was starting, waited for the GPU after every
 * single frame and stopped after eleven frames, before a phone GPU raises its clock. It read too high. Now it runs only
 * while nothing plays ([quiet][run]), warms up first, times groups of frames, and keeps one-time work apart.
 */
@OptIn(UnstableApi::class)
internal object StereoRebuildCheck {
    /** Raise when the passes or the way of measuring change, so every device is asked again. */
    private const val VERSION = 6
    private const val PREFS = "cinevault_stereovision_lab"
    private const val KEY = "gpu_check"
    private const val KEY_FOR = "gpu_check_for"
    private const val W = 1920
    private const val H = 1080
    private const val WARM_UP_MS = 250f
    private const val GROUPS = 12
    /** One tier may take this long at most; a slow device then gives fewer groups. */
    private const val PATIENCE_MS = 3_000f

    private fun identity() = "$VERSION/${Build.FINGERPRINT}".hashCode()

    /** The last answer on this device and system version, or null. */
    fun stored(context: Context): StereoGpu? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (p.getInt(KEY_FOR, 0) == identity()) StereoGpu.read(p.getString(KEY, null)) else null
    }

    fun forget(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_FOR); remove(KEY) }

    /** Worth remembering, fast or slow. A failed or unsteady try may only have been a bad moment. */
    internal fun lasting(answer: StereoGpu) = answer.works || answer.fault !in setOf(StereoGpu.Fault.FAILED, StereoGpu.Fault.UNSTEADY)

    /**
     * Takes a second or two and needs the GPU: never call it on the main thread. [quiet] is asked again and again;
     * once it says no, the film has started, the test makes way at once and the answer is null: nothing was learned.
     */
    fun run(context: Context, quiet: () -> Boolean = { true }): StereoGpu? {
        val answer = try { measure(quiet) } catch (_: Disturbed) { null } catch (_: Throwable) { StereoGpu(false, StereoGpu.Fault.FAILED) }
        if (answer != null && lasting(answer)) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_FOR, identity()); putString(KEY, answer.write()) }
        fun ms(v: Float?) = v?.let { "%.1f".format(java.util.Locale.US, it) } ?: "none"
        com.sole.cinevault.glasses.GlassesTrace.event(if (answer == null) "3d detail rebuild check interrupted" else
            "3d detail rebuild check works=${answer.works} fault=${answer.fault?.name ?: "none"} " + answer.timings.joinToString(" ") {
                "${it.tier.name.lowercase()}=typical:${ms(it.typicalMs)},slow:${ms(it.slowMs)},first:${ms(it.firstMs)},setup:${ms(it.setupMs)},submit:${ms(it.submitMs)},gpu:${ms(it.gpuMs)},groups:${it.samples}" })
        return answer
    }

    private class Disturbed : RuntimeException()

    /** Runs [block] with a GPU context of its own, then removes it. The caller's thread must have none. */
    internal fun <T> onGpu(block: () -> T): T {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "no display" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val found = IntArray(1)
        val want = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE)
        check(EGL14.eglChooseConfig(display, want, 0, configs, 0, 1, found, 0) && found[0] > 0) { "no config" }
        // Version 3 carries the GPU's own clock; the passes themselves need only 2.
        val context = intArrayOf(3, 2).firstNotNullOfOrNull { v ->
            EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, v, EGL14.EGL_NONE), 0)
                ?.takeIf { it != EGL14.EGL_NO_CONTEXT }.also { EGL14.eglGetError() }
        }
        check(context != null) { "no context" }
        val surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        try {
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "not current" }
            return block()
        } finally {
            // The display itself is shared with the player: it stays.
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != null) EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
        }
    }

    private fun measure(quiet: () -> Boolean): StereoGpu = onGpu {
        fun rest() { if (!quiet()) throw Disturbed() }
        rest()
        val most = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, most, 0)
        if (most[0] < StereoRebuildPolicy.MAX_PACKED_WIDTH * 2) return@onGpu StereoGpu(false, StereoGpu.Fault.TOO_SMALL)
        val range = IntArray(2)
        val precision = IntArray(1)
        GLES20.glGetShaderPrecisionFormat(GLES20.GL_FRAGMENT_SHADER, GLES20.GL_HIGH_FLOAT, range, 0, precision, 0)
        if (precision[0] < 23) return@onGpu StereoGpu(false, StereoGpu.Fault.IMPRECISE)
        val right = StereoTier.entries.filter { worstError(64, 48, it) <= MAX_ERROR }
        if (right.isEmpty()) return@onGpu StereoGpu(false, StereoGpu.Fault.WRONG_PICTURE)
        val timings = right.map { rest(); time(it, W, H, ::rest) }
        if (timings.any { it.reliable }) StereoGpu(true, null, timings) else StereoGpu(false, StereoGpu.Fault.UNSTEADY, timings)
    }

    /** Largest difference in 8-bit steps between this GPU and [HalfSbsReference], leaving out a stray few pixels. */
    internal fun worstError(w: Int, h: Int, tier: StereoTier): Int = errors(w, h, tier).sortedArray().let { it[(it.size * 995L / 1000).toInt()] }
    // A pixel exactly on the border between two filters may fall either way on another GPU, hence the few left out.

    /** One number per output pixel, for [worstError] and for a failing test to say where. */
    internal fun errors(w: Int, h: Int, tier: StereoTier): IntArray {
        val film = HalfSbsReference.testPicture(w, h)
        val want = HalfSbsReference.rebuild(film, w, h, tier, Base64.decode(HalfSbsTable.BASE64, Base64.DEFAULT))
        val got = draw(film, w, h, tier)
        return IntArray(want.size) { i -> intArrayOf(16, 8, 0).maxOf { s -> abs((want[i] shr s and 255) - (got[i] shr s and 255)) } }
    }

    /**
     * Draws [film] (0xRRGGBB, packed) with the real passes and reads the result back, twice as wide. Row order is kept.
     * One captured film frame can be drawn with every tier this way, which is how the Test Lab compares the same frame.
     */
    internal fun draw(film: IntArray, w: Int, h: Int, tier: StereoTier): IntArray {
        val gl = HalfSbsGl(tier)
        val input = upload(film, w, h)
        val output = GlUtil.createTexture(w * 2, h, false)
        val target = GlUtil.createFboForTexture(output)
        try {
            gl.resize(w, h)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
            GLES20.glViewport(0, 0, w * 2, h)
            gl.draw(input)
            val b = ByteBuffer.allocateDirect(w * 2 * h * 4)
            GLES20.glReadPixels(0, 0, w * 2, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b)
            GlUtil.checkGlError()
            return IntArray(w * 2 * h) { i -> (b.get(i * 4).toInt() and 255 shl 16) or (b.get(i * 4 + 1).toInt() and 255 shl 8) or (b.get(i * 4 + 2).toInt() and 255) }
        } finally {
            gl.release()
            GlUtil.deleteFbo(target)
            GlUtil.deleteTexture(output)
            GlUtil.deleteTexture(input)
        }
    }

    /** See [StereoTiming]. Two targets take turns, so no driver can skip a picture that nobody would see. */
    private fun time(tier: StereoTier, w: Int, h: Int, rest: () -> Unit): StereoTiming {
        fun since(start: Long) = (System.nanoTime() - start) / 1_000_000f
        // Detail everywhere, so no pixel takes the cheap way for flat areas: the dearest case.
        val input = upload(IntArray(w * h) { i -> val g = (i % w * 37 xor i / w * 23) and 255; (g shl 16) or (g shl 8) or g }, w, h)
        val outputs = IntArray(2) { GlUtil.createTexture(w * 2, h, false) }
        val targets = IntArray(2) { GlUtil.createFboForTexture(outputs[it]) }
        val pixel = ByteBuffer.allocateDirect(4)
        val clock = GpuClock.create()
        // The upload belongs to nobody's time.
        GLES20.glFinish()
        val setup = System.nanoTime()
        val gl = HalfSbsGl(tier)
        try {
            gl.resize(w, h)
            val setupMs = since(setup)
            var turn = 0
            var submitted = 0f
            /** [frames] frames handed over together, then one wait until the GPU has finished them all. */
            fun group(frames: Int): Float {
                rest()
                val start = System.nanoTime()
                repeat(frames) {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, targets[turn++ % 2])
                    GLES20.glViewport(0, 0, w * 2, h)
                    // As the player does before every frame: the old picture isn't loaded back.
                    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                    gl.draw(input)
                }
                submitted = since(start) / frames
                // Reading a pixel waits for the frame even where glFinish returns early.
                GLES20.glReadPixels(0, 0, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixel.apply { rewind() })
                return since(start) / frames
            }
            val firstMs = group(1)
            val warm = System.nanoTime()
            var last = group(1)
            while (since(warm) < WARM_UP_MS) last = group(1)
            // About 30 ms each: long enough for one wait not to matter, short enough to see a disturbance.
            val size = (30f / last.coerceAtLeast(0.1f)).toInt().coerceIn(1, 8)
            val times = mutableListOf<Float>()
            val submits = mutableListOf<Float>()
            val clocks = mutableListOf<Float>()
            val begun = System.nanoTime()
            while (times.size < GROUPS && (times.size < StereoTiming.MIN_SAMPLES || since(begun) < PATIENCE_MS)) {
                clock?.begin()
                times += group(size)
                submits += submitted
                clock?.end()?.let { ms -> (ms / size).takeIf { it > 0f && it <= times.last() * 1.1f }?.let { clocks += it } }
            }
            val order = times.sorted()
            return StereoTiming(tier, typicalMs = order[order.size / 2], slowMs = order[(order.size * 9 / 10).coerceAtMost(order.size - 1)], firstMs = firstMs,
                setupMs = setupMs, submitMs = submits.sorted()[submits.size / 2], gpuMs = clocks.sorted().getOrNull(clocks.size / 2)?.takeIf { clocks.size >= times.size / 2 }, samples = times.size)
        } finally {
            clock?.release()
            gl.release()
            targets.forEach { GlUtil.deleteFbo(it) }
            outputs.forEach { GlUtil.deleteTexture(it) }
            GlUtil.deleteTexture(input)
        }
    }

    /** The GPU's own stopwatch (EXT_disjoint_timer_query), where the driver has one. Reported, never decisive. */
    private class GpuClock private constructor(private val id: Int) {
        private val value = IntArray(1)
        fun begin() { GLES20.glGetIntegerv(DISJOINT, value, 0); GLES30.glBeginQuery(ELAPSED, id) }
        /** Call after waiting for the frames. Null when the clock was disturbed, for example by a change of GPU speed. */
        fun end(): Float? {
            GLES30.glEndQuery(ELAPSED)
            GLES30.glGetQueryObjectuiv(id, GLES30.GL_QUERY_RESULT, value, 0)
            val nanos = value[0].toLong() and 0xffffffffL
            GLES20.glGetIntegerv(DISJOINT, value, 0)
            return if (value[0] != 0 || GLES20.glGetError() != GLES20.GL_NO_ERROR) null else nanos / 1_000_000f
        }
        fun release() = GLES30.glDeleteQueries(1, intArrayOf(id), 0)

        companion object {
            private const val ELAPSED = 0x88BF
            private const val DISJOINT = 0x8FBB
            fun create(): GpuClock? {
                val version = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
                if (!version.startsWith("OpenGL ES 3") || "GL_EXT_disjoint_timer_query" !in GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()) return null
                val ids = IntArray(1)
                GLES30.glGenQueries(1, ids, 0)
                return if (GLES20.glGetError() == GLES20.GL_NO_ERROR && ids[0] != 0) GpuClock(ids[0]) else null
            }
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

    internal const val MAX_ERROR = 2
}
