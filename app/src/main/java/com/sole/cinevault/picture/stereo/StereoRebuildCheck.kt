package com.sole.cinevault.picture.stereo

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.util.Base64
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Asks this device's GPU, away from any film: does it draw the right picture, and how long does it take?
 *
 * The time is real: the pass at the film's largest size, each frame waited for until the GPU has finished.
 * It is the pass alone, so it says nothing about heat or a whole evening's playback.
 */
@OptIn(UnstableApi::class)
internal object StereoRebuildCheck {
    /** Raise when the passes change, so every device is asked again. */
    private const val VERSION = 4
    private const val PREFS = "cinevault_stereovision_lab"
    private const val KEY = "gpu_check"
    private const val KEY_FOR = "gpu_check_for"
    private const val W = 1920
    private const val H = 1080

    private fun identity() = "$VERSION/${Build.FINGERPRINT}".hashCode()

    /** The last answer on this device and system version, or null. */
    fun stored(context: Context): StereoGpu? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (p.getInt(KEY_FOR, 0) == identity()) StereoGpu.read(p.getString(KEY, null)) else null
    }

    /** Worth remembering. A slow or failed try may only mean that the GPU was busy, so it is asked again next time. */
    internal fun lasting(answer: StereoGpu) =
        if (answer.works) (answer.frameMs ?: 99f) <= 12.5f else answer.fault != StereoGpu.Fault.FAILED

    /** Takes a moment and needs the GPU: never call it on the main thread. */
    fun run(context: Context): StereoGpu {
        val answer = try { measure() } catch (_: Throwable) { StereoGpu(works = false, frameMs = null, StereoGpu.Fault.FAILED) }
        if (lasting(answer)) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_FOR, identity()); putString(KEY, answer.write()) }
        com.sole.cinevault.glasses.GlassesTrace.event("3d detail rebuild check works=${answer.works} fault=${answer.fault?.name ?: "none"} " +
            "ms=${answer.frameMs?.let { "%.1f".format(java.util.Locale.US, it) } ?: "none"}")
        return answer
    }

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
        val context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(context != null && context != EGL14.EGL_NO_CONTEXT) { "no context" }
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

    private fun measure(): StereoGpu = onGpu {
        val most = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, most, 0)
        if (most[0] < StereoRebuildPolicy.MAX_PACKED_WIDTH * 2) return@onGpu StereoGpu(false, null, StereoGpu.Fault.TOO_SMALL)
        val range = IntArray(2)
        val precision = IntArray(1)
        GLES20.glGetShaderPrecisionFormat(GLES20.GL_FRAGMENT_SHADER, GLES20.GL_HIGH_FLOAT, range, 0, precision, 0)
        if (precision[0] < 23) return@onGpu StereoGpu(false, null, StereoGpu.Fault.IMPRECISE)
        if (worstError(64, 48) > MAX_ERROR) return@onGpu StereoGpu(false, null, StereoGpu.Fault.WRONG_PICTURE)
        StereoGpu(true, time(W, H), null)
    }

    /** Largest difference in 8-bit steps between this GPU and [HalfSbsReference], leaving out a stray few pixels. */
    internal fun worstError(w: Int, h: Int): Int = errors(w, h).sortedArray().let { it[(it.size * 995L / 1000).toInt()] }
    // A pixel exactly on the border between two filters may fall either way on another GPU, hence the few left out.

    /** One number per output pixel, for [worstError] and for a failing test to say where. */
    internal fun errors(w: Int, h: Int): IntArray {
        val film = HalfSbsReference.testPicture(w, h)
        val want = HalfSbsReference.rebuild(film, w, h, Base64.decode(HalfSbsTable.BASE64, Base64.DEFAULT))
        val got = draw(film, w, h)
        return IntArray(want.size) { i -> intArrayOf(16, 8, 0).maxOf { s -> abs((want[i] shr s and 255) - (got[i] shr s and 255)) } }
    }

    /** Draws [film] (0xRRGGBB) with the real passes and reads the result back. Row order is kept. */
    internal fun draw(film: IntArray, w: Int, h: Int): IntArray {
        val gl = HalfSbsGl()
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

    /** Middle value of eight frames, after three that only warm the GPU up. */
    private fun time(w: Int, h: Int): Float {
        val gl = HalfSbsGl()
        // Detail everywhere, so no pixel takes the cheap way for flat areas: the dearest case.
        val input = upload(IntArray(w * h) { i -> val g = (i % w * 37 xor i / w * 23) and 255; (g shl 16) or (g shl 8) or g }, w, h)
        val output = GlUtil.createTexture(w * 2, h, false)
        val target = GlUtil.createFboForTexture(output)
        try {
            gl.resize(w, h)
            val pixel = ByteBuffer.allocateDirect(4)
            val times = LongArray(11) {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
                GLES20.glViewport(0, 0, w * 2, h)
                val start = System.nanoTime()
                gl.draw(input)
                // Reading a pixel waits for the frame even where glFinish returns early.
                GLES20.glReadPixels(0, 0, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixel.apply { rewind() })
                System.nanoTime() - start
            }
            return times.drop(3).sorted()[4] / 1_000_000f
        } finally {
            gl.release()
            GlUtil.deleteFbo(target)
            GlUtil.deleteTexture(output)
            GlUtil.deleteTexture(input)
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
