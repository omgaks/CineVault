package com.sole.cinevault.audiofx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** B13-10: what the reverb does is measured here, not assumed from an "applied" flag. */
class RoomReverbTest {
    private val rate = 48_000
    private val shapes = RoomShapes.byPreset
    private fun engine(shape: RoomShape?) = RoomReverbEngine(rate).apply { select(shape); repeat(rate / 10) { process(0f, 0f) } }

    @After fun reset() { RoomReverb.wanted = null; RoomReverb.configured(Any(), 0) }

    private fun impulse(shape: RoomShape, seconds: Int = 4): Pair<Float, FloatArray> {
        val e = engine(shape)
        e.process(.5f, 0f); val direct = e.left
        return direct to FloatArray(rate * seconds) { e.process(0f, 0f); e.right }
    }

    /** Added sound against the film's own, in dB. [mono] is speech, the same in both ears. */
    private fun wet(shape: RoomShape, mono: Boolean): Double {
        val e = engine(shape); val noise = java.util.Random(7); var dry = 0.0; var added = 0.0
        repeat(rate * 3) {
            val l = (noise.nextGaussian() * .1).toFloat(); val r = if (mono) l else (noise.nextGaussian() * .1).toFloat()
            e.process(l, r)
            if (it > rate) { dry += l * l; added += (e.left - l) * (e.left - l) }
        }
        return 10 * log10(added / dry)
    }

    @Test fun roomsDecayInOrderAndAreClearlyDifferent() {
        val times = (1..5).map { decaySeconds(impulse(shapes.getValue(it.toShort())).second, rate) }
        times.zipWithNext().forEach { (a, b) -> assertTrue("$times", b > a * 1.35f) }
        assertTrue("$times", times.first() < .5f && times.last() > 2f)
    }

    @Test fun everyRoomIsAudibleButSpeechStaysInFront() {
        shapes.values.forEach { shape ->
            val all = wet(shape, mono = false); val speech = wet(shape, mono = true)
            assertTrue("$shape $all", all in -10.5..-4.0)
            assertTrue("$shape $speech", speech < all - 2.0 && speech < -9.0)
        }
    }

    @Test fun theFilmsOwnSoundIsNotDelayedOrTurnedDown() {
        shapes.values.forEach { assertEquals(.5f, impulse(it, 1).first, .02f) }
    }

    @Test fun loudScenesNeverClip() {
        val e = engine(shapes[5]); val noise = java.util.Random(3)
        repeat(rate * 3) {
            e.process(noise.nextFloat() * 2 - 1, noise.nextFloat() * 2 - 1)
            assertTrue(abs(e.left) <= .986f && abs(e.right) <= .986f)
        }
    }

    @Test fun changingTheRoomDoesNotClick() {
        val e = engine(shapes[5]); var last = 0f; var jump = 0f
        repeat(rate * 2) {
            if (it == rate / 2) e.select(shapes[1])
            if (it == rate) e.select(null)
            val x = kotlin.math.sin(it * 2 * Math.PI * 220 / rate).toFloat() * .3f
            e.process(x, x)
            if (it > 0) jump = maxOf(jump, abs(e.left - last)); last = e.left
        }
        assertTrue("$jump", jump < .025f)
        assertTrue(e.idle)
    }

    @Test fun aSeekLeavesNoEchoOfTheOldScene() {
        val e = engine(shapes[5]); repeat(rate) { e.process(.5f, -.5f) }
        e.clear(); e.process(0f, 0f); assertEquals(0f, e.left, 0f)
    }

    @Test fun offIsABitExactCopyAndSurroundIsLeftAlone() {
        val p = RoomReverbProcessor()
        p.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)); p.flush()
        val bytes = ByteArray(4_000).also { java.util.Random(1).nextBytes(it) }
        p.queueInput(ByteBuffer.allocateDirect(4_000).order(ByteOrder.nativeOrder()).put(bytes).apply { flip() })
        val out = ByteArray(4_000); p.output.get(out)
        assertTrue(bytes.contentEquals(out))
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, p.configure(AudioProcessor.AudioFormat(rate, 6, C.ENCODING_PCM_16BIT)))
        RoomReverb.wanted = shapes[1]
        assertEquals(ReverbState.UNSUPPORTED, RoomReverb.state())
    }

    @Test fun theStateFollowsTheRealSound() {
        assertEquals(ReverbState.OFF, RoomReverb.state())
        RoomReverb.wanted = shapes[2]; assertEquals(ReverbState.WAITING, RoomReverb.state())
        fun open() = RoomReverbProcessor().apply {
            configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_FLOAT))
            flush()
        }
        val a = open()
        assertEquals(ReverbState.WAITING, RoomReverb.state())
        val b = open()
        a.queueInput(ByteBuffer.allocateDirect(800))
        assertEquals(ReverbState.WAITING, RoomReverb.state())
        b.queueInput(ByteBuffer.allocateDirect(800))
        assertEquals(ReverbState.APPLIED, RoomReverb.state())
        a.reset()
        assertEquals(ReverbState.APPLIED, RoomReverb.state())
        b.flush()
        assertEquals(ReverbState.WAITING, RoomReverb.state())
        b.reset()
    }
}
