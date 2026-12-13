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

/** Final SDR output pass: one decoded mono frame, identical content in both eyes. */
@OptIn(UnstableApi::class)
internal class MonoEyeVideoEffect(private val topBottom: Boolean = false, private val sideBySide: Boolean = false) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("Mono eye output requires verified SDR")
        return MonoEyeProgram(topBottom, sideBySide)
    }
}

@OptIn(UnstableApi::class)
private class MonoEyeProgram(private val topBottom: Boolean, private val sideBySide: Boolean) : BaseGlShaderProgram(false, 1) {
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

    private var contentScale = floatArrayOf(1f, 1f)
    private val scaledContent = FloatArray(2)
    private val pan = FloatArray(2)
    private var sourceHalfTexelY = 0f
    private var sourceHalfTexelX = 0f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth <= 0 || inputHeight <= 0 || (topBottom && inputHeight < 2)) {
            throw VideoFrameProcessingException("Invalid mono frame dimensions")
        }
        sourceHalfTexelX = 0.5f / inputWidth
        if (sideBySide) {
            if (inputWidth < 2 || inputWidth % 2 != 0) throw VideoFrameProcessingException("Invalid SBS width")
            return Size(inputWidth, inputHeight)
        }
        // Keep the eye boundary fixed even for portrait and ultrawide sources.
        val aspect = if (topBottom) 16f / 9f else inputWidth.toFloat() / inputHeight
        val eyeAspect = 16f / 9f
        contentScale = floatArrayOf(
            minOf(1f, aspect / eyeAspect),
            minOf(1f, eyeAspect / aspect),
        )
        sourceHalfTexelY = 0.5f / inputHeight
        val height = (if (topBottom) maxOf(inputHeight / 2, (inputWidth / eyeAspect).toInt()) else inputHeight).coerceIn(2, 1080)
        val eyeWidth = ((height * eyeAspect).toInt() / 2 * 2).coerceAtLeast(2)
        return Size(eyeWidth * 2, height)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            val viewport = ExternalViewportSessionState.gpuTransform()
            val screenScale = if (topBottom) 1f else GlassesScreenSize.renderScale * viewport.scale
            pan[0] = if (topBottom) 0f else viewport.panX
            pan[1] = if (topBottom) 0f else -viewport.panY
            program.setFloatUniform("uSideBySide", if (sideBySide) 1f else 0f)
            program.setFloatUniform("uHalfTexelX", sourceHalfTexelX)
            program.setFloatUniform("uTopBottom", if (topBottom) 1f else 0f)
            program.setFloatUniform("uSwapEyes", if ((topBottom || sideBySide) && com.sole.cinevault.glasses.stereo.StereoModePrefs.swapTopBottomEyes) 1f else 0f)
            program.setFloatUniform("uHalfTexelY", sourceHalfTexelY)
            program.setFloatsUniform("uPan", pan)
            scaledContent[0] = contentScale[0] * screenScale
            scaledContent[1] = contentScale[1] * screenScale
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
            uniform float uSideBySide;
            uniform float uHalfTexelX;
            uniform float uSwapEyes;
            uniform float uHalfTexelY;
            varying vec2 uv;
            void main() {
                if (uSideBySide > 0.5) {
                    float start = (uv.x < 0.5) != (uSwapEyes > 0.5) ? 0.0 : 0.5;
                    float x = clamp(fract(uv.x * 2.0) * 0.5 + start,
                        start + uHalfTexelX, start + 0.5 - uHalfTexelX);
                    gl_FragColor = texture2D(uTexSampler, vec2(x, uv.y));
                    return;
                }
                vec2 eyeUv = vec2(fract(uv.x * 2.0), uv.y);
                vec2 sourceUv = (eyeUv - 0.5 - uPan) / uContentScale + 0.5;
                if (any(lessThan(sourceUv, vec2(0.0))) || any(greaterThan(sourceUv, vec2(1.0)))) {
                    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                } else {
                    if (uTopBottom > 0.5) {
                        float eyeStart = (uv.x < 0.5) != (uSwapEyes > 0.5) ? 0.5 : 0.0;
                        sourceUv.y = clamp(sourceUv.y * 0.5 + eyeStart,
                            eyeStart + uHalfTexelY, eyeStart + 0.5 - uHalfTexelY);
                    }
                    gl_FragColor = texture2D(uTexSampler, sourceUv);
                }
            }
        """
    }
}
