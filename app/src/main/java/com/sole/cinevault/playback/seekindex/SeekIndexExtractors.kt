package com.sole.cinevault.playback.seekindex

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import java.io.IOException

// ── Why this file exists ────────────────────────────────────────────────
// Some downloaded MKV files (and fragmented MP4 files) have no seek table. The stock player then cannot jump
// anywhere and a skip restarts the film from 0, while VLC copes because it scans the file
// and builds its own index. This does the same, but without making you wait: the film starts
// at once, a background scan builds the index while it plays (saved on the device), and a jump
// to a part not scanned yet finds its place by estimating where that moment sits in the file.

/** Reads a file through the app's own data sources (local files and smb://). */
@UnstableApi
internal class DataSourceByteSource(
    private val uri: Uri,
    factory: DataSource.Factory,
    knownLength: Long? = null,
) : ByteSource {
    private val dataSource: DataSource = factory.createDataSource()

    override val length: Long = knownLength ?: run {
        try {
            val declared = dataSource.open(DataSpec.Builder().setUri(uri).build())
            if (declared == C.LENGTH_UNSET.toLong()) -1L else declared
        } catch (_: IOException) {
            -1L
        } finally {
            try { dataSource.close() } catch (_: IOException) {}
        }
    }

    override fun read(position: Long, count: Int): ByteArray {
        val wanted = if (length >= 0) minOf(count.toLong(), length - position).toInt() else count
        if (wanted <= 0) return EMPTY
        return try {
            dataSource.open(
                DataSpec.Builder().setUri(uri).setPosition(position).setLength(wanted.toLong()).build(),
            )
            val out = ByteArray(wanted)
            var got = 0
            while (got < wanted) {
                val n = dataSource.read(out, got, wanted - got)
                if (n < 0) break
                com.sole.cinevault.playback.PlaybackIo.indexerRead(n)
                got += n
            }
            if (got == wanted) out else out.copyOf(got)
        } catch (_: IOException) {
            EMPTY
        } finally {
            try { dataSource.close() } catch (_: IOException) {}
        }
    }

    fun release() {
        try { dataSource.close() } catch (_: IOException) {}
    }

    private companion object {
        val EMPTY = ByteArray(0)
    }
}

/** A seek map backed by the live index: scanned pieces first, then the jump-ahead for the rest. */
@UnstableApi
internal class LiveSeekMap(
    private val session: IndexSession,
    private val durationUs: Long,
) : SeekMap {
    override fun isSeekable(): Boolean = true

    override fun getDurationUs(): Long = durationUs

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        val point = session.seekPoint(timeUs) ?: return SeekMap.SeekPoints(SeekPoint.START)
        val here = SeekPoint(point.timeUs, point.offset)
        val next = session.live.nextAfter(timeUs)
        if (next == null || point.timeUs >= timeUs || next.timeUs <= point.timeUs) return SeekMap.SeekPoints(here)
        return SeekMap.SeekPoints(here, SeekPoint(next.timeUs, next.offset))
    }
}

/** Wraps a stock reader (Matroska or fragmented MP4) and swaps an "unseekable" map for a live one. */
@UnstableApi
internal class IndexingExtractor(
    private val delegate: Extractor,
    private val uri: Uri,
    private val dataSources: DataSource.Factory,
    private val newIndexer: () -> FormatIndexer,
) : Extractor {
    private var session: IndexSession? = null

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)

            override fun endTracks() = output.endTracks()

            override fun seekMap(seekMap: SeekMap) {
                output.seekMap(if (seekMap.isSeekable) seekMap else upgraded(seekMap))
            }
        })
    }

    @Throws(IOException::class)
    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int =
        delegate.read(input, seekPosition)

    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)

    override fun release() {
        session?.let { SeekIndexSessions.release(it) }
        session = null
        delegate.release()
    }

    private fun upgraded(original: SeekMap): SeekMap {
        val s = SeekIndexSessions.acquire(uri, dataSources, newIndexer) ?: return original
        val declared = if (original.durationUs != C.TIME_UNSET) original.durationUs else -1L
        val duration = s.resolveDuration(declared)
        if (duration <= 0L) {
            SeekIndexSessions.release(s)
            return original
        }
        session = s
        // B11-02 evidence: whether this file plays with the background-built seek index.
        com.sole.cinevault.glasses.GlassesTrace.event("seek index live durationMs=${duration / 1000} scanner=${s.hasScanner()}")
        return LiveSeekMap(s, duration)
    }
}

/** The stock extractor list, with Matroska and fragmented MP4 files on the device or a share given the scan fallback. */
@UnstableApi
internal class IndexingExtractorsFactory(
    private val dataSources: DataSource.Factory,
    private val base: DefaultExtractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true),
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> = base.createExtractors()

    override fun createExtractors(
        uri: Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> {
        val scheme = uri.scheme?.lowercase()
        val scannable = scheme != "http" && scheme != "https"
        return base.createExtractors(uri, responseHeaders)
            .map {
                when {
                    !scannable -> it
                    it is MatroskaExtractor ->
                        IndexingExtractor(it, uri, dataSources) { MkvIndexer() }
                    it is FragmentedMp4Extractor ->
                        IndexingExtractor(it, uri, dataSources) { Mp4Indexer() }
                    else -> it
                }
            }
            .toTypedArray()
    }
}
