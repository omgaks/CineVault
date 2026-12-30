package com.sole.cinevault.glasses.capture

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class RecordingPcmTest {
    @Test fun onlyCommittedFramesCanBeReadAcrossWrapAndFlush() {
        val tap = RecordingPcm(4, 1)
        tap.accept(ByteBuffer.wrap(byteArrayOf(1,0,2,0,3,0)), 7)
        val output = tap.stereo(7, 3)
        assertEquals(listOf(1,1,2,2,3,3), List(6) { output.short.toInt() })
        assertTrue(runCatching { tap.stereo(10, 1) }.isFailure)
        tap.accept(ByteBuffer.allocate(16), 10)
        assertTrue(runCatching { tap.stereo(7, 1) }.isFailure)
        tap.accept(ByteBuffer.allocate(2), 0)
        assertFalse(tap.valid)
    }

    @Test fun fullScaleSurroundIsBoundedAndCenterIsSymmetric() {
        for (n in listOf(6, 8)) {
            val tap = RecordingPcm(48000, n)
            val input = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN)
            repeat(n) { input.putShort(32767) }
            input.putShort(n * 2 + 4, -30000)
            input.rewind()
            tap.accept(input, 0)
            val out = tap.stereo(0, 2)
            repeat(2) { assertTrue(out.short.toInt() in 32765..32767) }
            val center = out.short
            assertTrue(center < 0)
            assertEquals(center, out.short)
        }
    }
}
