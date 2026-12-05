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
 * Finds the clusters of a Matroska (MKV/WebM) file that has no seek table (no Cues), the same
 * idea VLC uses: walk the file's top-level elements and note where every cluster starts and
 * what time it carries. Only the small headers are read; the video data itself is jumped
 * over. [MkvIndexer] does the real work so it can run in the background while the film plays;
 * [scan] runs it once to the end and is kept for tests.
 */
internal object MkvClusterScanner {
    internal const val ID_EBML = 0x1A45DFA3L
    internal const val ID_SEGMENT = 0x18538067L
    internal const val ID_INFO = 0x1549A966L
    internal const val ID_CLUSTER = 0x1F43B675L
    internal const val ID_CUES = 0x1C53BB6BL
    internal const val ID_TAGS = 0x1254C367L
    internal const val ID_ATTACHMENTS = 0x1941A469L
    internal const val ID_CHAPTERS = 0x1043A770L
    internal const val ID_VOID = 0xECL
    internal const val ID_TIMECODE_SCALE = 0x2AD7B1L
    internal const val ID_DURATION = 0x4489L
    internal const val ID_CLUSTER_TIMECODE = 0xE7L

    internal const val DEFAULT_TIMECODE_SCALE = 1_000_000L

    // Big enough to hold the element header and the cluster's timecode in a single read.
    private const val HEADER_PEEK = 96
    internal const val MAX_INFO_BYTES = 8192L

    internal class Element(
        val id: Long,
        val dataStart: Long,
        val size: Long,
        val headerLength: Int,
        val head: ByteArray,
    )

    /** Returns null when the file is not a Matroska file or has nothing to index. */
    fun scan(source: ByteSource, timeBudgetMs: Long = 20_000L, isCancelled: () -> Boolean = { false }): ClusterIndex? {
        val indexer = MkvIndexer()
        if (!indexer.prepare(source)) return null
        val live = LiveIndex()
        val deadline = System.nanoTime() + timeBudgetMs * 1_000_000L
        indexer.scanFrom(source, live, indexer.firstOffset, 0L, isCancelled, deadline)
        if (live.size == 0) return null
        return live.toClusterIndex(indexer.declaredDurationUs)
    }

    internal fun ticksToUs(ticks: Long, timecodeScale: Long): Long {
        // ticks * scale is nanoseconds; microseconds = that / 1000. Divide first to avoid overflow.
        return ticks * (timecodeScale / 1000L) + (ticks * (timecodeScale % 1000L)) / 1000L
    }

    /** The cluster's own timecode, read from the bytes right after its header. */
    internal fun readClusterTimecode(cluster: Element): Long {
        val available = cluster.head.size - cluster.headerLength
        val limit = minOf(cluster.size, 64L, available.toLong()).toInt()
        if (limit <= 0) return -1
        val bytes = cluster.head.copyOfRange(cluster.headerLength, cluster.headerLength + limit)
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

    internal fun parseInfo(body: ByteArray): Pair<Long, Double> {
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

    internal fun readElement(source: ByteSource, position: Long): Element? {
        val bytes = source.read(position, HEADER_PEEK)
        if (bytes.isEmpty()) return null
        val id = readId(bytes, 0) ?: return null
        val size = readSize(bytes, id.second) ?: return null
        return Element(id.first, position + id.second + size.second, size.first, id.second + size.second, bytes)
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

/** Finds Matroska clusters, in the background while the film plays. */
internal class MkvIndexer : FormatIndexer {
    @Volatile private var timecodeScale = MkvClusterScanner.DEFAULT_TIMECODE_SCALE
    @Volatile override var declaredDurationUs: Long = -1L
        private set
    @Volatile override var firstOffset: Long = -1L
        private set

    override fun prepare(source: ByteSource): Boolean {
        val ebml = MkvClusterScanner.readElement(source, 0L) ?: return false
        if (ebml.id != MkvClusterScanner.ID_EBML || ebml.size < 0) return false
        val segment = MkvClusterScanner.readElement(source, ebml.dataStart + ebml.size) ?: return false
        if (segment.id != MkvClusterScanner.ID_SEGMENT) return false
        var position = segment.dataStart
        var hops = 0
        while (hops < MAX_HEADER_HOPS) {
            hops++
            val element = MkvClusterScanner.readElement(source, position) ?: return false
            if (element.id == MkvClusterScanner.ID_CLUSTER) {
                firstOffset = position
                return true
            }
            if (element.id == MkvClusterScanner.ID_INFO) readInfo(source, element)
            if (element.size < 0) return false
            val next = element.dataStart + element.size
            if (next <= position) return false
            position = next
        }
        return false
    }

    private fun readInfo(source: ByteSource, element: MkvClusterScanner.Element) {
        if (element.size !in 1..MkvClusterScanner.MAX_INFO_BYTES) return
        val body = source.read(element.dataStart, element.size.toInt())
        if (body.size.toLong() != element.size) return
        val parsed = MkvClusterScanner.parseInfo(body)
        if (parsed.first > 0) timecodeScale = parsed.first
        if (parsed.second > 0) {
            declaredDurationUs = MkvClusterScanner.ticksToUs(parsed.second.toLong(), timecodeScale)
        }
    }

    override fun scanFrom(
        source: ByteSource,
        live: LiveIndex,
        start: Long,
        pauseMs: Long,
        isCancelled: () -> Boolean,
        deadlineNs: Long,
    ) {
        val fileLength = source.length
        var position = start
        while (fileLength < 0 || position < fileLength) {
            if (isCancelled() || System.nanoTime() > deadlineNs) {
                live.resumeAt = position
                return
            }
            val element = MkvClusterScanner.readElement(source, position)
            if (element == null) {
                live.resumeAt = position
                if (fileLength < 0 || position >= fileLength - 16) live.complete = true else live.stalled = true
                return
            }
            when (element.id) {
                MkvClusterScanner.ID_CLUSTER -> {
                    if (element.size < 0) {
                        // A cluster of unknown length cannot be jumped over.
                        live.resumeAt = position
                        live.stalled = true
                        return
                    }
                    val ticks = MkvClusterScanner.readClusterTimecode(element)
                    if (ticks >= 0) live.add(MkvClusterScanner.ticksToUs(ticks, timecodeScale), position)
                }
                MkvClusterScanner.ID_INFO -> readInfo(source, element)
            }
            if (element.size < 0) {
                live.resumeAt = position
                live.stalled = true
                return
            }
            val next = element.dataStart + element.size
            if (next <= position) {
                live.resumeAt = position
                live.stalled = true
                return
            }
            position = next
            if (pauseMs > 0) {
                try {
                    Thread.sleep(pauseMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    live.resumeAt = position
                    return
                }
            }
        }
        live.resumeAt = position
        live.complete = true
    }

    override fun probeNear(source: ByteSource, approx: Long, maxBytes: Long): IndexPoint? {
        val fileLength = source.length
        var from = maxOf(approx, firstOffset)
        var window = 256 * 1024
        var searched = 0L
        while (searched < maxBytes && (fileLength < 0 || from < fileLength)) {
            val buf = source.read(from, window)
            if (buf.size < 4) return null
            var i = 0
            while (i <= buf.size - 4) {
                if (buf[i] == 0x1F.toByte() && buf[i + 1] == 0x43.toByte() &&
                    buf[i + 2] == 0xB6.toByte() && buf[i + 3] == 0x75.toByte()
                ) {
                    val point = verifyCluster(source, from + i, fileLength)
                    if (point != null) return point
                }
                i++
            }
            val step = (buf.size - 3).toLong()
            from += step
            searched += step
            window = minOf(window * 2, 2 * 1024 * 1024)
        }
        return null
    }

    /** Checks that the bytes at [position] really are a cluster (not the same bytes inside video data). */
    private fun verifyCluster(source: ByteSource, position: Long, fileLength: Long): IndexPoint? {
        val element = MkvClusterScanner.readElement(source, position) ?: return null
        if (element.id != MkvClusterScanner.ID_CLUSTER || element.size <= 0) return null
        val ticks = MkvClusterScanner.readClusterTimecode(element)
        if (ticks < 0) return null
        val next = element.dataStart + element.size
        val endsFile = fileLength >= 0 && next >= fileLength
        if (!endsFile) {
            val after = source.read(next, 4)
            val id = MkvClusterScanner.readId(after, 0)?.first ?: return null
            if (id !in TOP_LEVEL_IDS) return null
        }
        return IndexPoint(MkvClusterScanner.ticksToUs(ticks, timecodeScale), position)
    }

    private companion object {
        const val MAX_HEADER_HOPS = 64
        val TOP_LEVEL_IDS = setOf(
            MkvClusterScanner.ID_CLUSTER,
            MkvClusterScanner.ID_CUES,
            MkvClusterScanner.ID_TAGS,
            MkvClusterScanner.ID_ATTACHMENTS,
            MkvClusterScanner.ID_CHAPTERS,
            MkvClusterScanner.ID_VOID,
        )
    }
}
