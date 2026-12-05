package com.sole.cinevault.playback.seekindex

/**
 * Builds a seek index for a fragmented MP4 that has none (no sidx box): walks the top-level
 * boxes and notes where each moof (movie fragment) starts and the time its video track
 * begins at. Only the small fragment headers are read, never the media data. [Mp4Indexer] does
 * the real work so it can run in the background while the film plays; [scan] runs it once to
 * the end and is kept for tests.
 */
internal object Mp4FragmentScanner {
    internal const val MAX_MOOV_BYTES = 8L * 1024 * 1024
    internal const val MAX_MOOF_BYTES = 1L * 1024 * 1024

    internal class Box(val type: String, val start: Long, val bodyStart: Long, val size: Long)

    internal class TrackInfo(var id: Int = -1, var timescale: Long = 0, var video: Boolean = false)

    fun scan(source: ByteSource, timeBudgetMs: Long = 20_000L, isCancelled: () -> Boolean = { false }): ClusterIndex? {
        val indexer = Mp4Indexer()
        if (!indexer.prepare(source)) return null
        val live = LiveIndex()
        val deadline = System.nanoTime() + timeBudgetMs * 1_000_000L
        indexer.scanFrom(source, live, indexer.firstOffset, 0L, isCancelled, deadline)
        if (live.size == 0) return null
        return live.toClusterIndex(indexer.declaredDurationUs)
    }

    internal fun u32(b: ByteArray, at: Int): Long {
        if (at < 0 || at + 4 > b.size) return -1
        return ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or
            ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
    }

    private fun u64(b: ByteArray, at: Int): Long {
        val hi = u32(b, at)
        val lo = u32(b, at + 4)
        return if (hi < 0 || lo < 0) -1 else (hi shl 32) or lo
    }

    internal fun type(b: ByteArray, at: Int): String =
        if (at + 4 > b.size) "" else String(b, at, 4, Charsets.ISO_8859_1)

    internal fun readBox(source: ByteSource, position: Long, fileLength: Long): Box? {
        val head = source.read(position, 16)
        if (head.size < 8) return null
        var size = u32(head, 0)
        var header = 8
        if (size == 1L) {
            if (head.size < 16) return null
            size = u64(head, 8)
            header = 16
        } else if (size == 0L) {
            size = if (fileLength >= 0) fileLength - position else -1
        }
        if (size < header) return null
        return Box(type(head, 4), position, position + header, size)
    }

    /** Child boxes of [parent] inside [b]: (type, bodyStart, bodyEnd). */
    private fun children(b: ByteArray, from: Int, to: Int): List<Triple<String, Int, Int>> {
        val out = ArrayList<Triple<String, Int, Int>>()
        var i = from
        while (i + 8 <= to) {
            var size = u32(b, i)
            var header = 8
            if (size == 1L) { size = u64(b, i + 8); header = 16 }
            if (size < header || i + size > to) break
            out.add(Triple(type(b, i + 4), i + header, (i + size).toInt()))
            i = (i + size).toInt()
        }
        return out
    }

    /** Picks the video track (else the first) and reads the movie duration. */
    internal fun parseMoov(body: ByteArray): Pair<TrackInfo?, Long> {
        var chosen: TrackInfo? = null
        var durationUs = -1L
        for ((t, s, e) in children(body, 0, body.size)) {
            if (t == "mvhd") {
                val v1 = s < body.size && body[s].toInt() == 1
                val scale = if (v1) u32(body, s + 20) else u32(body, s + 12)
                val dur = if (v1) u64(body, s + 24) else u32(body, s + 16)
                if (scale > 0 && dur > 0) durationUs = dur * 1_000_000L / scale
            } else if (t == "trak") {
                val info = TrackInfo()
                for ((t2, s2, e2) in children(body, s, e)) {
                    if (t2 == "tkhd") {
                        val v1 = s2 < body.size && body[s2].toInt() == 1
                        info.id = u32(body, if (v1) s2 + 20 else s2 + 12).toInt()
                    } else if (t2 == "mdia") {
                        for ((t3, s3, e3) in children(body, s2, e2)) {
                            if (t3 == "mdhd") {
                                val v1 = s3 < body.size && body[s3].toInt() == 1
                                info.timescale = u32(body, if (v1) s3 + 20 else s3 + 12)
                            } else if (t3 == "hdlr") {
                                info.video = type(body, s3 + 8) == "vide"
                            }
                        }
                    }
                }
                if (info.id >= 0 && (chosen == null || (info.video && !chosen.video))) chosen = info
            }
        }
        return chosen to durationUs
    }

    /** Start time (in the track's ticks) of the video track's part of this fragment, or -1. */
    internal fun fragmentStartTicks(moofBody: ByteArray, trackId: Int): Long {
        for ((t, s, e) in children(moofBody, 0, moofBody.size)) {
            if (t != "traf") continue
            var id = -1
            var ticks = -1L
            for ((t2, s2, _) in children(moofBody, s, e)) {
                if (t2 == "tfhd") id = u32(moofBody, s2 + 4).toInt()
                if (t2 == "tfdt") {
                    val v1 = s2 < moofBody.size && moofBody[s2].toInt() == 1
                    ticks = if (v1) u64(moofBody, s2 + 4) else u32(moofBody, s2 + 4)
                }
            }
            if (id == trackId && ticks >= 0) return ticks
        }
        return -1
    }
}

/** Finds the fragments of a fragmented MP4, in the background while the film plays. */
internal class Mp4Indexer : FormatIndexer {
    @Volatile private var track: Mp4FragmentScanner.TrackInfo? = null
    @Volatile override var declaredDurationUs: Long = -1L
        private set
    @Volatile override var firstOffset: Long = -1L
        private set

    override fun prepare(source: ByteSource): Boolean {
        val fileLength = source.length
        var position = 0L
        var hops = 0
        while (hops < MAX_HEADER_HOPS && (fileLength < 0 || position < fileLength)) {
            hops++
            val box = Mp4FragmentScanner.readBox(source, position, fileLength) ?: return false
            when (box.type) {
                "moov" -> {
                    val bodyLength = box.size - (box.bodyStart - box.start)
                    if (bodyLength in 1..Mp4FragmentScanner.MAX_MOOV_BYTES) {
                        val body = source.read(box.bodyStart, bodyLength.toInt())
                        val parsed = Mp4FragmentScanner.parseMoov(body)
                        track = parsed.first
                        declaredDurationUs = parsed.second
                    }
                }
                "moof" -> {
                    firstOffset = position
                    val t = track
                    return t != null && t.timescale > 0
                }
            }
            if (box.size <= 0) return false
            position = box.start + box.size
        }
        return false
    }

    override fun scanFrom(
        source: ByteSource,
        live: LiveIndex,
        start: Long,
        pauseMs: Long,
        isCancelled: () -> Boolean,
        deadlineNs: Long,
    ) {
        val t = track
        if (t == null || t.timescale <= 0) {
            live.resumeAt = start
            live.stalled = true
            return
        }
        val fileLength = source.length
        var position = start
        while (fileLength < 0 || position < fileLength) {
            if (isCancelled() || System.nanoTime() > deadlineNs) {
                live.resumeAt = position
                return
            }
            val box = Mp4FragmentScanner.readBox(source, position, fileLength)
            if (box == null) {
                live.resumeAt = position
                if (fileLength < 0 || position >= fileLength - 16) live.complete = true else live.stalled = true
                return
            }
            if (box.type == "moof") {
                val point = readFragment(source, box, t)
                if (point != null) live.add(point.timeUs, point.offset)
            }
            if (box.size <= 0) {
                live.resumeAt = position
                live.stalled = true
                return
            }
            position = box.start + box.size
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

    private fun readFragment(source: ByteSource, box: Mp4FragmentScanner.Box, t: Mp4FragmentScanner.TrackInfo): IndexPoint? {
        val bodyLength = box.size - (box.bodyStart - box.start)
        if (bodyLength !in 1..Mp4FragmentScanner.MAX_MOOF_BYTES) return null
        val body = source.read(box.bodyStart, bodyLength.toInt())
        val ticks = Mp4FragmentScanner.fragmentStartTicks(body, t.id)
        if (ticks < 0) return null
        return IndexPoint(ticks * 1_000_000L / t.timescale, box.start)
    }

    override fun probeNear(source: ByteSource, approx: Long, maxBytes: Long): IndexPoint? {
        val t = track ?: return null
        val fileLength = source.length
        var from = maxOf(approx, firstOffset)
        var window = 256 * 1024
        var searched = 0L
        while (searched < maxBytes && (fileLength < 0 || from < fileLength)) {
            val buf = source.read(from, window)
            if (buf.size < 8) return null
            var i = 4
            while (i <= buf.size - 4) {
                if (buf[i] == 'm'.code.toByte() && buf[i + 1] == 'o'.code.toByte() &&
                    buf[i + 2] == 'o'.code.toByte() && buf[i + 3] == 'f'.code.toByte()
                ) {
                    val point = verifyFragment(source, from + i - 4, t, fileLength)
                    if (point != null) return point
                }
                i++
            }
            val step = (buf.size - 8).toLong().coerceAtLeast(1L)
            from += step
            searched += step
            window = minOf(window * 2, 2 * 1024 * 1024)
        }
        return null
    }

    /** Checks that a moof really starts at [start]: sensible size, and a media data box right after it. */
    private fun verifyFragment(source: ByteSource, start: Long, t: Mp4FragmentScanner.TrackInfo, fileLength: Long): IndexPoint? {
        val box = Mp4FragmentScanner.readBox(source, start, fileLength) ?: return null
        if (box.type != "moof" || box.size < 16 || box.size > Mp4FragmentScanner.MAX_MOOF_BYTES) return null
        val after = source.read(box.start + box.size, 8)
        if (after.size < 8 || Mp4FragmentScanner.type(after, 4) != "mdat") return null
        return readFragment(source, box, t)
    }

    private companion object {
        const val MAX_HEADER_HOPS = 64
    }
}
