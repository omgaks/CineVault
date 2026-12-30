package com.sole.cinevault.picture

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Anime enlargement to the screen's size: AMD FidelityFX FSR 1.0's edge-following step (EASU).
 *
 * It replaced a plain enlargement followed by an Anime4K-style sharpen, which was further from the
 * full-size drawing in every test and read the film 26 times per pixel instead of 12
 * (tools/prism/scale_bench.py). It doesn't sharpen: the picture pass before it does that, once,
 * so the Sharpness slider works while a film is being enlarged. SDR only.
 */
@OptIn(UnstableApi::class)
class PictureEnlargeEffect(
    private val targetWidth: Int,
    private val targetHeight: Int,
) : GlEffect {
    init {
        require(targetWidth > 0 && targetHeight > 0)
        require(targetWidth % 2 == 0 && targetHeight % 2 == 0)
        require(targetWidth <= 3840 && targetHeight <= 2160)
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("Anime enlargement does not support HDR video")
        return EnlargeProgram(targetWidth, targetHeight)
    }
}

@OptIn(UnstableApi::class)
private class EnlargeProgram(
    private val targetWidth: Int,
    private val targetHeight: Int,
) : BaseGlShaderProgram(false, 1) {
    private val glProgram = try {
        GlProgram(VERTEX, FRAGMENT)
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    private var sourceTexel = floatArrayOf(1f / 1920f, 1f / 1080f)

    init {
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth <= 0 || inputHeight <= 0) {
            throw VideoFrameProcessingException("Invalid source dimensions")
        }
        sourceTexel = floatArrayOf(1f / inputWidth, 1f / inputHeight)
        return Size(targetWidth, targetHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform("uTexel", sourceTexel)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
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
        // Adapted from ffx_fsr1.h, FsrEasuF, revision a21ffb8 (MIT).
        // Copyright (c) 2021 Advanced Micro Devices, Inc. See assets/licenses/FidelityFX-FSR.txt.
        // Changes: OpenGL ES 2.0 reads single pixels instead of gathers, and exact divisions
        // replace the bit-trick approximations. Pixel names follow the original:
        //      b c
        //    e f g h
        //    i j k l
        //      n o
        const val FRAGMENT = """
            precision highp float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexel;
            varying vec2 vTexSamplingCoord;
            vec2 base;
            vec2 at;
            vec2 dir = vec2(0.0);
            float len = 0.0;
            vec3 sum = vec3(0.0);
            float weight = 0.0;
            vec3 px(float x, float y) {
                return texture2D(uTexSampler, clamp((base + vec2(x, y) + 0.5) * uTexel, 0.5 * uTexel, 1.0 - 0.5 * uTexel)).rgb;
            }
            float luma2(vec3 c) { return c.b * 0.5 + (c.r * 0.5 + c.g); }
            // Direction and strength of the edge around one of the four nearest pixels (c).
            void edge(float w, float a, float b, float c, float d, float e) {
                float dx = d - b, dy = e - a;
                float mx = max(abs(d - c), abs(c - b)), my = max(abs(e - c), abs(c - a));
                float lx = mx > 0.0 ? min(abs(dx) / mx, 1.0) : 0.0, ly = my > 0.0 ? min(abs(dy) / my, 1.0) : 0.0;
                dir += vec2(dx, dy) * w;
                len += (lx * lx + ly * ly) * w;
            }
            // One pixel through a Lanczos-like kernel turned and stretched along the edge.
            void tap(vec2 offset, vec2 stretch, float lobe, float limit, vec3 c) {
                vec2 o = offset - at;
                vec2 v = vec2(o.x * dir.x + o.y * dir.y, o.y * dir.x - o.x * dir.y) * stretch;
                float d2 = min(dot(v, v), limit), p = 0.4 * d2 - 1.0, q = lobe * d2 - 1.0;
                float w = (1.5625 * p * p - 0.5625) * q * q;
                sum += c * w;
                weight += w;
            }
            void main() {
                vec2 pos = vTexSamplingCoord / uTexel - 0.5;
                base = floor(pos);
                at = pos - base;
                vec3 b = px(0.0, -1.0), c = px(1.0, -1.0);
                vec3 e = px(-1.0, 0.0), f = px(0.0, 0.0), g = px(1.0, 0.0), h = px(2.0, 0.0);
                vec3 i = px(-1.0, 1.0), j = px(0.0, 1.0), k = px(1.0, 1.0), l = px(2.0, 1.0);
                vec3 n = px(0.0, 2.0), o = px(1.0, 2.0);
                float fl = luma2(f), gl = luma2(g), jl = luma2(j), kl = luma2(k);
                edge((1.0 - at.x) * (1.0 - at.y), luma2(b), luma2(e), fl, gl, jl);
                edge(at.x * (1.0 - at.y), luma2(c), fl, gl, luma2(h), kl);
                edge((1.0 - at.x) * at.y, fl, luma2(i), jl, kl, luma2(n));
                edge(at.x * at.y, gl, jl, kl, luma2(l), luma2(o));
                float size = dot(dir, dir);
                dir = size < 1.0 / 32768.0 ? vec2(1.0, 0.0) : dir / sqrt(size);
                len = len * 0.5;
                len = len * len;
                float diagonal = 1.0 / max(abs(dir.x), abs(dir.y));
                vec2 stretch = vec2(1.0 + (diagonal - 1.0) * len, 1.0 - 0.5 * len);
                float lobe = 0.5 - 0.29 * len, limit = 1.0 / lobe;
                tap(vec2(0.0, -1.0), stretch, lobe, limit, b);
                tap(vec2(1.0, -1.0), stretch, lobe, limit, c);
                tap(vec2(-1.0, 0.0), stretch, lobe, limit, e);
                tap(vec2(0.0, 0.0), stretch, lobe, limit, f);
                tap(vec2(1.0, 0.0), stretch, lobe, limit, g);
                tap(vec2(2.0, 0.0), stretch, lobe, limit, h);
                tap(vec2(-1.0, 1.0), stretch, lobe, limit, i);
                tap(vec2(0.0, 1.0), stretch, lobe, limit, j);
                tap(vec2(1.0, 1.0), stretch, lobe, limit, k);
                tap(vec2(2.0, 1.0), stretch, lobe, limit, l);
                tap(vec2(0.0, 2.0), stretch, lobe, limit, n);
                tap(vec2(1.0, 2.0), stretch, lobe, limit, o);
                // Never beyond the four nearest pixels, so no halo.
                gl_FragColor = vec4(clamp(sum / weight, min(min(f, g), min(j, k)), max(max(f, g), max(j, k))), 1.0);
            }
        """
    }
}
