package com.sole.cinevault.playback.seekindex

/** Random-access bytes of a file. Returns fewer bytes (or none) at the end of the file. */
internal interface ByteSource {
    /** Total length in bytes, or -1 when unknown. */
    val length: Long

    fun read(position: Long, count: Int): ByteArray
}

/** Where each Matroska cluster starts (byte offset from the file start) and its time. */
internal class ClusterIndex(
    val timesUs: LongArray,
    val offsets: LongArray,
    val durationUs: Long,
    /** False when the scan stopped early (out of time or the file is damaged). */
    val complete: Boolean,
) {
    val size: Int get() = timesUs.size

    /** Index of the last cluster that starts at or before [timeUs]. */
    fun floorIndex(timeUs: Long): Int {
        if (size == 0) return -1
        var lo = 0
        var hi = size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (timesUs[mid] <= timeUs) lo = mid else hi = mid - 1
        }
        return lo
    }
}

/**
 * Builds a seek index for a Matroska (MKV/WebM) file that has none (no Cues), the same idea
 * VLC uses: walk the file's top-level boxes, and note where every cluster starts and what
 * time it carries. Only the small headers are read; the video data itself is jumped over, so
 * even a multi-gigabyte file scans quickly.
 */
internal object MkvClusterScanner {
    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_INFO = 0x1549A966L
    private const val ID_CLUSTER = 0x1F43B675L
    private const val ID_TIMECODE_SCALE = 0x2AD7B1L
    private const val ID_DURATION = 0x4489L
    private const val ID_CLUSTER_TIMECODE = 0xE7L

    private const val DEFAULT_TIMECODE_SCALE = 1_000_000L
    private const val HEADER_PEEK = 24
    private const val MAX_INFO_BYTES = 8192L

    private class Element(val id: Long, val dataStart: Long, val size: Long, val headerLength: Int)

    /** Returns null when the file is not a Matroska file or has nothing to index. */
    fun scan(source: ByteSource, timeBudgetMs: Long = 20_000L, isCancelled: () -> Boolean = { false }): ClusterIndex? {
        val deadline = System.nanoTime() + timeBudgetMs * 1_000_000L
        val fileLength = source.length

        val ebml = readElement(source, 0L) ?: return null
        if (ebml.id != ID_EBML || ebml.size < 0) return null
        val segment = readElement(source, ebml.dataStart + ebml.size) ?: return null
        if (segment.id != ID_SEGMENT) return null

        var timecodeScale = DEFAULT_TIMECODE_SCALE
        var durationTicks = -1.0
        val times = ArrayList<Long>()
        val offsets = ArrayList<Long>()
        var complete = true

        var position = segment.dataStart
        while (fileLength < 0 || position < fileLength) {
            if (isCancelled() || System.nanoTime() > deadline) {
                complete = false
                break
            }
            val element = readElement(source, position)
            if (element == null) {
                complete = fileLength < 0 || position >= fileLength - 16
                break
            }
            when (element.id) {
                ID_CLUSTER -> {
                    if (element.size < 0) {
                        // A cluster of unknown length cannot be jumped over.
                        complete = false
                        break
                    }
                    val ticks = readClusterTimecode(source, element)
                    if (ticks >= 0) {
                        times.add(ticksToUs(ticks, timecodeScale))
                        offsets.add(position)
                    }
                }
                ID_INFO -> if (element.size in 1..MAX_INFO_BYTES) {
                    val body = source.read(element.dataStart, element.size.toInt())
                    if (body.size.toLong() == element.size) {
                        val parsed = parseInfo(body)
                        if (parsed.first > 0) timecodeScale = parsed.first
                        if (parsed.second > 0) durationTicks = parsed.second
                    }
                }
            }
            if (element.size < 0) {
                complete = false
                break
            }
            val next = element.dataStart + element.size
            if (next <= position) {
                complete = false
                break
            }
            position = next
        }

        if (times.isEmpty()) return null
        val lastTime = times[times.size - 1]
        val declared = if (durationTicks > 0) ticksToUs(durationTicks.toLong(), timecodeScale) else -1L
        val duration = when {
            declared > lastTime -> declared
            times.size >= 2 -> lastTime + (lastTime - times[0]) / (times.size - 1)
            else -> lastTime
        }
        return ClusterIndex(times.toLongArray(), offsets.toLongArray(), duration, complete)
    }

    private fun ticksToUs(ticks: Long, timecodeScale: Long): Long {
        // ticks * scale is nanoseconds; microseconds = that / 1000. Divide first to avoid overflow.
        return ticks * (timecodeScale / 1000L) + (ticks * (timecodeScale % 1000L)) / 1000L
    }

    private fun readClusterTimecode(source: ByteSource, cluster: Element): Long {
        val limit = minOf(cluster.size, 64L).toInt()
        val bytes = source.read(cluster.dataStart, limit)
        var i = 0
        while (i < bytes.size) {
            val id = readId(bytes, i) ?: return -1
            val sizeAt = i + id.second
            val size = readSize(bytes, sizeAt) ?: return -1
            val dataAt = sizeAt + size.second
            if (id.first == ID_CLUSTER_TIMECODE) {
                val n = size.first.toInt()
                if (size.first < 0 || n > 8 || dataAt + n > bytes.size) return -1
                var value = 0L
                for (k in 0 until n) value = (value shl 8) or (bytes[dataAt + k].toLong() and 0xFF)
                return value
            }
            if (size.first < 0) return -1
            i = dataAt + size.first.toInt()
        }
        return -1
    }

    private fun parseInfo(body: ByteArray): Pair<Long, Double> {
        var scale = -1L
        var duration = -1.0
        var i = 0
        while (i < body.size) {
            val id = readId(body, i) ?: break
            val sizeAt = i + id.second
            val size = readSize(body, sizeAt) ?: break
            val dataAt = sizeAt + size.second
            val n = size.first.toInt()
            if (size.first < 0 || dataAt + n > body.size) break
            when (id.first) {
                ID_TIMECODE_SCALE -> if (n in 1..8) {
                    var v = 0L
                    for (k in 0 until n) v = (v shl 8) or (body[dataAt + k].toLong() and 0xFF)
                    scale = v
                }
                ID_DURATION -> {
                    var bits = 0L
                    for (k in 0 until n) bits = (bits shl 8) or (body[dataAt + k].toLong() and 0xFF)
                    if (n == 4) duration = java.lang.Float.intBitsToFloat(bits.toInt()).toDouble()
                    if (n == 8) duration = java.lang.Double.longBitsToDouble(bits)
                }
            }
            i = dataAt + n
        }
        return scale to duration
    }

    private fun readElement(source: ByteSource, position: Long): Element? {
        val bytes = source.read(position, HEADER_PEEK)
        if (bytes.isEmpty()) return null
        val id = readId(bytes, 0) ?: return null
        val size = readSize(bytes, id.second) ?: return null
        return Element(id.first, position + id.second + size.second, size.first, id.second + size.second)
    }

    /** An element id keeps its length marker bits. Returns (id, byteLength). */
    internal fun readId(bytes: ByteArray, at: Int): Pair<Long, Int>? {
        if (at >= bytes.size) return null
        val first = bytes[at].toInt() and 0xFF
        if (first == 0) return null
        val length = Integer.numberOfLeadingZeros(first) - 24 + 1
        if (length > 4 || at + length > bytes.size) return null
        var value = 0L
        for (k in 0 until length) value = (value shl 8) or (bytes[at + k].toLong() and 0xFF)
        return value to length
    }

    /** A size drops its marker bit; an all-ones value means "unknown" and is returned as -1. */
    internal fun readSize(bytes: ByteArray, at: Int): Pair<Long, Int>? {
        if (at >= bytes.size) return null
        val first = bytes[at].toInt() and 0xFF
        if (first == 0) return null
        val length = Integer.numberOfLeadingZeros(first) - 24 + 1
        if (at + length > bytes.size) return null
        var value = (first and ((0x80 shr (length - 1)) - 1)).toLong()
        var allOnes = value == ((0x80 shr (length - 1)) - 1).toLong()
        for (k in 1 until length) {
            val b = bytes[at + k].toLong() and 0xFF
            if (b != 0xFFL) allOnes = false
            value = (value shl 8) or b
        }
        return (if (allOnes) -1L else value) to length
    }
}
