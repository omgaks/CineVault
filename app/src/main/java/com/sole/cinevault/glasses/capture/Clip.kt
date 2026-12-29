package com.sole.cinevault.glasses.capture

import android.graphics.Bitmap
import android.media.MediaCodecList
import android.media.MediaRecorder
import android.opengl.EGL14.*
import android.opengl.GLES20.*
import android.opengl.GLUtils
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class FrameSize(val width: Int, val height: Int) {
    fun fit(maxWidth: Int, maxHeight: Int): FrameSize {
        val scale = minOf(1.0, maxWidth.toDouble() / width, maxHeight.toDouble() / height)
        // Both eyes have equal, even widths in a packed recording.
        return FrameSize((width * scale).toInt() / 4 * 4, (height * scale).toInt() / 2 * 2)
    }

    fun candidates() = listOf(fit(1280, 720), fit(1920, 1080), this)
        .distinct().filter { it.width in 16..3840 && it.height in 16..1080 &&
            it.width % 4 == 0 && it.height % 2 == 0 }
}

@androidx.annotation.RequiresApi(29)
internal fun supportedSizes(size: FrameSize): List<FrameSize> {
    val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
        it.isEncoder && it.isHardwareAccelerated && "video/avc" in it.supportedTypes
    }
    return size.candidates().filter { candidate ->
        codecs.any { codec ->
            val caps = codec.getCapabilitiesForType("video/avc")
            android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in caps.colorFormats &&
                caps.videoCapabilities?.areSizeAndRateSupported(candidate.width, candidate.height, 30.0) == true
        }
    }
}

/** All calls, including cleanup after partial setup, run on a dedicated thread.
 * A single RGBA buffer feeds the encoder. No decoder, microphone or projection service. */
@Suppress("DEPRECATION")
internal class Clip : AutoCloseable {
    private val lifetime = EncoderLifetime()
    private var bound = false
    private val recorder = MediaRecorder()
    private var surface: Surface? = null
    private val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private var context = EGL_NO_CONTEXT
    private var window = EGL_NO_SURFACE
    private var started = false
    private var first = true
    @Volatile private var failed = false
    private fun floats(vararg data: Float) = ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); rewind() }
    private val vertices = floats(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f)
    private val texture = floats(0f,1f, 1f,1f, 0f,0f, 1f,0f)

    fun begin(file: File, size: FrameSize) {
        recorder.apply {
            setOnErrorListener { _, _, _ -> failed = true }
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setVideoSize(size.width, size.height)
            setVideoFrameRate(30)
            setVideoEncodingBitRate((size.width * size.height * 5).coerceIn(2_000_000, 16_000_000))
            setOutputFile(file.absolutePath)
            prepare()
        }
        surface = recorder.surface
        val version = IntArray(2)
        check(eglInitialize(display, version, 0, version, 1))
        lifetime.initialized()
        val attrs = intArrayOf(EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, 0x3142, 1, EGL_NONE)
        val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
        val count = IntArray(1)
        check(eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) && count[0] > 0)
        context = eglCreateContext(display, configs[0], EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE), 0)
        check(context != EGL_NO_CONTEXT)
        window = eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL_NONE), 0)
        check(window != EGL_NO_SURFACE && eglMakeCurrent(display, window, window, context))
        bound = true
        glViewport(0, 0, size.width, size.height)
        // No fixed-function state or default texture object. The private context owns all
        // resources, including partially compiled shaders, until eglDestroyContext.
        val program = glCreateProgram()
        val ok = IntArray(1)
        fun attach(type: Int, source: String) {
            val shader = glCreateShader(type)
            glShaderSource(shader, source)
            glCompileShader(shader)
            glGetShaderiv(shader, GL_COMPILE_STATUS, ok, 0)
            check(ok[0] == GL_TRUE) { "clip shader $type" }
            glAttachShader(program, shader)
            glDeleteShader(shader)
        }
        attach(GL_VERTEX_SHADER, """
            attribute vec2 position;
            attribute vec2 coord;
            varying highp vec2 uv;
            void main() { gl_Position = vec4(position, 0.0, 1.0); uv = coord; }
        """.trimIndent())
        attach(GL_FRAGMENT_SHADER, """
            precision mediump float;
            varying highp vec2 uv;
            uniform sampler2D frame;
            void main() { gl_FragColor = texture2D(frame, uv); }
        """.trimIndent())
        glBindAttribLocation(program, 0, "position")
        glBindAttribLocation(program, 1, "coord")
        glLinkProgram(program)
        glGetProgramiv(program, GL_LINK_STATUS, ok, 0)
        check(ok[0] == GL_TRUE) { "clip link" }
        glUseProgram(program)
        glEnableVertexAttribArray(0)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, vertices)
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 0, texture)
        glActiveTexture(GL_TEXTURE0)
        glGenTextures(1, ok, 0)
        check(ok[0] != 0)
        glBindTexture(GL_TEXTURE_2D, ok[0])
        glUniform1i(glGetUniformLocation(program, "frame"), 0)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        verifyGl("setup")
        recorder.start()
        started = true
    }

    private fun verifyGl(stage: String) {
        val code = glGetError()
        check(code == GL_NO_ERROR) {
            "encoder $stage GL=$code".also { com.sole.cinevault.glasses.GlassesTrace.event(it) }
        }
    }

    fun draw(bitmap: Bitmap, captureNs: Long = System.nanoTime()) {
        check(!failed)
        if (first) GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        else GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, bitmap)
        verifyGl("upload")
        first = false
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        // Timestamp the acquisition, not the end of a variable-duration composite.
        // MediaRecorder owns pause removal. Unsupported EGL drivers keep automatic timestamps.
        android.opengl.EGLExt.eglPresentationTimeANDROID(display, window, captureNs)
        verifyGl("draw")
        check(eglSwapBuffers(display, window)) {
            "encoder swap EGL=${eglGetError()}".also { com.sole.cinevault.glasses.GlassesTrace.event(it) }
        }
    }

    fun pause(paused: Boolean) = if (paused) recorder.pause() else recorder.resume()

    override fun close() = lifetime.close(
        stop = { if (started) recorder.stop() },
        egl = {
            if (bound) eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
            if (window != EGL_NO_SURFACE) eglDestroySurface(display, window)
            if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context)
            eglReleaseThread()
            eglTerminate(display)
        },
        release = {
            try { surface?.release() } finally { recorder.release() }
        },
    )
}
