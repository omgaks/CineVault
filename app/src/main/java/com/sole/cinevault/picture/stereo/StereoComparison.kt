package com.sole.cinevault.picture.stereo

import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import com.sole.cinevault.glasses.display.ExternalViewportSessionState
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.picture.LiveGpuTiming
import com.sole.cinevault.picture.PictureEyeSource
import com.sole.cinevault.picture.PictureLiveParams
import com.sole.cinevault.picture.PicturePreset
import com.sole.cinevault.picture.PictureShaderParams
import com.sole.cinevault.picture.PictureShaderProgram
import com.sole.cinevault.picture.PictureStereoLooks
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Draws one frozen film frame five ways with the player's own passes, away from the player: nothing pauses, seeks
 * or restarts, and no setting is read twice. Every picture shares the frame, its time (which also fixes the dither),
 * the crop, the size, the eye order and the look, and the hashes prove it.
 */
@OptIn(UnstableApi::class)
internal object StereoComparison {
    const val VERSION = 1

    /** One packed SDR frame, 0xRRGGBB, top row first, with the time it has in the film. */
    class Frame(val pixels: IntArray, val width: Int, val height: Int, val timeUs: Long)

    /** [rgba] is top row first. Write it out or drop it before returning: five of these at once are 80 MB. */
    class Picture(val arm: StereoArm, val width: Int, val height: Int, val rgba: ByteBuffer, val sha256: String)

    /** The look's values without and with the rebuild, taken once by the controller. */
    class Look(val preset: PicturePreset, val alone: PictureShaderParams, val together: PictureShaderParams, val eye: PictureEyeSource?)

    /**
     * Call off the main thread and off the player's. [onPicture] gets the five pictures in order. The result is the
     * record to store with them; `valid=false` means that the screen or the eye order changed meanwhile, that the
     * film is moved up or down, or that the original didn't come out the same twice, and then the pictures must not be compared.
     */
    fun run(frame: Frame, look: Look, tier: StereoTier, onPicture: (Picture) -> Unit): Map<String, String> {
        require(frame.width >= 4 && frame.width % 2 == 0 && frame.width <= StereoRebuildPolicy.MAX_PACKED_WIDTH &&
            frame.height in 1..StereoRebuildPolicy.MAX_PACKED_WIDTH && frame.pixels.size == frame.width * frame.height) { "one packed frame" }
        check(!LiveGpuTiming.wanted) { "stop measuring the film first" }
        val source = hash(frame.pixels)
        val screen = screen()
        val record = linkedMapOf(
            "comparison.version" to "$VERSION", "frame.sha256" to source, "frame.width" to "${frame.width}", "frame.height" to "${frame.height}",
            "frame.timeUs" to "${frame.timeUs}", "tier" to tier.name, "screen" to screen)
        return StereoRebuildCheck.onGpu {
            val film = StereoRebuildCheck.upload(frame.pixels, frame.width, frame.height)
            try {
                rebuilt(film, frame, tier) { full ->
                    var first: String? = null
                    // The original once more at the end: proof that nothing drifted between the first picture and the last.
                    for (arm in StereoArm.entries + StereoArm.ORIGINAL) {
                        val params = arm.params(look.alone, look.together)
                        val picture = draw(arm, if (arm.rebuilt) full else film, frame.width * if (arm.rebuilt) 2 else 1, frame, params)
                        val name = arm.name.lowercase()
                        if (arm == StereoArm.ORIGINAL && first != null) {
                            record["valid"] = "${first == picture.sha256 && screen == screen() && centred() && source == hash(frame.pixels)}"
                            continue
                        }
                        if (arm == StereoArm.ORIGINAL) first = picture.sha256
                        record["$name.sha256"] = picture.sha256
                        record["$name.size"] = "${picture.width}x${picture.height}"
                        PictureStereoLooks.report(if (params.amount > 0f) look.preset else PicturePreset.OFF, params, look.eye, arm == StereoArm.PLAYER)
                            .forEach { (k, v) -> record["$name.$k"] = v }
                        onPicture(picture)
                    }
                }
            } finally { GlUtil.deleteTexture(film) }
            record["combinedEqualsPlayer"] = "${record["combined.sha256"] == record["player.sha256"]}"
            record
        }
    }

    /** Everything outside the look that shapes the picture. Fixed words and numbers only. */
    private fun screen(): String = with(ExternalViewportSessionState) {
        val t = gpuTransform()
        "scale=${t.scale} pan=${t.panX},${t.panY} stretch=$stretch eye=$eyeAspect output=$outputAspect swap=${StereoModePrefs.swapTopBottomEyes}"
    }

    // The frame is top row first here and bottom row first in the player: only a film moved up or down would show it.
    private fun centred() = ExternalViewportSessionState.gpuTransform().panY == 0f

    private fun rebuilt(film: Int, f: Frame, tier: StereoTier, use: (Int) -> Unit) {
        val gl = HalfSbsGl(tier)
        val texture = GlUtil.createTexture(f.width * 2, f.height, false)
        val target = GlUtil.createFboForTexture(texture)
        try {
            gl.resize(f.width, f.height)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
            GLES20.glViewport(0, 0, f.width * 2, f.height)
            gl.draw(film)
            use(texture)
        } finally {
            gl.release()
            GlUtil.deleteFbo(target)
            GlUtil.deleteTexture(texture)
        }
    }

    private fun draw(arm: StereoArm, input: Int, width: Int, f: Frame, params: PictureShaderParams): Picture {
        val program = PictureShaderProgram(PictureLiveParams().apply { layout = 1; current = params })
        try {
            val size = program.configure(width, f.height)
            val output = GlUtil.createTexture(size.width, size.height, false)
            val target = GlUtil.createFboForTexture(output)
            try {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target)
                GLES20.glViewport(0, 0, size.width, size.height)
                program.drawFrame(input, f.timeUs)
                val bytes = ByteBuffer.allocateDirect(size.width * size.height * 4)
                GLES20.glReadPixels(0, 0, size.width, size.height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes)
                GlUtil.checkGlError()
                bytes.rewind()
                val sha = MessageDigest.getInstance("SHA-256").apply { update(bytes) }.digest().hex()
                bytes.rewind()
                return Picture(arm, size.width, size.height, bytes, sha)
            } finally {
                GlUtil.deleteFbo(target)
                GlUtil.deleteTexture(output)
            }
        } finally { program.release() }
    }

    private fun hash(pixels: IntArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val row = ByteArray(3 * 4096)
        var n = 0
        for (p in pixels) {
            row[n++] = (p shr 16).toByte(); row[n++] = (p shr 8).toByte(); row[n++] = p.toByte()
            if (n == row.size) { digest.update(row); n = 0 }
        }
        digest.update(row, 0, n)
        return digest.digest().hex()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }
}
