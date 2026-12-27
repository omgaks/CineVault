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
 * position changes. SDR only. [onFrame] is told the time of each frame really drawn.
 */
@OptIn(UnstableApi::class)
internal class HalfSbsRebuildEffect(private val onFrame: (Long) -> Unit = {}) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("3D detail rebuild needs SDR")
        return RebuildProgram(onFrame)
    }
}

@OptIn(UnstableApi::class)
private class RebuildProgram(private val onFrame: (Long) -> Unit) : BaseGlShaderProgram(false, 1) {
    private val gl = try { HalfSbsGl() } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth < 4 || inputWidth % 2 != 0 || inputHeight <= 0) throw VideoFrameProcessingException("Invalid packed frame")
        try { gl.resize(inputWidth, inputHeight) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        com.sole.cinevault.glasses.GlassesTrace.event("3d detail rebuild input=${inputWidth}x$inputHeight output=${inputWidth * 2}x$inputHeight")
        return Size(inputWidth * 2, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try { gl.draw(inputTexId) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e, presentationTimeUs) }
        onFrame(presentationTimeUs)
    }

    override fun release() {
        super.release()
        try { gl.release() } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
    }
}

/**
 * The two GPU passes. The film, the device check and the device tests all run this same class.
 *
 * 1. Brightness, four neighbouring columns per texel, one texel more per eye than it has columns, so that a
 *    window at the edge of one eye never holds a column of the other.
 * 2. The picture: five windows, five table texels (none where the picture is flat) and two colours.
 *
 * Reading the brightness packed gives the same picture as twenty single reads (tools/stereovision/passes.py).
 */
@OptIn(UnstableApi::class)
internal class HalfSbsGl {
    private val pack = GlProgram(VERTEX, PACK)
    private val rebuild = GlProgram(VERTEX, REBUILD)
    private var table = 0
    private var luma = 0
    private var target = 0
    private var width = 0
    private var height = 0

    init {
        for (p in listOf(pack, rebuild))
            p.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        val bytes = Base64.decode(HalfSbsTable.BASE64, Base64.DEFAULT)
        table = texture(HalfSbsTable.WEIGHTS / 4, HalfSbsTable.PLACES, ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() })
    }

    /** [w] x [h] is the packed film frame. The output is 2[w] x [h]. */
    fun resize(w: Int, h: Int) {
        if (w == width && h == height && luma != 0) return
        dropTarget()
        width = w
        height = h
        luma = texture(w + 2, h, null)
        target = GlUtil.createFboForTexture(luma)
    }

    /** Draws into the framebuffer and viewport that are bound now, and leaves both bound. */
    fun draw(film: Int) {
        val bound = IntArray(1)
        val port = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, bound, 0)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, port, 0)
        val texel = floatArrayOf(1f / width, 1f / height)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
        GLES20.glViewport(0, 0, width + 2, height)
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
        rebuild.use()
        rebuild.setSamplerTexIdUniform("uFilm", film, 0)
        rebuild.setSamplerTexIdUniform("uLuma", luma, 1)
        rebuild.setSamplerTexIdUniform("uTable", table, 2)
        rebuild.setFloatsUniform("uTexel", texel)
        rebuild.setFloatUniform("uScale", HalfSbsTable.SCALE)
        rebuild.bindAttributesAndUniforms()
        readExactly(3)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    /**
     * Media3 sets every texture it binds to blended reading. A brightness or a filter number that is off by one
     * step at a hard edge can pick another filter, so the bound textures are set back before each draw.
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
        if (table != 0) GlUtil.deleteTexture(table)
        table = 0
        pack.delete()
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
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_NEAREST)
        for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T))
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, data)
        GlUtil.checkGlError()
        return ids[0]
    }

    internal companion object {
        const val VERTEX = """
            attribute vec4 aFramePosition;
            varying highp vec2 vAt;
            void main() {
                gl_Position = aFramePosition;
                vAt = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        const val PACK = """
            precision highp float;
            uniform sampler2D uFilm;
            uniform vec2 uTexel;
            varying highp vec2 vAt;
            float columns, first;
            float luma(float column) {
                vec3 c = texture2D(uFilm, vec2((clamp(column, first, first + columns - 1.0) + 0.5) * uTexel.x, vAt.y)).rgb;
                // Back to the film's own 8-bit step: reading exactly on a pixel can be off by a hair, differently
                // in each half of the frame, and equal eyes must come out equal.
                return dot(floor(c * 255.0 + 0.5) / 255.0, vec3(0.2126, 0.7152, 0.0722));
            }
            void main() {
                columns = floor(0.5 / uTexel.x + 0.5);
                float x = floor(vAt.x * (2.0 * columns + 2.0));
                float right = step(columns + 1.0, x);
                first = right * columns;
                float c = first + x - right * (columns + 1.0);
                gl_FragColor = vec4(luma(c - 2.0), luma(c - 1.0), luma(c), luma(c + 1.0));
            }
        """

        // The same steps as tools/stereovision/fit.py (patch, kind_of_place, rebuild) and HalfSbsReference.kt.
        const val REBUILD = """
            precision highp float;
            uniform sampler2D uFilm;
            uniform sampler2D uLuma;
            uniform sampler2D uTable;
            uniform vec2 uTexel;
            uniform float uScale;
            varying highp vec2 vAt;
            float window, way, first, columns;
            vec2 centre;
            // Brightness of columns -2 (far) .. 1 (near side) around the pixel, j rows away.
            vec4 row(float j) {
                vec4 v = texture2D(uLuma, vec2(window, clamp((centre.y + j) * uTexel.y, 0.5 * uTexel.y, 1.0 - 0.5 * uTexel.y)));
                // Stored numbers are rounded back to their 8-bit step.
                v = floor(v * 255.0 + 0.5) / 255.0;
                return way > 0.0 ? v : v.wzyx;
            }
            vec3 film(float i) {
                float x = clamp(centre.x + way * i, first + 0.5, first + columns - 0.5);
                return floor(texture2D(uFilm, vec2(x, centre.y) * uTexel).rgb * 255.0 + 0.5) / 255.0;
            }
            vec4 weights(float place, float n) {
                return floor(texture2D(uTable, vec2((n + 0.5) / 5.0, (place + 0.5) / 144.0)) * 255.0 + 0.5) - 128.0;
            }
            void main() {
                columns = floor(0.5 / uTexel.x + 0.5);
                float right = vAt.x < 0.5 ? 0.0 : 1.0;
                first = right * columns;
                vec2 at = vAt / uTexel;
                centre = floor(at) + 0.5;
                way = at.x < centre.x ? 1.0 : -1.0;
                window = (floor(at.x) + right + (way > 0.0 ? 0.0 : 1.0) + 0.5) / (2.0 * columns + 2.0);
                vec4 r0 = row(-2.0), r1 = row(-1.0), r2 = row(0.0), r3 = row(1.0), r4 = row(2.0);
                // Catmull-Rom three quarters of the way to this pixel: what the film gets without this pass.
                float plain = dot(r2, vec4(-0.0234375, 0.2265625, 0.8671875, -0.0703125));
                // Direction, strength and clearness of the edge here. A file column is two picture pixels wide.
                vec2 gx1 = (r1.zw - r1.xy) * 0.25, gy1 = (r2.yz - r0.yz) * 0.5;
                vec2 gx2 = (r2.zw - r2.xy) * 0.25, gy2 = (r3.yz - r1.yz) * 0.5;
                vec2 gx3 = (r3.zw - r3.xy) * 0.25, gy3 = (r4.yz - r2.yz) * 0.5;
                vec2 w = vec2(1.0, 2.0) / 16.0;
                float xx = dot(w, gx1 * gx1 + 2.0 * gx2 * gx2 + gx3 * gx3);
                float yy = dot(w, gy1 * gy1 + 2.0 * gy2 * gy2 + gy3 * gy3);
                float xy = dot(w, gx1 * gy1 + 2.0 * gx2 * gy2 + gx3 * gy3);
                float gap = sqrt((xx - yy) * (xx - yy) + 4.0 * xy * xy);
                float l1 = sqrt((xx + yy + gap) * 0.5);
                float y = plain;
                if (l1 >= 0.0025) {
                    float l2 = sqrt(max((xx + yy - gap) * 0.5, 0.0));
                    // Never exactly zero: some drivers answer atan(0, -x) with 0 instead of half a turn, and a level
                    // edge would get the filter for an upright one.
                    float slant = abs(2.0 * xy) < 0.00001 * gap ? 0.00001 * gap : 2.0 * xy;
                    float angle = gap > 0.0 ? 0.5 * atan(slant, xx - yy) / 3.14159265 : 0.0;
                    // Level and upright edges lie exactly between two groups. The nudge gives every GPU the same one.
                    angle = min(floor(mod(angle * 12.0 + 0.01, 12.0)), 11.0);
                    float clear = (l1 - l2) / (l1 + l2 + 0.000001);
                    float place = angle * 12.0 + 3.0 + 3.0 * (step(0.008, l1) + step(0.025, l1)) + step(0.25, clear) + step(0.5, clear);
                    y += (dot(weights(place, 0.0), r0 - plain) + dot(weights(place, 1.0), r1 - plain) + dot(weights(place, 2.0), r2 - plain)
                        + dot(weights(place, 3.0), r3 - plain) + dot(weights(place, 4.0), r4 - plain)) * uScale / 127.0;
                }
                // It may pass the six nearest pixels by a little, where lost contrast lives, never far: no halo.
                vec2 low = min(min(r1.yz, r2.yz), r3.yz), high = max(max(r1.yz, r2.yz), r3.yz);
                float least = min(low.x, low.y), most = max(high.x, high.y), spare = 0.15 * (most - least);
                y = clamp(y, least - spare, most + spare);
                // Colour from the two nearest pixels, more from the one whose brightness fits: it stays inside its edge.
                vec2 fit = vec2(0.25, 0.75) / (abs(r2.yz - y) + 0.02);
                vec3 colour = (film(-1.0) * fit.x + film(0.0) * fit.y) / (fit.x + fit.y);
                gl_FragColor = vec4(clamp(colour + y - dot(colour, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0), 1.0);
            }
        """
    }
}
