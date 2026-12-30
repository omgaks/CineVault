package com.sole.cinevault.mediainfo

import com.sole.cinevault.playback.seekindex.ByteSource
import com.sole.cinevault.playback.seekindex.MkvClusterScanner
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

internal data class MediaChapter(val startMs: Long?, val title: String? = null)

/**
 * Chapter marks from Matroska/WebM and from MP4's "chpl" list. Media3's inspector doesn't report
 * them. Only element headers and the chapter list itself are read, never picture or sound, and
 * every step is bounded so a damaged file can't keep the reader busy.
 * MP4 files that carry chapters only as a text track (some QuickTime files) report none.
 */
internal object ChapterReader {
    private const val MAX_CHAPTERS = 1_000
    private const val MAX_LIST_BYTES = 2_000_000L
    private const val MAX_HOPS = 400
    private const val SEEK_HEAD = 0x114D9B74L; private const val SEEK = 0x4DBBL; private const val SEEK_ID = 0x53ABL; private const val SEEK_POSITION = 0x53ACL
    private const val EDITION = 0x45B9L; private const val ATOM = 0xB6L; private const val START = 0x91L; private const val HIDDEN = 0x98L
    private const val DISPLAY = 0x80L; private const val TEXT = 0x85L

    /** Empty when the file has none; null when it couldn't be read or the container isn't covered. */
    fun read(file: File): List<MediaChapter>? = try {
        RandomAccessFile(file, "r").use { raf ->
            read(object : ByteSource {
                override val length = raf.length()
                override fun read(position: Long, count: Int): ByteArray {
                    if (position !in 0 until length || count <= 0) return ByteArray(0)
                    raf.seek(position)
                    val out = ByteArray(minOf(count.toLong(), length - position).toInt())
                    raf.readFully(out); return out
                }
            })
        }
    } catch (_: IOException) { null }

    internal fun read(source: ByteSource): List<MediaChapter>? {
        val head = source.read(0, 12)
        if (head.size < 12) return null
        return when {
            number(head, 0, 4) == MkvClusterScanner.ID_EBML -> matroska(source)
            String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> mp4(source)
            else -> null
        }
    }

    private fun number(b: ByteArray, at: Int, n: Int): Long { var v = 0L; for (i in 0 until n) v = v shl 8 or (b[at + i].toLong() and 0xFF); return v }

    private class Child(val id: Long, val from: Int, val to: Int)

    private fun children(b: ByteArray, from: Int, to: Int): List<Child> {
        val out = mutableListOf<Child>(); var at = from
        while (at < to && out.size < MAX_CHAPTERS * 4) {
            val id = MkvClusterScanner.readId(b, at) ?: break
            val size = MkvClusterScanner.readSize(b, at + id.second) ?: break
            val start = at + id.second + size.second
            if (size.first < 0 || size.first > to - start) break
            at = start + size.first.toInt(); out += Child(id.first, start, at)
        }
        return out
    }
    private fun Child.number(b: ByteArray) = if (to - from in 1..8) number(b, from, to - from) else 0L

    private fun matroska(source: ByteSource): List<MediaChapter>? {
        val ebml = MkvClusterScanner.readElement(source, 0) ?: return null
        val segment = MkvClusterScanner.readElement(source, ebml.dataStart + ebml.size) ?: return null
        if (ebml.size < 0 || segment.id != MkvClusterScanner.ID_SEGMENT) return null
        var listed: Long? = null
        var at = segment.dataStart
        repeat(MAX_HOPS) {
            val e = MkvClusterScanner.readElement(source, at) ?: return chaptersAt(source, listed)
            when (e.id) {
                MkvClusterScanner.ID_CHAPTERS -> return chapters(source, e)
                // Chapters written after the film are found through the file's own index.
                MkvClusterScanner.ID_CLUSTER -> return chaptersAt(source, listed)
                SEEK_HEAD -> if (e.size in 1..65_536) {
                    val b = source.read(e.dataStart, e.size.toInt())
                    children(b, 0, b.size).filter { it.id == SEEK }.forEach { s ->
                        val parts = children(b, s.from, s.to)
                        if (parts.any { it.id == SEEK_ID && it.number(b) == MkvClusterScanner.ID_CHAPTERS })
                            parts.firstOrNull { it.id == SEEK_POSITION }?.let { listed = segment.dataStart + it.number(b) }
                    }
                }
            }
            if (e.size < 0) return chaptersAt(source, listed)
            at = e.dataStart + e.size
        }
        return chaptersAt(source, listed)
    }

    private fun chaptersAt(source: ByteSource, at: Long?): List<MediaChapter>? {
        if (at == null) return emptyList()
        return MkvClusterScanner.readElement(source, at)?.takeIf { it.id == MkvClusterScanner.ID_CHAPTERS }?.let { chapters(source, it) }
    }

    private fun chapters(source: ByteSource, e: MkvClusterScanner.Element): List<MediaChapter>? {
        if (e.size !in 0..MAX_LIST_BYTES) return null
        val b = source.read(e.dataStart, e.size.toInt())
        // One edition: alternative cuts would otherwise be listed on top of each other.
        val edition = children(b, 0, b.size).firstOrNull { it.id == EDITION } ?: return emptyList()
        return children(b, edition.from, edition.to).filter { it.id == ATOM }.mapNotNull { atom ->
            val parts = children(b, atom.from, atom.to)
            if (parts.any { it.id == HIDDEN && it.number(b) == 1L }) return@mapNotNull null
            val title = parts.firstOrNull { it.id == DISPLAY }?.let { d -> children(b, d.from, d.to).firstOrNull { it.id == TEXT } }
            MediaChapter((parts.firstOrNull { it.id == START }?.number(b) ?: 0L) / 1_000_000, title?.let { text(b, it.from, it.to) })
        }.take(MAX_CHAPTERS)
    }

    private fun text(b: ByteArray, from: Int, to: Int) = String(b, from, to - from, Charsets.UTF_8).trimEnd('\u0000').trim().take(200).ifEmpty { null }

    /** Finds a box of [type] between [from] and [to]; returns where its content starts and ends. */
    private fun box(source: ByteSource, type: String, from: Long, to: Long): LongRange? {
        var at = from
        repeat(MAX_HOPS) {
            val h = source.read(at, 16); if (h.size < 8) return null
            val short = number(h, 0, 4)
            val size = when (short) { 0L -> to - at; 1L -> if (h.size < 16) return null else number(h, 8, 8); else -> short }
            val header = if (short == 1L) 16 else 8
            if (size < header || size > to - at) return null
            if (String(h, 4, 4, Charsets.ISO_8859_1) == type) return at + header until at + size
            at += size
        }
        return null
    }

    private fun mp4(source: ByteSource): List<MediaChapter>? {
        val moov = box(source, "moov", 0, source.length) ?: return null
        val udta = box(source, "udta", moov.first, moov.last + 1) ?: return emptyList()
        val chpl = box(source, "chpl", udta.first, udta.last + 1) ?: return emptyList()
        if (chpl.last - chpl.first >= MAX_LIST_BYTES) return null
        val b = source.read(chpl.first, (chpl.last - chpl.first + 1).toInt())
        if (b.size < 5) return null
        var at = if (b[0].toInt() == 0) 4 else 8
        if (at >= b.size) return null
        val out = mutableListOf<MediaChapter>()
        repeat(b[at++].toInt() and 0xFF) {
            if (at + 9 > b.size) return out
            val start = number(b, at, 8) / 10_000; val n = b[at + 8].toInt() and 0xFF; at += 9
            if (at + n > b.size) return out
            out += MediaChapter(start, text(b, at, at + n)); at += n
        }
        return out
    }
}
