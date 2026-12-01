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
// and builds its own index. This does the same: when an MKV reports "no seek table", the
// clusters are scanned once (MkvClusterScanner) and a real seek map is handed to the player.

/** Remembers scanned indexes so re-opening a film does not scan it again. */
internal object SeekIndexCache {
    private const val MAX_ENTRIES = 24
    private val entries = object : LinkedHashMap<String, ClusterIndex>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ClusterIndex>?) = size > MAX_ENTRIES
    }

    @Synchronized
    fun get(key: String): ClusterIndex? = entries[key]

    @Synchronized
    fun put(key: String, index: ClusterIndex) {
        // A partial index is not kept: next time the scan gets a fresh try.
        if (index.complete) entries[key] = index
    }
}

/** Reads a file through the app's own data sources (local files and smb://). */
@UnstableApi
internal class DataSourceByteSource(
    private val uri: Uri,
    factory: DataSource.Factory,
) : ByteSource {
    private val dataSource: DataSource = factory.createDataSource()

    override val length: Long = run {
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

/** A seek map backed by the scanned cluster list. */
@UnstableApi
internal class ClusterSeekMap(
    private val index: ClusterIndex,
    private val durationUs: Long,
) : SeekMap {
    override fun isSeekable(): Boolean = true

    override fun getDurationUs(): Long = durationUs

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        val i = index.floorIndex(timeUs.coerceAtLeast(0L))
        if (i < 0) return SeekMap.SeekPoints(SeekPoint.START)
        val here = SeekPoint(index.timesUs[i], index.offsets[i])
        if (index.timesUs[i] >= timeUs || i + 1 >= index.size) return SeekMap.SeekPoints(here)
        return SeekMap.SeekPoints(here, SeekPoint(index.timesUs[i + 1], index.offsets[i + 1]))
    }
}

/** Wraps a stock reader (Matroska or fragmented MP4) and swaps an "unseekable" map for a scanned one. */
@UnstableApi
internal class IndexingExtractor(
    private val delegate: Extractor,
    private val uri: Uri,
    private val dataSources: DataSource.Factory,
    private val scan: (ByteSource, () -> Boolean) -> ClusterIndex?,
) : Extractor {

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

    override fun release() = delegate.release()

    private fun upgraded(original: SeekMap): SeekMap {
        val source = DataSourceByteSource(uri, dataSources)
        try {
            val key = "$uri|${source.length}"
            val index = SeekIndexCache.get(key) ?: scan(source) { Thread.currentThread().isInterrupted }?.also { SeekIndexCache.put(key, it) }
            if (index == null || index.size < 2) return original
            val declared = original.durationUs
            return ClusterSeekMap(index, if (declared != C.TIME_UNSET) declared else index.durationUs)
        } finally {
            source.release()
        }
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
                        IndexingExtractor(it, uri, dataSources) { src, cancelled ->
                            MkvClusterScanner.scan(src, isCancelled = cancelled)
                        }
                    it is FragmentedMp4Extractor ->
                        IndexingExtractor(it, uri, dataSources) { src, cancelled ->
                            Mp4FragmentScanner.scan(src, isCancelled = cancelled)
                        }
                    else -> it
                }
            }
            .toTypedArray()
    }
}
