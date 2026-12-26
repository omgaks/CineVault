package com.sole.cinevault.glasses.display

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

/** Final SDR output pass: the same flat frame for both eyes, or one half of a top/bottom frame for each. */
@OptIn(UnstableApi::class)
internal class MonoEyeVideoEffect(private val topBottom: Boolean = false) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("Mono eye output requires verified SDR")
        return MonoEyeProgram(topBottom)
    }
}

@OptIn(UnstableApi::class)
private class MonoEyeProgram(private val topBottom: Boolean) : BaseGlShaderProgram(false, 1) {
    private val program = try {
        GlProgram(VERTEX, FRAGMENT)
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    init {
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
    }

    private val scaledContent = FloatArray(2)
    private val pan = FloatArray(2)
    private var sourceHalfTexelY = 0f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth <= 0 || inputHeight <= 0 || (topBottom && inputHeight < 2)) {
            throw VideoFrameProcessingException("Invalid mono frame dimensions")
        }
        // Keep the eye boundary fixed even for portrait and ultrawide sources.
        val eyeAspect = ExternalViewportSessionState.outputAspect.coerceIn(1f, 3f)
        sourceHalfTexelY = 0.5f / inputHeight
        val height = if (topBottom) maxOf(inputHeight / 2, (inputWidth / eyeAspect).toInt()) else inputHeight
        val (width, packedHeight) = PackedEyeGeometry.packedOutputSize(height, eyeAspect)
        return Size(width, packedHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            val viewport = ExternalViewportSessionState.gpuTransform()
            val screenScale = viewport.scale
            val ratio = if (ExternalViewportSessionState.stretch) 1f else ExternalViewportSessionState.eyeAspect / ExternalViewportSessionState.outputAspect
            pan[0] = viewport.panX
            pan[1] = -viewport.panY
            program.setFloatUniform("uTopBottom", if (topBottom) 1f else 0f)
            program.setFloatUniform("uSwapEyes", if (topBottom && com.sole.cinevault.glasses.stereo.StereoModePrefs.swapTopBottomEyes) 1f else 0f)
            program.setFloatUniform("uHalfTexelY", sourceHalfTexelY)
            program.setFloatsUniform("uPan", pan)
            scaledContent[0] = minOf(1f, ratio) * screenScale
            scaledContent[1] = minOf(1f, 1f / ratio) * screenScale
            program.setFloatsUniform("uContentScale", scaledContent)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX = """
            attribute vec4 aFramePosition;
            varying vec2 uv;
            void main() {
                gl_Position = aFramePosition;
                uv = aFramePosition.xy * 0.5 + 0.5;
            }
        """
        const val FRAGMENT = """
            precision highp float;
            uniform sampler2D uTexSampler;
            uniform vec2 uContentScale;
            uniform vec2 uPan;
            uniform float uTopBottom;
            uniform float uSwapEyes;
            uniform float uHalfTexelY;
            varying vec2 uv;
            vec3 row(float x, float y, float start) {
                return texture2D(uTexSampler, vec2(x, clamp(y, start + uHalfTexelY, start + 0.5 - uHalfTexelY))).rgb;
            }
            // PRISM-07: a Half top/bottom eye has half its rows, so they are rebuilt with
            // Catmull-Rom inside that eye, never beyond the two nearest rows (no ringing, no leak).
            vec3 cubicRows(vec2 p, float start) {
                float t = 2.0 * uHalfTexelY, y = p.y / t - 0.5, f = fract(y), c = (floor(y) + 0.5) * t;
                vec3 a = row(p.x, c - t, start), b = row(p.x, c, start);
                vec3 d = row(p.x, c + t, start), e = row(p.x, c + 2.0 * t, start);
                return clamp(b + 0.5 * f * (d - a + f * (2.0 * a - 5.0 * b + 4.0 * d - e + f * (3.0 * (b - d) + e - a))),
                    min(b, d), max(b, d));
            }
            void main() {
                vec2 eyeUv = vec2(fract(uv.x * 2.0), uv.y);
                vec2 sourceUv = (eyeUv - 0.5 - uPan) / uContentScale + 0.5;
                if (any(lessThan(sourceUv, vec2(0.0))) || any(greaterThan(sourceUv, vec2(1.0)))) {
                    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                } else {
                    if (uTopBottom > 0.5) {
                        float eyeStart = (uv.x < 0.5) != (uSwapEyes > 0.5) ? 0.5 : 0.0;
                        gl_FragColor = vec4(cubicRows(vec2(sourceUv.x, sourceUv.y * 0.5 + eyeStart), eyeStart), 1.0);
                    } else {
                        gl_FragColor = texture2D(uTexSampler, sourceUv);
                    }
                }
            }
        """
    }
}
