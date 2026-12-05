package com.sole.cinevault.playback.seekindex

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MkvClusterScannerTest {
    private class MemorySource(private val data: ByteArray) : ByteSource {
        override val length: Long = data.size.toLong()
        override fun read(position: Long, count: Int): ByteArray {
            if (position >= data.size) return ByteArray(0)
            val end = minOf(data.size.toLong(), position + count).toInt()
            return data.copyOfRange(position.toInt(), end)
        }
    }

    private fun idBytes(id: Long): ByteArray {
        var n = 1
        while (n < 4 && (id ushr (8 * n)) != 0L) n++
        return ByteArray(n) { k -> (id ushr (8 * (n - 1 - k))).toByte() }
    }

    private fun sizeBytes(size: Long): ByteArray {
        // Always the 4-byte form to keep the test simple.
        return byteArrayOf(
            (0x10 or ((size ushr 24) and 0x0F).toInt()).toByte(),
            (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte(),
        )
    }

    private fun element(id: Long, body: ByteArray): ByteArray =
        idBytes(id) + sizeBytes(body.size.toLong()) + body

    private fun uint(value: Long, bytes: Int): ByteArray =
        ByteArray(bytes) { k -> (value ushr (8 * (bytes - 1 - k))).toByte() }

    private fun cluster(timecodeMs: Long, payload: Int): ByteArray =
        element(0x1F43B675L, element(0xE7L, uint(timecodeMs, 2)) + ByteArray(payload))

    private fun mkv(clusterTimesMs: List<Long>, durationMs: Double? = null): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(element(0x1A45DFA3L, ByteArray(4)))
        val info = ByteArrayOutputStream()
        info.write(element(0x2AD7B1L, uint(1_000_000L, 3)))
        if (durationMs != null) {
            info.write(element(0x4489L, uint(java.lang.Double.doubleToLongBits(durationMs), 8)))
        }
        val body = ByteArrayOutputStream()
        body.write(element(0x1549A966L, info.toByteArray()))
        clusterTimesMs.forEach { body.write(cluster(it, 300)) }
        out.write(element(0x18538067L, body.toByteArray()))
        return out.toByteArray()
    }

    @Test
    fun findsEveryClusterWithItsTime() {
        val index = MkvClusterScanner.scan(MemorySource(mkv(listOf(0, 5_000, 10_000, 15_000), durationMs = 20_000.0)))
        assertNotNull(index)
        index!!
        assertEquals(4, index.size)
        assertEquals(listOf(0L, 5_000_000L, 10_000_000L, 15_000_000L), index.timesUs.toList())
        assertEquals(20_000_000L, index.durationUs)
        assertTrue(index.complete)
        assertTrue(index.offsets[1] > index.offsets[0])
    }

    @Test
    fun offsetsPointAtClusterStartIds() {
        val data = mkv(listOf(0, 4_000, 8_000))
        val index = MkvClusterScanner.scan(MemorySource(data))!!
        for (offset in index.offsets) {
            val id = MkvClusterScanner.readId(data, offset.toInt())!!
            assertEquals(0x1F43B675L, id.first)
        }
    }

    @Test
    fun durationFallsBackToLastClusterPlusAverageGap() {
        val index = MkvClusterScanner.scan(MemorySource(mkv(listOf(0, 5_000, 10_000))))!!
        assertEquals(15_000_000L, index.durationUs)
    }

    @Test
    fun floorIndexPicksTheClusterAtOrBeforeTheTime() {
        val index = MkvClusterScanner.scan(MemorySource(mkv(listOf(0, 5_000, 10_000))))!!
        assertEquals(0, index.floorIndex(0))
        assertEquals(0, index.floorIndex(4_999_999))
        assertEquals(1, index.floorIndex(5_000_000))
        assertEquals(2, index.floorIndex(99_000_000))
    }

    @Test
    fun aTruncatedFileKeepsTheClustersThatAreThere() {
        val full = mkv(listOf(0, 5_000, 10_000, 15_000))
        val cut = full.copyOf(full.size - 200)
        val index = MkvClusterScanner.scan(MemorySource(cut))!!
        assertTrue(index.size in 3..4)
    }

    @Test
    fun aFileThatIsNotMatroskaGivesNothing() {
        assertNull(MkvClusterScanner.scan(MemorySource(ByteArray(200) { 7 })))
        assertNull(MkvClusterScanner.scan(MemorySource(ByteArray(0))))
    }

    @Test
    fun prepareReadsTheDurationAndWhereTheFirstClusterIs() {
        val data = mkv(listOf(0, 5_000), durationMs = 9_000.0)
        val indexer = MkvIndexer()
        assertTrue(indexer.prepare(MemorySource(data)))
        assertEquals(9_000_000L, indexer.declaredDurationUs)
        val id = MkvClusterScanner.readId(data, indexer.firstOffset.toInt())!!
        assertEquals(0x1F43B675L, id.first)
    }

    @Test
    fun aScanThatIsPausedCarriesOnWhereItStopped() {
        val data = mkv(listOf(0, 5_000, 10_000, 15_000, 20_000))
        val source = MemorySource(data)
        val indexer = MkvIndexer()
        assertTrue(indexer.prepare(source))
        val live = LiveIndex()
        var calls = 0
        // Cancel after two pieces have been looked at.
        indexer.scanFrom(source, live, indexer.firstOffset, 0L, { calls++ >= 2 }, Long.MAX_VALUE)
        assertEquals(2, live.size)
        assertFalse(live.complete)
        indexer.scanFrom(source, live, live.resumeAt, 0L, { false }, Long.MAX_VALUE)
        assertEquals(5, live.size)
        assertTrue(live.complete)
    }

    @Test
    fun probeFindsTheNextRealClusterAndSkipsLookAlikeBytes() {
        // The first cluster's data holds the same four bytes a cluster id starts with.
        val fakeId = byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75)
        val out = ByteArrayOutputStream()
        out.write(element(0x1A45DFA3L, ByteArray(4)))
        val body = ByteArrayOutputStream()
        body.write(element(0x1549A966L, element(0x2AD7B1L, uint(1_000_000L, 3))))
        body.write(element(0x1F43B675L, element(0xE7L, uint(0, 2)) + fakeId + ByteArray(300)))
        body.write(cluster(5_000, 300))
        body.write(cluster(10_000, 300))
        out.write(element(0x18538067L, body.toByteArray()))
        val data = out.toByteArray()
        val source = MemorySource(data)
        val indexer = MkvIndexer()
        assertTrue(indexer.prepare(source))
        val second = MkvClusterScanner.scan(source)!!.offsets[1]
        val found = indexer.probeNear(source, indexer.firstOffset + 1, 1_000_000L)
        assertNotNull(found)
        assertEquals(second, found!!.offset)
        assertEquals(5_000_000L, found.timeUs)
    }

    @Test
    fun readSizeTreatsAllOnesAsUnknown() {
        val unknown = MkvClusterScanner.readSize(byteArrayOf(0x01, -1, -1, -1, -1, -1, -1, -1), 0)!!
        assertEquals(-1L, unknown.first)
        assertEquals(8, unknown.second)
        val small = MkvClusterScanner.readSize(byteArrayOf(0x85.toByte()), 0)!!
        assertEquals(5L, small.first)
    }
}
