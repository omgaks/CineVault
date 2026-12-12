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
internal class MonoEyeVideoEffect : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("Mono eye output requires verified SDR")
        return MonoEyeProgram()
    }
}

@OptIn(UnstableApi::class)
private class MonoEyeProgram : BaseGlShaderProgram(false, 1) {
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

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth <= 0 || inputHeight <= 0) {
            throw VideoFrameProcessingException("Invalid mono frame dimensions")
        }
        // Bound output allocation while retaining the source aspect ratio per eye.
        val scale = minOf(1.0, 1920.0 / inputWidth, 1080.0 / inputHeight)
        val eyeWidth = (inputWidth * scale).toInt().coerceAtLeast(1)
        val height = (inputHeight * scale).toInt().coerceAtLeast(1)
        return Size(eyeWidth * 2, height)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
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
            varying vec2 uv;
            void main() {
                gl_FragColor = texture2D(uTexSampler, vec2(fract(uv.x * 2.0), uv.y));
            }
        """
    }
}
