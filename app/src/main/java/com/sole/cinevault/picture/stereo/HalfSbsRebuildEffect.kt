package com.sole.cinevault.picture.stereo

import android.content.Context
import android.opengl.GLES20
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.nio.ByteBuffer

/**
 * StereoVision Advanced, experimental and off by default: rebuilds the columns a Half side-by-side film
 * dropped, each eye from its own pixels only.
 *
 * It turns the packed frame from Half into Full side by side (twice as wide, same rows), so every later
 * step, the glasses' fit, Eye Swap, screen size and subtitles, stays exactly as it was. Neither depth nor
 * position changes. SDR only. [onFrame] is told the time of each frame really drawn. [tier] is asked before every
 * frame, on the GPU thread, so a lighter tier takes over between two frames without restarting the film.
 */
@OptIn(UnstableApi::class)
internal class HalfSbsRebuildEffect(
    private val tier: () -> StereoTier = { StereoTier.BALANCED }, private val onFrame: (Long) -> Unit = {},
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("3D detail rebuild needs SDR")
        return RebuildProgram(tier, onFrame)
    }
}

@OptIn(UnstableApi::class)
private class RebuildProgram(private val tier: () -> StereoTier, private val onFrame: (Long) -> Unit) : BaseGlShaderProgram(false, 1) {
    private var now = tier()
    private var gl = try { HalfSbsGl(now) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
    private var width = 0
    private var height = 0
    private val clock = com.sole.cinevault.picture.LiveGpuClock(com.sole.cinevault.picture.LiveGpuTiming.Part.REBUILD)

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth < 4 || inputWidth % 2 != 0 || inputHeight <= 0) throw VideoFrameProcessingException("Invalid packed frame")
        width = inputWidth
        height = inputHeight
        try { gl.resize(inputWidth, inputHeight) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        com.sole.cinevault.glasses.GlassesTrace.event("3d detail rebuild tier=${now.name.lowercase()} input=${inputWidth}x$inputHeight output=${inputWidth * 2}x$inputHeight")
        return Size(inputWidth * 2, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val wanted = tier()
            if (wanted != now) {
                val next = HalfSbsGl(wanted).apply { resize(width, height) }
                gl.release()
                gl = next
                now = wanted
            }
            clock.begin()
            gl.draw(inputTexId)
            clock.end()
        } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e, presentationTimeUs) }
        onFrame(presentationTimeUs)
    }

    override fun release() {
        super.release()
        clock.release()
        try { gl.release() } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
    }
}

/**
 * The GPU passes. The film, the device check and the device tests all run this same class.
 *
 * LITE is one pass: six neighbouring columns of the film with fixed weights, no table, no extra target.
 *
 * BALANCED is two. First the brightness of four neighbouring columns is packed into each texel, with spare
 * windows at the edges so that none ever holds a column of the other eye. Then the picture: four windows (the row
 * itself six columns wide, the rows above and below four), one blended read of a 5 x 20 map that says how much of
 * three fixed filters this kind of edge needs, and two colours. No angle, root or branch per filter is needed.
 */
@OptIn(UnstableApi::class)
internal class HalfSbsGl(private val tier: StereoTier) {
    private val pack = if (tier == StereoTier.BALANCED) GlProgram(VERTEX, PACK) else null
    private val rebuild = GlProgram(VERTEX, if (tier == StereoTier.BALANCED) BALANCED else LITE)
    private var map = 0
    private var luma = 0
    private var target = 0
    private var width = 0
    private var height = 0

    init {
        for (p in listOfNotNull(pack, rebuild))
            p.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        if (pack != null) {
            val bytes = Base64.decode(HalfSbsTable.BASE64, Base64.DEFAULT)
            map = texture(HalfSbsTable.GRID, HalfSbsTable.GRID * HalfSbsTable.SLICES, ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() })
        }
    }

    /** [w] x [h] is the packed film frame. The output is 2[w] x [h]. */
    fun resize(w: Int, h: Int) {
        if (w == width && h == height) return
        dropTarget()
        width = w
        height = h
        if (pack != null) {
            luma = texture(w + SPARE, h, null)
            target = GlUtil.createFboForTexture(luma)
        }
    }

    /** Draws into the framebuffer and viewport that are bound now, and leaves both bound. */
    fun draw(film: Int) {
        val texel = floatArrayOf(1f / width, 1f / height)
        if (pack != null) {
            val bound = IntArray(1)
            val port = IntArray(4)
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, bound, 0)
            GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, port, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
            GLES20.glViewport(0, 0, width + SPARE, height)
            // The old content isn't needed: this saves a tile-based GPU from loading it.
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            pack.use()
            pack.setSamplerTexIdUniform("uFilm", film, 0)
            pack.setFloatsUniform("uTexel", texel)
            pack.bindAttributesAndUniforms()
            readExactly(1)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bound[0])
            GLES20.glViewport(port[0], port[1], port[2], port[3])
        }
        rebuild.use()
        rebuild.setSamplerTexIdUniform("uFilm", film, 0)
        if (pack != null) {
            rebuild.setSamplerTexIdUniform("uLuma", luma, 1)
            rebuild.setSamplerTexIdUniform("uMap", map, 2)
        }
        rebuild.setFloatsUniform("uTexel", texel)
        rebuild.bindAttributesAndUniforms()
        // The film and its brightness exactly; the map (unit 2) stays blended, that is its point.
        readExactly(if (pack != null) 2 else 1)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    /**
     * Media3 sets every texture it binds to blended reading. Blending on a pixel's centre can be off by a hair,
     * differently in each half of the frame, and equal eyes must come out equal.
     */
    private fun readExactly(units: Int) {
        for (unit in 0 until units) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    fun release() {
        dropTarget()
        if (map != 0) GlUtil.deleteTexture(map)
        map = 0
        pack?.delete()
        rebuild.delete()
    }

    private fun dropTarget() {
        if (target != 0) GlUtil.deleteFbo(target)
        if (luma != 0) GlUtil.deleteTexture(luma)
        target = 0
        luma = 0
    }

    private fun texture(w: Int, h: Int, data: ByteBuffer?): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER))
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_LINEAR)
        for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T))
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, data)
        GlUtil.checkGlError()
        return ids[0]
    }

    internal companion object {
        /** Extra windows, three per eye: one before its first column and two after its last. */
        const val SPARE = 6

        const val VERTEX = """
            attribute vec4 aFramePosition;
            varying highp vec2 vAt;
            void main() {
                gl_Position = aFramePosition;
                vAt = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        // Positions need full precision. Brightness and colour don't: half precision is where phone GPUs are fast,
        // and the device check compares the result with the reference before any film is trusted to it.
        const val PACK = """
            precision mediump float;
            uniform sampler2D uFilm;
            uniform highp vec2 uTexel;
            varying highp vec2 vAt;
            highp float columns, first;
            float luma(highp float column) {
                return dot(texture2D(uFilm, vec2((clamp(column, first, first + columns - 1.0) + 0.5) * uTexel.x, vAt.y)).rgb, vec3(0.2126, 0.7152, 0.0722));
            }
            void main() {
                columns = floor(0.5 / uTexel.x + 0.5);
                highp float x = floor(vAt.x * (2.0 * columns + 6.0));
                highp float right = step(columns + 3.0, x);
                first = right * columns;
                highp float c = first + x - right * (columns + 3.0) - 1.0;
                gl_FragColor = vec4(luma(c - 2.0), luma(c - 1.0), luma(c), luma(c + 1.0));
            }
        """

        // The same steps as tools/stereovision/fit.py and HalfSbsReference.kt. Columns are counted from the far side
        // (-3) to the near side (2) of the pixel, so the two pixels of a film column are mirror images.
        const val BALANCED = """
            precision mediump float;
            uniform sampler2D uFilm;
            uniform sampler2D uLuma;
            uniform sampler2D uMap;
            uniform highp vec2 uTexel;
            varying highp vec2 vAt;
            highp float columns, first, way, column, line;
            vec4 window(highp float k, highp float j) {
                vec4 v = texture2D(uLuma, vec2((k + 0.5) / (2.0 * columns + 6.0), clamp((line + j) * uTexel.y, 0.5 * uTexel.y, 1.0 - 0.5 * uTexel.y)));
                return way > 0.0 ? v : v.wzyx;
            }
            vec3 film(highp float i) {
                return texture2D(uFilm, vec2(clamp(column + way * i, first, first + columns - 1.0) + 0.5, line) * uTexel).rgb;
            }
            void main() {
                columns = floor(0.5 / uTexel.x + 0.5);
                highp float right = vAt.x < 0.5 ? 0.0 : 1.0;
                first = right * columns;
                highp vec2 at = vAt / uTexel;
                column = floor(at.x);
                line = floor(at.y) + 0.5;
                way = at.x < column + 0.5 ? 1.0 : -1.0;
                highp float k = column + 3.0 * right + (way > 0.0 ? 1.0 : 2.0);
                vec4 far = window(k - way, 0.0), near = window(k + way, 0.0), above = window(k, -1.0), below = window(k, 1.0);
                // Catmull-Rom three quarters of the way to this pixel: what the film gets without this pass.
                float plain = dot(vec4(far.yzw, near.z), vec4(-0.0234375, 0.2265625, 0.8671875, -0.0703125));
                // How the brightness changes here, times 16 to stay clear of half precision's small end.
                vec2 across = (near.yz - far.yz) * 4.0, down = (below.yz - above.yz) * 8.0, share = vec2(0.33333333, 0.66666667);
                float xx = dot(share, across * across), yy = dot(share, down * down), xy = dot(share, across * down), energy = xx + yy;
                float y = plain;
                if (energy >= ${HalfSbsTable.STEP0}) {
                    float slice = step(${HalfSbsTable.STEP1}, energy) + step(${HalfSbsTable.STEP2}, energy) + step(${HalfSbsTable.STEP3}, energy);
                    highp vec2 place = vec2(xx - yy, 2.0 * xy) / energy * 2.0 + 2.5;
                    vec3 need = (texture2D(uMap, vec2(place.x / 5.0, (slice * 5.0 + place.y) / 20.0)).rgb * 255.0 - 128.0) * ${HalfSbsTable.SCALE};
                    vec4 a = above - plain, b = below - plain, f = far - plain;
                    vec2 n = near.zw - plain;
                    y += dot(need, vec3(${HalfSbsTable.FILTERS}));
                }
                // It may pass the six nearest pixels by a little, where lost contrast lives, never far: no halo.
                vec2 low = min(min(above.yz, below.yz), far.zw), high = max(max(above.yz, below.yz), far.zw);
                float least = min(low.x, low.y), most = max(high.x, high.y), spare = 0.15 * (most - least);
                y = clamp(y, least - spare, most + spare);
                // Colour from the two nearest pixels, more from the one whose brightness fits: it stays inside its edge.
                vec2 fit = vec2(0.25, 0.75) / (abs(far.zw - y) + 0.02);
                vec3 colour = mix(film(-1.0), film(0.0), fit.y / (fit.x + fit.y));
                gl_FragColor = vec4(colour + y - dot(colour, vec3(0.2126, 0.7152, 0.0722)), 1.0);
            }
        """

        const val LITE = """
            precision mediump float;
            uniform sampler2D uFilm;
            uniform highp vec2 uTexel;
            varying highp vec2 vAt;
            highp float columns, first, way, column;
            vec3 film(highp float i) {
                return texture2D(uFilm, vec2((clamp(column + way * i, first, first + columns - 1.0) + 0.5) * uTexel.x, vAt.y)).rgb;
            }
            void main() {
                columns = floor(0.5 / uTexel.x + 0.5);
                first = vAt.x < 0.5 ? 0.0 : columns;
                highp float x = vAt.x / uTexel.x;
                column = floor(x);
                way = x < column + 0.5 ? 1.0 : -1.0;
                vec3 a = film(-2.0), b = film(-1.0), c = film(0.0), d = film(1.0);
                vec3 v = ${HalfSbsTable.LITE};
                vec3 low = min(b, c), high = max(b, c), spare = 0.15 * (max(high, max(a, d)) - min(low, min(a, d)));
                gl_FragColor = vec4(clamp(v, low - spare, high + spare), 1.0);
            }
        """
    }
}
