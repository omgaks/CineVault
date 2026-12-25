package com.sole.cinevault.mediainfo

import com.sole.cinevault.playback.seekindex.ByteSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-17: setup data written by x264 and x265 from FFmpeg's test pattern, and hand-built chapter lists. */
class MediaReadersTest {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    private fun avc(s: String) = CodecSetupReader.read("video/avc", listOf(hex("00000001$s"), hex("0000000168ee3cb0")))

    @Test fun h264FullHdHidesItsEightPaddingRows() {
        assertEquals(CodecSetup("4:2:0", 8, "Progressive", null, 1920, 1088, listOf(0, 0, 0, 8)),
            avc("67640028acd940780227e5c044000003000400000300c03c60c658"))
    }

    @Test fun h264ProfessionalFormats() {
        assertEquals("4:2:2", avc("677a0028b6cd94078044fcb8088000000300800000180f8b16cb")!!.chroma)
        assertEquals(10, avc("677a0028b6cd94078044fcb8088000000300800000180f8b16cb")!!.bitDepth)
        val full = avc("67f4001e919b281405ff1380880000030008000003019078b16cb0")!!
        assertEquals("4:4:4", full.chroma); assertEquals(640, full.codedWidth); assertEquals(listOf(0, 0, 0, 8), full.crop)
    }

    @Test fun interlacedCodingCountsTwoFieldsPerFrame() {
        assertEquals(CodecSetup("4:2:0", 8, "Interlaced coding allowed", null, 720, 576, null), avc("6764001eacd940b424d8088000000300800000190f8a14cb"))
    }

    @Test fun hevcMain10ReadsThroughTheParameterSetsBeforeIt() {
        val sps = "420101022000000300900000030000030078a002d080331f2365959a4932bc05a02000000300200000030301"
        val setup = CodecSetupReader.read("video/hevc", listOf(hex("0000000140010c01ffff00000001" + sps + "000000014401c172b46240")))!!
        assertEquals(CodecSetup("4:2:0", 10, "Progressive", "Main", 1440, 816, listOf(0, 0, 0, 6)), setup)
    }

    @Test fun damagedOrUnknownSetupSaysNothing() {
        assertNull(avc("6764"))
        assertNull(avc("67640028ac"))
        assertNull(avc("6764002800000000000000000000"))
        assertNull(CodecSetupReader.read("video/av01", listOf(hex("0a0b"))))
        assertNull(CodecSetupReader.read("video/avc", emptyList()))
        val good = "67640028acd940780227e5c044000003000400000300c03c60c658"
        // Cut at every length: never a crash.
        for (n in 2..good.length step 2) avc(good.take(n))
    }

    // ── 3D signalling inside the stream (bytes written by x264 --frame-packing) ──

    private fun sei(payload: String, type: String = "06") = CodecSetupReader.streamStereo("video/avc", hex("0000000109100000000167640028ac000001$type$payload" + "0000016588840033ff"))

    @Test fun framePackingFromX264() {
        assertEquals(StreamStereo("sbs", false), sei("2d07818100000300012080"))
        assertEquals(StreamStereo("tb", false), sei("2d07820100000300012080"))
        assertEquals("interleaved", sei("2d05804100012080")!!.code)
        // Behind another message (an encoder signature), as real files have it.
        assertEquals("sbs", sei("0502aabb2d07818100000300012080")!!.code)
        assertNull(sei("0502aabb80")); assertNull(sei("2d01c080")) // none; cancelled
        assertNull(sei("2dff")); assertNull(CodecSetupReader.streamStereo("video/av01", ByteArray(9)))
    }

    @Test fun hevcPrefixMessageAndMvcSecondView() {
        assertEquals("tb", CodecSetupReader.streamStereo("video/hevc", hex("000001" + "4e01" + "2d07820100000300012080"))!!.code)
        assertEquals("mvc", sei("80002a", type = "6f")!!.code)
    }

    @Test fun containerAndStreamMustAgree() {
        val plain = MediaTrack(MediaTrack.VIDEO, "video/avc", width = 1920, height = 1080)
        val read = mergedStereo(plain, StreamStereo("sbs", true))
        assertEquals("sbs", read.stereo); assertEquals(true, read.stereoInStream); assertEquals(true, read.rightEyeFirst)
        assertEquals("conflict", mergedStereo(plain.copy(stereo = "tb"), StreamStereo("sbs")).stereo)
        assertEquals("tb", mergedStereo(plain.copy(stereo = "tb"), StreamStereo("tb")).stereo)
        assertEquals(plain, mergedStereo(plain, null))
    }

    @Test fun thePlayerTrustsAStoredLayoutOnlyForTheSameFrameSize() {
        val sbs = MediaTrack(MediaTrack.VIDEO, width = 1920, height = 1080, stereo = "sbs")
        assertEquals(com.sole.cinevault.glasses.stereo.StereoPlaybackMode.SIDE_BY_SIDE, signalledLayout(sbs, 1920, 1080))
        assertNull(signalledLayout(sbs, 3840, 2160)); assertNull(signalledLayout(sbs.copy(stereo = "conflict"), 1920, 1080)); assertNull(signalledLayout(null, 1, 1))
    }

    // ── Chapters ──

    private class Bytes(val data: ByteArray) : ByteSource {
        override val length = data.size.toLong()
        override fun read(position: Long, count: Int) =
            if (position !in 0 until length || count <= 0) ByteArray(0) else data.copyOfRange(position.toInt(), minOf(length, position + count).toInt())
    }
    private fun el(id: String, vararg body: ByteArray): ByteArray {
        val b = body.fold(ByteArray(0)) { a, x -> a + x }
        return hex(id) + byteArrayOf((0x40 or (b.size shr 8)).toByte(), b.size.toByte()) + b
    }
    private fun num(v: Long) = ByteArray(8) { (v shr (56 - it * 8)).toByte() }
    private fun atom(ms: Long, title: String, hidden: Boolean = false) = el("b6", el("91", num(ms * 1_000_000)),
        if (hidden) el("98", byteArrayOf(1)) else ByteArray(0), el("80", el("85", title.toByteArray())))
    private val list = el("1043a770", el("45b9", atom(0, "Opening"), atom(61_500, "\u00c9t\u00e9"), atom(90_000, "Skip", hidden = true)), el("45b9", atom(5, "Other cut")))
    private val expected = listOf(MediaChapter(0, "Opening"), MediaChapter(61_500, "\u00c9t\u00e9"))
    private val ebml = el("1a45dfa3", el("4282", "webm".toByteArray()))

    @Test fun matroskaChaptersBeforeTheFilm() {
        assertEquals(expected, ChapterReader.read(Bytes(ebml + el("18538067", el("1549a966", ByteArray(5)), list, el("1f43b675", ByteArray(40))))))
        assertEquals(emptyList<MediaChapter>(), ChapterReader.read(Bytes(ebml + el("18538067", el("1f43b675", ByteArray(40))))))
    }

    @Test fun matroskaChaptersAfterTheFilmAreFoundThroughTheIndex() {
        val film = el("1f43b675", ByteArray(300))
        fun head(at: Long) = el("114d9b74", el("4dbb", el("53ab", hex("1043a770")), el("53ac", num(at))))
        val at = (head(0).size + film.size).toLong()
        assertEquals(expected, ChapterReader.read(Bytes(ebml + el("18538067", head(at), film, list))))
        // An index that points nowhere is "can't tell", not "none".
        assertNull(ChapterReader.read(Bytes(ebml + el("18538067", head(3), film, list))))
    }

    private fun box(type: String, vararg body: ByteArray): ByteArray {
        val b = body.fold(ByteArray(0)) { a, x -> a + x }
        return num((b.size + 8).toLong()).copyOfRange(4, 8) + type.toByteArray() + b
    }

    @Test fun mp4ChapterList() {
        fun entry(ms: Long, t: String) = num(ms * 10_000) + byteArrayOf(t.toByteArray().size.toByte()) + t.toByteArray()
        val chpl = box("chpl", hex("0100000000000000"), byteArrayOf(2), entry(0, "Opening"), entry(61_500, "\u00c9t\u00e9"))
        val start = box("ftyp", "isom0000".toByteArray()) + box("mdat", ByteArray(64))
        assertEquals(expected, ChapterReader.read(Bytes(start + box("moov", box("mvhd", ByteArray(20)), box("udta", chpl)))))
        assertEquals(emptyList<MediaChapter>(), ChapterReader.read(Bytes(start + box("moov", box("mvhd", ByteArray(20))))))
        assertEquals(1, ChapterReader.read(Bytes(start + box("moov", box("udta", box("chpl", hex("0100000000000000"), byteArrayOf(9), entry(0, "Opening"))))))!!.size)
    }

    @Test fun brokenFilesNeverHangOrCrash() {
        val good = ebml + el("18538067", list, el("1f43b675", ByteArray(40)))
        for (n in 0..good.size) ChapterReader.read(Bytes(good.copyOf(n)))
        val random = java.util.Random(7)
        repeat(3_000) { val b = good.copyOf(); repeat(4) { b[random.nextInt(b.size)] = random.nextInt(256).toByte() }; ChapterReader.read(Bytes(b)) }
        assertNull(ChapterReader.read(Bytes(ByteArray(64))))
        assertTrue(ChapterReader.read(Bytes(ByteArray(3))) == null)
    }
}
