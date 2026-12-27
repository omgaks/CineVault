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
 * step, the glasses' fit, Eye Swap, screen size and subtitles, stays exactly as it was. The brightness
 * detail comes from [HalfSbsTable]: the surrounding 4 x 5 pixels decide which small filter applies. Colour is
 * interpolated as before. Neither depth nor position changes. SDR only.
 */
@OptIn(UnstableApi::class)
internal class HalfSbsRebuildEffect : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("3D detail rebuild needs SDR")
        return RebuildProgram()
    }
}

@OptIn(UnstableApi::class)
private class RebuildProgram : BaseGlShaderProgram(false, 1) {
    private val program = try { GlProgram(VERTEX, FRAGMENT) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
    private val table: Int
    private var texel = floatArrayOf(1f / 1920f, 1f / 1080f)

    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        val bytes = Base64.decode(HalfSbsTable.BASE64, Base64.DEFAULT)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        table = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, table)
        for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER))
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_NEAREST)
        for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T))
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, HalfSbsTable.WEIGHTS / 4, HalfSbsTable.PLACES, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() })
        try { GlUtil.checkGlError() } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth < 4 || inputWidth % 2 != 0 || inputHeight <= 0) throw VideoFrameProcessingException("Invalid packed frame")
        texel = floatArrayOf(1f / inputWidth, 1f / inputHeight)
        com.sole.cinevault.glasses.GlassesTrace.event("3d detail rebuild input=${inputWidth}x$inputHeight output=${inputWidth * 2}x$inputHeight")
        return Size(inputWidth * 2, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setSamplerTexIdUniform("uTable", table, 1)
            program.setFloatsUniform("uTexel", texel)
            program.setFloatUniform("uScale", HalfSbsTable.SCALE)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            GlUtil.deleteTexture(table)
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        // The same steps as tools/stereovision/fit.py (patch, kind_of_place, rebuild).
        const val FRAGMENT = """
            precision highp float;
            uniform sampler2D uTexSampler;
            uniform sampler2D uTable;
            uniform vec2 uTexel;
            uniform float uScale;
            varying vec2 vTexSamplingCoord;
            vec2 lo, hi, centre;
            float way;
            // Column i (0 far .. 3 near side) and row j (0..4) around the pixel, never outside this eye.
            vec3 px(float i, float j) {
                // Back to the film's own 8-bit step: reading exactly on a pixel can be off by a hair, differently
                // in each half of the frame, and equal eyes must come out equal.
                return floor(texture2D(uTexSampler, clamp((centre + vec2(way * (i - 2.0), j - 2.0)) * uTexel, lo, hi)).rgb * 255.0 + 0.5) / 255.0;
            }
            float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
            vec4 weights(float place, float n) {
                return texture2D(uTable, vec2((n + 0.5) / 5.0, (place + 0.5) / 144.0));
            }
            void main() {
                float eye = vTexSamplingCoord.x < 0.5 ? 0.0 : 0.5;
                lo = vec2(eye, 0.0) + 0.5 * uTexel;
                hi = vec2(eye + 0.5, 1.0) - 0.5 * uTexel;
                vec2 at = vTexSamplingCoord / uTexel;
                centre = floor(at) + 0.5;
                way = at.x < centre.x ? 1.0 : -1.0;
                vec3 a = px(0.0, 2.0), b = px(1.0, 2.0), c = px(2.0, 2.0), d = px(3.0, 2.0);
                vec4 r0 = vec4(luma(px(0.0, 0.0)), luma(px(1.0, 0.0)), luma(px(2.0, 0.0)), luma(px(3.0, 0.0)));
                vec4 r1 = vec4(luma(px(0.0, 1.0)), luma(px(1.0, 1.0)), luma(px(2.0, 1.0)), luma(px(3.0, 1.0)));
                vec4 r2 = vec4(luma(a), luma(b), luma(c), luma(d));
                vec4 r3 = vec4(luma(px(0.0, 3.0)), luma(px(1.0, 3.0)), luma(px(2.0, 3.0)), luma(px(3.0, 3.0)));
                vec4 r4 = vec4(luma(px(0.0, 4.0)), luma(px(1.0, 4.0)), luma(px(2.0, 4.0)), luma(px(3.0, 4.0)));
                // Catmull-Rom three quarters of the way from b to c: what the film gets without this pass.
                vec3 base = b + 0.375 * (c - a + 0.75 * (2.0 * a - 5.0 * b + 4.0 * c - d + 0.75 * (3.0 * (b - c) + d - a)));
                float flatY = luma(base);
                // Direction, strength and clearness of the edge here. A file column is two picture pixels wide.
                vec2 gx1 = vec2(r1.z - r1.x, r1.w - r1.y) * 0.25, gy1 = vec2(r2.y - r0.y, r2.z - r0.z) * 0.5;
                vec2 gx2 = vec2(r2.z - r2.x, r2.w - r2.y) * 0.25, gy2 = vec2(r3.y - r1.y, r3.z - r1.z) * 0.5;
                vec2 gx3 = vec2(r3.z - r3.x, r3.w - r3.y) * 0.25, gy3 = vec2(r4.y - r2.y, r4.z - r2.z) * 0.5;
                vec2 w = vec2(1.0, 2.0) / 16.0;
                float xx = dot(w, gx1 * gx1 + 2.0 * gx2 * gx2 + gx3 * gx3);
                float yy = dot(w, gy1 * gy1 + 2.0 * gy2 * gy2 + gy3 * gy3);
                float xy = dot(w, gx1 * gy1 + 2.0 * gx2 * gy2 + gx3 * gy3);
                float disc = sqrt((xx - yy) * (xx - yy) + 4.0 * xy * xy);
                float l1 = sqrt((xx + yy + disc) * 0.5), l2 = sqrt(max((xx + yy - disc) * 0.5, 0.0));
                float angle = disc > 0.0 ? 0.5 * atan(2.0 * xy, xx - yy) / 3.14159265 : 0.0;
                angle = min(floor(fract(angle) * 12.0), 11.0);
                float clear = (l1 - l2) / (l1 + l2 + 0.000001);
                float place = angle * 12.0 + 3.0 * (step(0.0025, l1) + step(0.008, l1) + step(0.025, l1)) + step(0.25, clear) + step(0.5, clear);
                float v = dot(weights(place, 0.0) * 255.0 - 128.0, r0 - flatY) + dot(weights(place, 1.0) * 255.0 - 128.0, r1 - flatY)
                    + dot(weights(place, 2.0) * 255.0 - 128.0, r2 - flatY) + dot(weights(place, 3.0) * 255.0 - 128.0, r3 - flatY)
                    + dot(weights(place, 4.0) * 255.0 - 128.0, r4 - flatY);
                float y = flatY + v * uScale / 127.0;
                // It may pass the six nearest pixels by a little, where lost contrast lives, never far: no halo.
                float least = min(min(min(r1.y, r1.z), min(r2.y, r2.z)), min(r3.y, r3.z));
                float most = max(max(max(r1.y, r1.z), max(r2.y, r2.z)), max(r3.y, r3.z));
                float spare = 0.15 * (most - least);
                y = clamp(y, least - spare, most + spare);
                gl_FragColor = vec4(clamp(base + y - flatY, 0.0, 1.0), 1.0);
            }
        """
    }
}
