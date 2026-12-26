package com.sole.cinevault.playback

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * B11-02 evidence: bytes actually read from media files, and how long the oldest read has been
 * waiting. b10 T2 showed a local Promare stall with the buffered position frozen for 32 s and no
 * error; this tells a blocked read (bytes stop, a read stays in flight) from a reader that is not
 * asking for data (bytes stop, nothing in flight) and from a busy reader (bytes keep flowing).
 * Counts only: no paths, names or content.
 */
internal object PlaybackIo {
    private val total = AtomicLong()
    private val indexer = AtomicLong()
    private val inFlight = ConcurrentHashMap<Any, Long>()

    /** Memory the player holds for loaded data, played or not. */
    @Volatile var bufferBytes = 0

    fun readStarted(reader: Any, nowMs: Long) { inFlight[reader] = nowMs }

    fun readFinished(reader: Any, bytes: Int) {
        inFlight.remove(reader)
        if (bytes > 0) total.addAndGet(bytes.toLong())
    }

    /** Bytes read by the background seek-index scanner (also counted in the total). */
    fun indexerRead(bytes: Int) { if (bytes > 0) indexer.addAndGet(bytes.toLong()) }

    fun snapshot(nowMs: Long): IoSnapshot = IoSnapshot(
        playbackBytes = total.get() - indexer.get(),
        indexerBytes = indexer.get(),
        longestReadMs = inFlight.values.minOrNull()?.let { nowMs - it } ?: 0L,
        bufferKb = bufferBytes / 1024,
    )
}

internal data class IoSnapshot(val playbackBytes: Long, val indexerBytes: Long, val longestReadMs: Long, val bufferKb: Int = 0) {
    fun since(start: IoSnapshot): String =
        "playbackBytes=+${playbackBytes - start.playbackBytes} indexBytes=+${indexerBytes - start.indexerBytes} longestReadMs=$longestReadMs bufferKb=$bufferKb"
}
