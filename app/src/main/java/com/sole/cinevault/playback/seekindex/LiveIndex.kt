package com.sole.cinevault.playback.seekindex

import java.util.TreeMap

/** A place in the file where playback can safely start: its time and its byte offset. */
internal data class IndexPoint(val timeUs: Long, val offset: Long)

/**
 * A seek index that is still being built. The scanner keeps adding pieces while the film plays,
 * and seeking reads whatever has been found so far. Everything here is safe to call from
 * several threads.
 */
internal class LiveIndex {
    private var times = LongArray(512)
    private var offsets = LongArray(512)
    private var count = 0

    // Points found by jumping ahead to a spot the scan has not reached yet.
    private val sparse = TreeMap<Long, Long>()

    /** True once the scan reached the end of the file. */
    @Volatile var complete = false

    /** True when the scan hit something it cannot hop over, so it cannot go on. */
    @Volatile var stalled = false

    /** Byte where the scan carries on from. */
    @Volatile var resumeAt = 0L

    /** Film length in microseconds, or -1 when not known yet. */
    @Volatile var durationUs = -1L

    val size: Int get() = synchronized(this) { count }

    val lastTimeUs: Long get() = synchronized(this) { if (count == 0) -1L else times[count - 1] }

    /** Adds the next piece. Pieces must arrive in time order; one that goes backwards is ignored. */
    @Synchronized
    fun add(timeUs: Long, offset: Long): Boolean {
        if (count > 0 && timeUs < times[count - 1]) return false
        if (count == times.size) {
            times = times.copyOf(count * 2)
            offsets = offsets.copyOf(count * 2)
        }
        times[count] = timeUs
        offsets[count] = offset
        count++
        return true
    }

    @Synchronized
    fun addSparse(point: IndexPoint) {
        sparse[point.timeUs] = point.offset
    }

    /** The latest known point at or before [timeUs] (scanned or found by jumping ahead). */
    @Synchronized
    fun floorPoint(timeUs: Long): IndexPoint? {
        var best: IndexPoint? = null
        val i = floorIndexLocked(timeUs)
        if (i >= 0) best = IndexPoint(times[i], offsets[i])
        val s = sparse.floorEntry(timeUs)
        if (s != null && (best == null || s.key > best.timeUs)) best = IndexPoint(s.key, s.value)
        return best
    }

    /** The first scanned point after [timeUs], if there is one. */
    @Synchronized
    fun nextAfter(timeUs: Long): IndexPoint? {
        if (count == 0) return null
        val i = floorIndexLocked(timeUs)
        val next = if (i < 0) 0 else i + 1
        return if (next < count && times[next] > timeUs) IndexPoint(times[next], offsets[next]) else null
    }

    private fun floorIndexLocked(timeUs: Long): Int {
        if (count == 0 || timeUs < times[0]) return -1
        var lo = 0
        var hi = count - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (times[mid] <= timeUs) lo = mid else hi = mid - 1
        }
        return lo
    }

    @Synchronized
    fun snapshotTimes(): LongArray = times.copyOf(count)

    @Synchronized
    fun snapshotOffsets(): LongArray = offsets.copyOf(count)

    /** Loads a saved scan so it can carry on from where it stopped. */
    @Synchronized
    fun restore(savedTimes: LongArray, savedOffsets: LongArray, resumeAt: Long, complete: Boolean, durationUs: Long) {
        count = 0
        times = LongArray(maxOf(512, savedTimes.size * 2))
        offsets = LongArray(times.size)
        for (i in savedTimes.indices) add(savedTimes[i], savedOffsets[i])
        this.resumeAt = resumeAt
        this.complete = complete
        this.durationUs = durationUs
    }

    /** The same data as the one-shot index the scan functions return. */
    @Synchronized
    fun toClusterIndex(declaredDurationUs: Long): ClusterIndex {
        val t = times.copyOf(count)
        val o = offsets.copyOf(count)
        val last = if (count > 0) t[count - 1] else 0L
        val duration = when {
            declaredDurationUs > last -> declaredDurationUs
            count >= 2 -> last + (last - t[0]) / (count - 1)
            else -> last
        }
        return ClusterIndex(t, o, duration, complete)
    }
}

/** One file format's way of finding clean starting points (Matroska clusters, MP4 fragments). */
internal interface FormatIndexer {
    /** Reads the file header. False when the file is not this format or has nothing to index. */
    fun prepare(source: ByteSource): Boolean

    /** Film length in microseconds as the file itself states it, or -1. */
    val declaredDurationUs: Long

    /** Byte where the first piece starts (valid after [prepare]). */
    val firstOffset: Long

    /**
     * Walks the file from [start], adding every piece to [live]. Returns when it reaches the end
     * (live.complete), cannot go on (live.stalled), is cancelled, or runs past [deadlineNs].
     * live.resumeAt always says where to carry on. [pauseMs] is a short rest after each piece so
     * the scan stays gentle.
     */
    fun scanFrom(
        source: ByteSource,
        live: LiveIndex,
        start: Long,
        pauseMs: Long,
        isCancelled: () -> Boolean,
        deadlineNs: Long,
    )

    /** The first piece that starts at or after [approx], looking at most [maxBytes] ahead. */
    fun probeNear(source: ByteSource, approx: Long, maxBytes: Long): IndexPoint?
}
