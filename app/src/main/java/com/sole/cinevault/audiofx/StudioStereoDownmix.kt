package com.sole.cinevault.audiofx

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Audio Studio's Android effects (EQ, bass, virtualizer, reverb, loudness, compressor) are
 * built for stereo. Inserting them on a running 5.1/7.1 track made some devices kill the
 * AudioTrack ("audio output stopped accepting sound", heard as a click). While Audio Studio
 * is on, multichannel sound is folded to stereo inside the app first, so Android's effects
 * only ever see the stereo track they were designed for.
 *
 * The request is read when the audio output is (re)configured, never mid-buffer.
 */
internal object StudioDownmix {
    /** Audio Studio wants stereo for the next audio output configuration. */
    @Volatile var requested = false

    /** Channel count the decoder delivered at the last configuration (0 = not yet known). */
    @Volatile var lastInputChannels = 0
        internal set

    /** The last configuration actually folded multichannel sound to stereo. */
    @Volatile var configuredActive = false
        internal set
}

private const val SURROUND = 0.7071f

/**
 * Left/right weights per input channel in Android/Media3 channel order, or null when the
 * layout is stereo/mono (nothing to do) or unknown (left untouched rather than guessed).
 * Centre and surrounds are mixed at -3 dB; LFE is dropped as in a standard Lo/Ro downmix.
 * Returns [inChannels * 2] floats: (toLeft, toRight) for each input channel.
 */
internal fun stereoDownmixMatrix(channels: Int): FloatArray? {
    val c = SURROUND
    val pairs: List<Pair<Float, Float>> = when (channels) {
        3 -> listOf(1f to 0f, 0f to 1f, c to c) // FL FR FC
        4 -> listOf(1f to 0f, 0f to 1f, c to 0f, 0f to c) // FL FR BL BR
        5 -> listOf(1f to 0f, 0f to 1f, c to c, c to 0f, 0f to c) // FL FR FC BL BR
        6 -> listOf(1f to 0f, 0f to 1f, c to c, 0f to 0f, c to 0f, 0f to c) // 5.1
        8 -> listOf(1f to 0f, 0f to 1f, c to c, 0f to 0f, c to 0f, 0f to c, c to 0f, 0f to c) // 7.1
        else -> return null
    }
    // Bound each output even for coherent full-scale channels. One gain preserves
    // the image, costs no audio latency and requires no state across seeks.
    val gain = 1f / maxOf(pairs.sumOf { it.first.toDouble() }, pairs.sumOf { it.second.toDouble() }).toFloat()
    val matrix = FloatArray(channels * 2)
    pairs.forEachIndexed { index, (left, right) ->
        matrix[index * 2] = left * gain
        matrix[index * 2 + 1] = right * gain
    }
    return matrix
}

/**
 * True when the sound output was configured before Audio Studio asked for stereo and the
 * current layout can be folded, so the output must be reopened once to apply it.
 */
internal fun needsDownmixReopen(requested: Boolean, inputChannels: Int, configuredActive: Boolean): Boolean =
    requested && !configuredActive && stereoDownmixMatrix(inputChannels) != null

/** Inactive (zero cost) unless Audio Studio requested stereo and the layout is multichannel PCM. */
@OptIn(UnstableApi::class)
internal class StudioStereoDownmixProcessor : BaseAudioProcessor() {
    private var matrix: FloatArray? = null
    private var inChannels = 0
    private var floatSamples = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val pcm = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        StudioDownmix.lastInputChannels = inputAudioFormat.channelCount
        val selected = if (pcm && StudioDownmix.requested) stereoDownmixMatrix(inputAudioFormat.channelCount) else null
        StudioDownmix.configuredActive = selected != null
        if (selected == null) {
            matrix = null
            return AudioProcessor.AudioFormat.NOT_SET
        }
        matrix = selected
        inChannels = inputAudioFormat.channelCount
        floatSamples = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, inputAudioFormat.encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val weights = matrix ?: return
        val bytesPerSample = if (floatSamples) 4 else 2
        val frameBytes = inChannels * bytesPerSample
        val frames = inputBuffer.remaining() / frameBytes
        if (frames == 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val output = replaceOutputBuffer(frames * 2 * bytesPerSample)
        repeat(frames) {
            var left = 0f
            var right = 0f
            for (channel in 0 until inChannels) {
                val sample = if (floatSamples) input.float else input.short / 32768f
                left += sample * weights[channel * 2]
                right += sample * weights[channel * 2 + 1]
            }
            writeSample(output, left)
            writeSample(output, right)
        }
        // A trailing partial frame cannot be mixed; Media3 always delivers whole frames.
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    private fun writeSample(output: ByteBuffer, value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        if (floatSamples) output.putFloat(clamped)
        else output.putShort((clamped * 32767f).roundToInt().toShort())
    }

    override fun onReset() {
        matrix = null
        inChannels = 0
        StudioDownmix.configuredActive = false
    }
}
