package com.sole.cinevault.audiofx

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * B13-10: CineVault's own reverb, worked out on the film's sound inside the player.
 *
 * Android's PresetReverb reported every preset as applied, yet the owner heard little difference
 * (b12 traces: APPLIED for presets 1 to 6). It is a vendor effect on one output's mix; whether it is
 * audible on HDMI, Bluetooth or USB is up to the device, and an app cannot measure it. This one works
 * available on compatible stereo PCM paths, and its decay is measured in RoomReverbTest.
 *
 * The direct sound passes unchanged and undelayed, so lip sync doesn't move. Speech sits in the
 * middle of the stereo image, so the middle feeds the room less than the sides do.
 */
internal data class RoomShape(
    /** Seconds until the tail is 60 dB down. */
    val decay: Float,
    /** Gap before the first reflection, in ms. A bigger room answers later. */
    val preDelayMs: Float,
    /** 0.3 small walls close together, 1.0 a hall. */
    val size: Float,
    /** Tail treble cut-off in Hz: soft furnishings are low, bare walls high. */
    val brightness: Float,
    val early: Float,
    val tail: Float,
    /** How much of the middle (speech) enters the room, 0 to 1. */
    val speech: Float,
)

internal object RoomShapes {
    /** Keys are the stored Android preset numbers, so saved choices keep working. 0 is none. */
    val byPreset: Map<Short, RoomShape> = mapOf(
        1.toShort() to RoomShape(.40f, 2f, .32f, 7000f, .50f, .26f, .60f), // small room
        2.toShort() to RoomShape(.70f, 6f, .46f, 6500f, .46f, .36f, .56f), // medium room
        3.toShort() to RoomShape(1.2f, 11f, .62f, 6000f, .40f, .44f, .52f), // large room
        4.toShort() to RoomShape(1.9f, 18f, .78f, 5600f, .34f, .52f, .48f), // medium hall
        5.toShort() to RoomShape(3.0f, 28f, 1.0f, 5000f, .30f, .60f, .44f), // large hall
        6.toShort() to RoomShape(1.5f, 0f, .40f, 10500f, .10f, .46f, .50f), // plate: dense and bright
    )
}

/** Eight delay lines feeding each other, plus a few first reflections. One instance per stream. */
internal class RoomReverbEngine(private val sampleRate: Int) {
    private val lines = Array(8) { FloatArray((LINE_MS[it] * sampleRate / 1000f).toInt() + 8) }
    private val length = IntArray(8)
    private val at = IntArray(8)
    private val gain = FloatArray(8)
    private val soft = FloatArray(8)
    private val out = FloatArray(8)
    private val input = FloatArray(sampleRate / 5)
    private val side = FloatArray(sampleRate / 5)
    private var inAt = 0
    private var pre = 0
    private val tapL = IntArray(5)
    private val tapR = IntArray(5)
    private var damp = 1f
    private var lowState = 0f
    private var lowState2 = 0f
    private val lowCut = 1f - exp((-2.0 * PI * 160.0 / sampleRate)).toFloat()
    private var shape: RoomShape? = null
    private var next: RoomShape? = null
    private var changing = false
    private var level = 0f
    private val step = 1f / (sampleRate * .04f)
    private var limit = 1f
    private val recover = exp((-1.0 / (sampleRate * .25))).toFloat()
    var left = 0f; private set
    var right = 0f; private set

    /** Nothing is added and nothing is ringing: the caller can copy the sound untouched. */
    fun processing(room: RoomShape) = !changing && shape == room && level > 0f
    val idle: Boolean get() = shape == null && !changing

    /** Takes effect within 40 ms, fading so a change never clicks. */
    fun select(wanted: RoomShape?) {
        if (wanted == next && changing || wanted == shape && !changing) return
        next = wanted; changing = true
        if (shape == null) swap()
    }

    fun clear() {
        lines.forEach { it.fill(0f) }; input.fill(0f); side.fill(0f); soft.fill(0f)
        lowState = 0f; lowState2 = 0f; limit = 1f
    }

    private fun swap() {
        clear()
        level = 0f; changing = false
        val s = next.also { shape = it } ?: return
        for (i in 0 until 8) {
            length[i] = (LINE_MS[i] * s.size * sampleRate / 1000f).toInt().coerceIn(16, lines[i].size - 1)
            at[i] = 0
            gain[i] = 10.0.pow(-3.0 * length[i] / (s.decay * sampleRate)).toFloat()
        }
        damp = 1f - exp((-2.0 * PI * s.brightness / sampleRate)).toFloat()
        pre = (s.preDelayMs * sampleRate / 1000f).toInt()
        for (i in 0 until 5) {
            tapL[i] = (pre + EARLY_L[i] * s.size * sampleRate / 1000f).toInt().coerceAtMost(input.size - 1)
            tapR[i] = (pre + EARLY_R[i] * s.size * sampleRate / 1000f).toInt().coerceAtMost(input.size - 1)
        }
    }

    private fun delayed(buffer: FloatArray, back: Int): Float {
        val i = inAt - back
        return buffer[if (i < 0) i + buffer.size else i]
    }

    fun process(l: Float, r: Float) {
        val s = shape
        if (s == null) { left = l; right = r; return }
        if (changing) { level -= step; if (level <= 0f) { swap(); if (shape == null) { left = l; right = r; return } } }
        else if (level < 1f) level = (level + step).coerceAtMost(1f)

        val middle = (l + r) * .5f * s.speech
        val edge = (l - r) * .5f
        // No rumble in the room: bass stays tight and dry.
        lowState += lowCut * (middle - lowState)
        lowState2 += lowCut * (edge - lowState2)
        input[inAt] = middle - lowState
        side[inAt] = edge - lowState2

        var sum = 0f
        for (i in 0 until 8) {
            val v = lines[i][at[i]]
            soft[i] += damp * (v - soft[i])
            out[i] = soft[i]
            sum += soft[i]
        }
        sum *= .25f // Householder: loses no energy, mixes every line into every other
        val feed = delayed(input, pre)
        val feedSide = delayed(side, pre)
        for (i in 0 until 8) {
            val sign = if (i and 1 == 0) 1f else -1f
            lines[i][at[i]] = (out[i] - sum) * gain[i] + (feed + feedSide * sign) * .5f
            if (++at[i] >= length[i]) at[i] = 0
        }
        var wetL = (out[0] - out[2] + out[4] - out[6]) * s.tail
        var wetR = (out[1] - out[3] + out[5] - out[7]) * s.tail
        var firstL = 0f; var firstR = 0f
        for (i in 0 until 5) {
            firstL += (delayed(input, tapL[i]) + delayed(side, tapL[i])) * EARLY_GAIN[i]
            firstR += (delayed(input, tapR[i]) - delayed(side, tapR[i])) * EARLY_GAIN[i]
        }
        wetL += firstL * s.early; wetR += firstR * s.early
        if (++inAt >= input.size) inAt = 0

        val a = l + wetL * level; val b = r + wetR * level
        // The added sound may not push the film past full scale: turn down for a moment instead of clipping.
        val peak = maxOf(abs(a), abs(b))
        limit = 1f - (1f - limit) * recover
        if (peak * limit > .985f) limit = .985f / peak
        left = a * limit; right = b * limit
    }

    private companion object {
        val LINE_MS = floatArrayOf(47.3f, 53.9f, 61.7f, 67.1f, 73.9f, 79.7f, 87.1f, 95.3f)
        val EARLY_L = floatArrayOf(7.1f, 16.9f, 27.7f, 41.3f, 58.1f)
        val EARLY_R = floatArrayOf(9.7f, 14.3f, 31.1f, 44.9f, 53.3f)
        val EARLY_GAIN = floatArrayOf(.62f, .50f, .40f, .30f, .22f)
    }
}

/** What the reverb is really doing, for the Audio Studio line and the trace. */
internal enum class ReverbState { OFF, APPLIED, WAITING, UNSUPPORTED }

internal object RoomReverb {
    private var owner: Any? = null
    private var channels = 0
    private val observed = androidx.compose.runtime.mutableStateOf(ReverbState.OFF)
    @Volatile private var request: RoomShape? = null
    @Volatile private var acknowledged: Any? = null

    var wanted: RoomShape?
        get() = request
        @Synchronized set(value) {
            if (request == value) return
            request = value
            invalidateEvidence()
        }

    private fun invalidateEvidence() {
        acknowledged = null
        observed.value = when {
            request == null -> ReverbState.OFF
            channels == 0 || channels == 2 -> ReverbState.WAITING
            else -> ReverbState.UNSUPPORTED
        }
    }

    @Synchronized fun configured(sink: Any, count: Int) {
        owner = sink
        channels = count
        invalidateEvidence()
    }

    @Synchronized fun invalidate(sink: Any, reset: Boolean) {
        if (owner !== sink) return
        if (reset) { owner = null; channels = 0 }
        invalidateEvidence()
    }

    fun processed(sink: Any, room: RoomShape) {
        if (acknowledged === sink) return
        synchronized(this) {
            if (owner === sink && channels == 2 && request == room) {
                acknowledged = sink
                observed.value = ReverbState.APPLIED
            }
        }
    }

    fun state(): ReverbState = observed.value

    fun label(state: ReverbState): String = when (state) {
        ReverbState.OFF -> "Off"
        ReverbState.APPLIED -> "Processed in CineVault · stereo PCM"
        ReverbState.WAITING -> "Waiting for stereo PCM"
        ReverbState.UNSUPPORTED -> "Not applied · needs stereo sound"
    }
}

/** Untouched copy while no room is chosen. Stereo PCM only; Audio Studio already folds surround to stereo. */
@OptIn(UnstableApi::class)
internal class RoomReverbProcessor : BaseAudioProcessor() {
    private val sink = Any()
    private var engine: RoomReverbEngine? = null
    private var floatSamples = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val pcm = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        RoomReverb.configured(sink, if (pcm) inputAudioFormat.channelCount else -1)
        if (!pcm || inputAudioFormat.channelCount != 2) { engine = null; return AudioProcessor.AudioFormat.NOT_SET }
        floatSamples = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        engine = RoomReverbEngine(inputAudioFormat.sampleRate)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val reverb = engine
        val room = RoomReverb.wanted
        reverb?.select(room)
        val output = replaceOutputBuffer(size)
        if (reverb == null || reverb.idle) { output.put(inputBuffer).flip(); return }
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        repeat(size / if (floatSamples) 8 else 4) {
            if (floatSamples) {
                reverb.process(input.float, input.float)
                output.putFloat(reverb.left); output.putFloat(reverb.right)
            } else {
                reverb.process(input.short / 32768f, input.short / 32768f)
                output.putShort(sample(reverb.left)); output.putShort(sample(reverb.right))
            }
        }
        inputBuffer.position(inputBuffer.limit())
        if (room != null && output.position() > 0 && reverb.processing(room)) RoomReverb.processed(sink, room)
        output.flip()
    }

    private fun sample(value: Float) = (value * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()

    /** A seek: the old scene's echo must not ring into the new one. */
    override fun onFlush() { engine?.clear(); RoomReverb.invalidate(sink, false) }
    override fun onReset() { engine = null; RoomReverb.invalidate(sink, true) }
}

/** The reverberation time of a decaying signal, as acoustics measures it. */
internal fun decaySeconds(tail: FloatArray, sampleRate: Int): Float {
    // Schroeder: integrate backwards, read the -5 to -35 dB slope, extend to 60 dB.
    val energy = DoubleArray(tail.size)
    var sum = 0.0
    for (i in tail.indices.reversed()) { sum += tail[i].toDouble() * tail[i]; energy[i] = sum }
    if (sum <= 0.0) return 0f
    fun at(db: Double) = energy.indexOfFirst { it <= sum * 10.0.pow(db / 10) }.coerceAtLeast(0)
    return (at(-35.0) - at(-5.0)) / sampleRate.toFloat() * 2f
}

