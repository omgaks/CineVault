package com.sole.cinevault.playback.seekindex

/**
 * Builds a seek index for a fragmented MP4 that has none (no sidx box): walks the top-level
 * boxes and notes where each moof (movie fragment) starts and the time its video track
 * begins at. Only the small fragment headers are read, never the media data.
 */
internal object Mp4FragmentScanner {
    private const val MAX_MOOV_BYTES = 8L * 1024 * 1024
    private const val MAX_MOOF_BYTES = 1L * 1024 * 1024

    private class Box(val type: String, val start: Long, val bodyStart: Long, val size: Long)

    private class TrackInfo(var id: Int = -1, var timescale: Long = 0, var video: Boolean = false)

    fun scan(source: ByteSource, timeBudgetMs: Long = 20_000L, isCancelled: () -> Boolean = { false }): ClusterIndex? {
        val deadline = System.nanoTime() + timeBudgetMs * 1_000_000L
        val fileLength = source.length
        var track: TrackInfo? = null
        var movieDurationUs = -1L
        val times = ArrayList<Long>()
        val offsets = ArrayList<Long>()
        var complete = true
        var position = 0L

        while (fileLength < 0 || position < fileLength) {
            if (isCancelled() || System.nanoTime() > deadline) { complete = false; break }
            val box = readBox(source, position, fileLength)
            if (box == null) {
                complete = fileLength < 0 || position >= fileLength - 16
                break
            }
            when (box.type) {
                "moov" -> if (box.size - (box.bodyStart - box.start) in 1..MAX_MOOV_BYTES) {
                    val body = source.read(box.bodyStart, (box.size - (box.bodyStart - box.start)).toInt())
                    val parsed = parseMoov(body)
                    track = parsed.first
                    movieDurationUs = parsed.second
                }
                "moof" -> {
                    val t = track
                    val bodyLength = box.size - (box.bodyStart - box.start)
                    if (t != null && t.timescale > 0 && bodyLength in 1..MAX_MOOF_BYTES) {
                        val body = source.read(box.bodyStart, bodyLength.toInt())
                        val ticks = fragmentStartTicks(body, t.id)
                        if (ticks >= 0) {
                            times.add(ticks * 1_000_000L / t.timescale)
                            offsets.add(box.start)
                        }
                    }
                }
            }
            if (box.size <= 0) { complete = false; break }
            position = box.start + box.size
        }

        if (times.isEmpty()) return null
        val last = times[times.size - 1]
        val duration = when {
            movieDurationUs > last -> movieDurationUs
            times.size >= 2 -> last + (last - times[0]) / (times.size - 1)
            else -> last
        }
        return ClusterIndex(times.toLongArray(), offsets.toLongArray(), duration, complete)
    }

    private fun u32(b: ByteArray, at: Int): Long {
        if (at < 0 || at + 4 > b.size) return -1
        return ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or
            ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
    }

    private fun u64(b: ByteArray, at: Int): Long {
        val hi = u32(b, at)
        val lo = u32(b, at + 4)
        return if (hi < 0 || lo < 0) -1 else (hi shl 32) or lo
    }

    private fun type(b: ByteArray, at: Int): String =
        if (at + 4 > b.size) "" else String(b, at, 4, Charsets.ISO_8859_1)

    private fun readBox(source: ByteSource, position: Long, fileLength: Long): Box? {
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
    private fun parseMoov(body: ByteArray): Pair<TrackInfo?, Long> {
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
    private fun fragmentStartTicks(moofBody: ByteArray, trackId: Int): Long {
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
