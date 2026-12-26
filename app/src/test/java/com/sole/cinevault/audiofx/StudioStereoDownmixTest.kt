package com.sole.cinevault.audiofx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StudioStereoDownmixTest {
    @Before
    @After
    fun clearRequest() {
        StudioDownmix.requested = false
    }

    @Test
    fun stereoAndUnknownLayoutsAreLeftUntouched() {
        assertNull(stereoDownmixMatrix(1))
        assertNull(stereoDownmixMatrix(2))
        assertNull(stereoDownmixMatrix(7))
        assertNull(stereoDownmixMatrix(12))
    }

    @Test
    fun fivePointOneKeepsSidesApartAndDropsLfe() {
        val m = stereoDownmixMatrix(6)!!
        // FL only left, FR only right.
        assertTrue(m[0] > 0f && m[1] == 0f)
        assertTrue(m[2] == 0f && m[3] > 0f)
        // Centre equally to both sides, at -3 dB relative to the fronts.
        assertEquals(m[4], m[5], 1e-6f)
        assertEquals(0.7071f, m[4] / m[0], 1e-4f)
        // LFE dropped.
        assertEquals(0f, m[6], 0f)
        assertEquals(0f, m[7], 0f)
        // Back left to left, back right to right.
        assertTrue(m[8] > 0f && m[9] == 0f)
        assertTrue(m[10] == 0f && m[11] > 0f)
    }

    @Test
    fun reopenOnlyWhenRequestedAndNotYetApplied() {
        assertTrue(needsDownmixReopen(requested = true, inputChannels = 6, configuredActive = false))
        assertFalse(needsDownmixReopen(requested = true, inputChannels = 6, configuredActive = true))
        assertFalse(needsDownmixReopen(requested = false, inputChannels = 6, configuredActive = false))
        // Stereo already suits the effects; unknown layouts are never reopened in a loop.
        assertFalse(needsDownmixReopen(requested = true, inputChannels = 2, configuredActive = false))
        assertFalse(needsDownmixReopen(requested = true, inputChannels = 7, configuredActive = false))
    }

    @Test
    fun inactiveUnlessAudioStudioAsks() {
        val processor = StudioStereoDownmixProcessor()
        val out = processor.configure(AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_16BIT))
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, out)
        assertFalse(processor.isActive)
        assertFalse(StudioDownmix.configuredActive)
        assertEquals(6, StudioDownmix.lastInputChannels)
    }

    @Test
    fun foldsSixteenBitFivePointOneToStereo() {
        StudioDownmix.requested = true
        val processor = StudioStereoDownmixProcessor()
        val out = processor.configure(AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_16BIT))
        assertEquals(2, out.channelCount)
        processor.flush()
        assertTrue(StudioDownmix.configuredActive)

        // One frame: FL loud, FR silent, centre half, LFE full (dropped), backs silent.
        val frame = shortArrayOf(16000, 0, 8000, 32000, 0, 0)
        val input = ByteBuffer.allocateDirect(frame.size * 2).order(ByteOrder.nativeOrder())
        frame.forEach { input.putShort(it) }
        input.flip()
        processor.queueInput(input)
        assertFalse(input.hasRemaining())

        val output = processor.output.order(ByteOrder.nativeOrder())
        assertEquals(4, output.remaining())
        val left = output.short / 32768f
        val right = output.short / 32768f
        val gain = 1f / (1f + 2f * 0.7071f) // front, centre and surround
        assertEquals((16000 / 32768f + 0.7071f * 8000 / 32768f) * gain, left, 1e-3f)
        assertEquals((0.7071f * 8000 / 32768f) * gain, right, 1e-3f)
    }

    @Test
    fun floatPeaksAreClampedNotWrapped() {
        StudioDownmix.requested = true
        val processor = StudioStereoDownmixProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_FLOAT))
        processor.flush()
        val frame = floatArrayOf(1f, 1f, 1f, 0f, 1f, 1f)
        val input = ByteBuffer.allocateDirect(frame.size * 4).order(ByteOrder.nativeOrder())
        frame.forEach { input.putFloat(it) }
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        assertEquals(1f, output.float, 0f)
        assertEquals(1f, output.float, 0f)
    }

    @Test fun coherentChannelsNeverRequireHardClipping() {
        for (layout in listOf(3, 4, 5, 6, 8)) {
            val matrix = stereoDownmixMatrix(layout)!!
            for (ear in 0..1) {
                val sum = matrix.indices.filter { it % 2 == ear }.sumOf { kotlin.math.abs(matrix[it].toDouble()) }
                assertEquals(1.0, sum, 0.000001)
            }
        }
    }
}
