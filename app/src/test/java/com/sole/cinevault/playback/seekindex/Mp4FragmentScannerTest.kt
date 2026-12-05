package com.sole.cinevault.playback.seekindex

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp4FragmentScannerTest {
    private class MemorySource(private val data: ByteArray) : ByteSource {
        override val length: Long = data.size.toLong()
        override fun read(position: Long, count: Int): ByteArray {
            if (position >= data.size) return ByteArray(0)
            return data.copyOfRange(position.toInt(), minOf(data.size.toLong(), position + count).toInt())
        }
    }

    private fun u32(v: Long) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    private fun box(type: String, body: ByteArray = ByteArray(0)): ByteArray =
        u32(8L + body.size) + type.toByteArray(Charsets.ISO_8859_1) + body

    private fun moov(trackId: Long, timescale: Long): ByteArray {
        val tkhd = box("tkhd", ByteArray(4) + ByteArray(8) + u32(trackId) + ByteArray(60))
        val mdhd = box("mdhd", ByteArray(4) + ByteArray(8) + u32(timescale) + u32(0) + ByteArray(4))
        val hdlr = box("hdlr", ByteArray(4) + ByteArray(4) + "vide".toByteArray() + ByteArray(12))
        return box("moov", box("trak", tkhd + box("mdia", mdhd + hdlr)))
    }

    private fun moof(trackId: Long, ticks: Long): ByteArray {
        val tfhd = box("tfhd", ByteArray(4) + u32(trackId))
        val tfdt = box("tfdt", ByteArray(4) + u32(ticks))
        return box("moof", box("mfhd", ByteArray(8)) + box("traf", tfhd + tfdt))
    }

    private fun file(times: List<Long>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(box("ftyp", ByteArray(8)))
        out.write(moov(1, 90_000))
        times.forEach { out.write(moof(1, it)); out.write(box("mdat", ByteArray(500))) }
        return out.toByteArray()
    }

    @Test
    fun findsEachFragmentStartAndTime() {
        val data = file(listOf(0, 180_000, 360_000))
        val index = Mp4FragmentScanner.scan(MemorySource(data))
        assertNotNull(index)
        index!!
        assertEquals(listOf(0L, 2_000_000L, 4_000_000L), index.timesUs.toList())
        for (offset in index.offsets) {
            assertEquals("moof", String(data, offset.toInt() + 4, 4, Charsets.ISO_8859_1))
        }
        assertEquals(6_000_000L, index.durationUs)
    }

    @Test
    fun aFileWithoutFragmentsGivesNothing() {
        val data = box("ftyp", ByteArray(8)) + moov(1, 90_000)
        assertNull(Mp4FragmentScanner.scan(MemorySource(data)))
        assertNull(Mp4FragmentScanner.scan(MemorySource(ByteArray(0))))
    }

    @Test
    fun probeFindsAFragmentStartedNearAnyBytePosition() {
        val data = file(listOf(0, 180_000, 360_000, 540_000))
        val source = MemorySource(data)
        val indexer = Mp4Indexer()
        assertTrue(indexer.prepare(source))
        val all = Mp4FragmentScanner.scan(source)!!
        val found = indexer.probeNear(source, all.offsets[1] + 5, 1_000_000L)
        assertNotNull(found)
        assertEquals(all.offsets[2], found!!.offset)
        assertEquals(4_000_000L, found.timeUs)
    }

    @Test
    fun aPausedScanCarriesOnWhereItStopped() {
        val data = file(listOf(0, 180_000, 360_000, 540_000))
        val source = MemorySource(data)
        val indexer = Mp4Indexer()
        assertTrue(indexer.prepare(source))
        val live = LiveIndex()
        var calls = 0
        indexer.scanFrom(source, live, indexer.firstOffset, 0L, { calls++ >= 4 }, Long.MAX_VALUE)
        assertEquals(2, live.size)
        indexer.scanFrom(source, live, live.resumeAt, 0L, { false }, Long.MAX_VALUE)
        assertEquals(4, live.size)
        assertTrue(live.complete)
    }
}
