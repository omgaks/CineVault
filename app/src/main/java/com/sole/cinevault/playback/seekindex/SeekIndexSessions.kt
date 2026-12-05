package com.sole.cinevault.playback.seekindex

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource

/**
 * One film's index while it is playing: the saved part, plus a background scan that keeps adding
 * to it, plus the "jump ahead" that finds a place in a part nobody has scanned yet.
 */
@UnstableApi
internal class IndexSession(
    private val key: String,
    private val uri: Uri,
    private val factory: DataSource.Factory,
    private val indexer: FormatIndexer,
    val live: LiveIndex,
    private val fileLength: Long,
    private val modifiedMs: Long,
    private val probeSource: DataSourceByteSource,
) {
    internal var refs = 0
    @Volatile internal var closed = false
    @Volatile internal var scannerDone = false
    @Volatile private var scanner: Thread? = null
    private val probeLock = Any()

    /** Film length: what the file says, else what was saved, else measured from the end of the file. */
    fun resolveDuration(declaredUs: Long): Long {
        val known = when {
            declaredUs > 0 -> declaredUs
            indexer.declaredDurationUs > 0 -> indexer.declaredDurationUs
            live.durationUs > 0 -> live.durationUs
            else -> synchronized(probeLock) { estimateFromTail() }
        }
        if (known > 0) live.durationUs = known
        return known
    }

    private fun estimateFromTail(): Long {
        val windowBytes = 12L * 1024 * 1024
        val start = maxOf(indexer.firstOffset, fileLength - windowBytes)
        val first = indexer.probeNear(probeSource, start, windowBytes) ?: return -1L
        val tail = LiveIndex()
        indexer.scanFrom(probeSource, tail, first.offset, 0L, { false }, System.nanoTime() + TAIL_BUDGET_NS)
        val count = tail.size
        if (count == 0) return -1L
        val last = tail.lastTimeUs
        val gap = if (count >= 2) (last - first.timeUs) / (count - 1) else DEFAULT_GAP_US
        return last + gap
    }

    /**
     * Where to start playing for [timeUs], or null for the start of the file. Inside the scanned
     * part this is a lookup. Beyond it, the file position is estimated from the time, the nearest
     * real piece is found there, and the guess is refined a few times.
     */
    fun seekPoint(timeUs: Long): IndexPoint? {
        if (timeUs <= 0L) return null
        val known = live.floorPoint(timeUs)
        if (live.complete || timeUs <= live.lastTimeUs) return known
        if (known != null && timeUs - known.timeUs <= NEAR_US) return known
        val duration = live.durationUs
        if (duration <= 0L) return known
        return synchronized(probeLock) { probeTowards(timeUs, known, duration) }
    }

    private fun probeTowards(timeUs: Long, known: IndexPoint?, duration: Long): IndexPoint? {
        val baseOffset = known?.offset ?: indexer.firstOffset
        val baseTime = known?.timeUs ?: 0L
        val span = (duration - baseTime).coerceAtLeast(1L)
        val bytesPerUs = (fileLength - baseOffset).coerceAtLeast(1L).toDouble() / span
        var best = known
        var guess = baseOffset + ((timeUs - baseTime) * bytesPerUs).toLong()
        var lastFound = -1L
        var attempts = 0
        while (attempts < MAX_PROBES) {
            attempts++
            val at = guess.coerceIn(baseOffset, (fileLength - 1).coerceAtLeast(baseOffset))
            val found = indexer.probeNear(probeSource, at, PROBE_BYTES) ?: break
            if (found.offset == lastFound) break
            lastFound = found.offset
            live.addSparse(found)
            if (found.timeUs <= timeUs) {
                if (best == null || found.timeUs > best.timeUs) best = found
                if (timeUs - found.timeUs <= NEAR_US) break
                guess = found.offset + ((timeUs - found.timeUs) * bytesPerUs).toLong()
            } else {
                guess = found.offset - ((found.timeUs - timeUs) * bytesPerUs).toLong() - OVERSHOOT_BACKOFF
                if (guess <= baseOffset) break
            }
        }
        return best
    }

    internal fun startScanner() {
        if (live.complete || live.stalled || scanner != null) return
        val thread = Thread({ runScanner() }, "seek-index-scan")
        thread.isDaemon = true
        thread.priority = Thread.MIN_PRIORITY
        scanner = thread
        thread.start()
    }

    private fun runScanner() {
        val source = DataSourceByteSource(uri, factory, fileLength)
        try {
            while (!closed && !live.complete && !live.stalled) {
                val slice = System.nanoTime() + SAVE_EVERY_NS
                indexer.scanFrom(
                    source, live, live.resumeAt, SCAN_PAUSE_MS,
                    { closed || Thread.currentThread().isInterrupted }, slice,
                )
                SeekIndexStore.save(key, fileLength, modifiedMs, live)
            }
        } finally {
            source.release()
            SeekIndexStore.save(key, fileLength, modifiedMs, live)
            SeekIndexSessions.scannerFinished(this)
        }
    }

    internal fun stop() {
        closed = true
        scanner?.interrupt()
    }

    internal fun hasScanner(): Boolean = scanner != null

    internal fun releaseSources() {
        probeSource.release()
    }

    private companion object {
        const val NEAR_US = 12_000_000L
        const val MAX_PROBES = 6
        const val PROBE_BYTES = 8L * 1024 * 1024
        const val OVERSHOOT_BACKOFF = 512L * 1024
        const val SCAN_PAUSE_MS = 15L
        const val SAVE_EVERY_NS = 10_000_000_000L
        const val TAIL_BUDGET_NS = 5_000_000_000L
        const val DEFAULT_GAP_US = 5_000_000L
    }
}

/** Hands out one session per film, so the same film is never scanned twice at once. */
@UnstableApi
internal object SeekIndexSessions {
    private val sessions = HashMap<String, IndexSession>()

    @Synchronized
    fun acquire(uri: Uri, factory: DataSource.Factory, newIndexer: () -> FormatIndexer): IndexSession? {
        val key = SeekIndexStore.keyFor(uri.toString())
        sessions[key]?.let { existing ->
            if (!existing.closed) {
                existing.refs++
                return existing
            }
        }
        val probe = DataSourceByteSource(uri, factory)
        val length = probe.length
        val indexer = newIndexer()
        if (length <= 0L || !indexer.prepare(probe)) {
            probe.release()
            return null
        }
        val modified = SeekIndexStore.modifiedOf(uri)
        val live = LiveIndex()
        SeekIndexStore.load(key, length, modified)?.let {
            live.restore(it.times, it.offsets, it.resumeAt, it.complete, it.durationUs)
        }
        if (live.resumeAt < indexer.firstOffset) live.resumeAt = indexer.firstOffset
        val session = IndexSession(key, uri, factory, indexer, live, length, modified, probe)
        session.refs = 1
        sessions[key] = session
        SeekIndexProgress.register(key, live)
        session.startScanner()
        return session
    }

    /** The player is done with this film: stop scanning (the progress so far is saved). */
    @Synchronized
    fun release(session: IndexSession) {
        session.refs--
        if (session.refs > 0) return
        session.stop()
        if (!session.hasScanner() || session.scannerDone) drop(session)
    }

    @Synchronized
    fun scannerFinished(session: IndexSession) {
        session.scannerDone = true
        if (session.closed || session.refs <= 0) drop(session)
    }

    private fun drop(session: IndexSession) {
        session.releaseSources()
        SeekIndexProgress.unregister(session.live)
        val iterator = sessions.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value === session) iterator.remove()
        }
    }
}
