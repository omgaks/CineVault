package com.sole.cinevault.picture.visual

import com.sole.cinevault.picture.PictureClassification
import com.sole.cinevault.picture.PictureClassificationCombiner
import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent
import com.sole.cinevault.picture.PictureEvidenceSource
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic frames only (no real footage): cel-style fills with ink outlines, grainy natural
 * imagery, and clean smooth CGI shading. These prove the measurements and rules behave as
 * designed; accuracy on real films is a device validation step.
 */
class PictureFrameAnalysisTest {
    private val w = 256
    private val h = 144

    private fun rgb(r: Int, g: Int, b: Int) =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun anime(seed: Int): PictureFrame {
        val rnd = Random(seed)
        val px = IntArray(w * h) { rgb(80 + rnd.nextInt(150), 80 + rnd.nextInt(150), 80 + rnd.nextInt(150)) }
            .let { val c = it[0]; IntArray(w * h) { c } }
        repeat(6) {
            val x0 = rnd.nextInt(w - 90); val y0 = rnd.nextInt(h - 60)
            val x1 = x0 + 30 + rnd.nextInt(60); val y1 = y0 + 20 + rnd.nextInt(40)
            val fill = rgb(40 + rnd.nextInt(210), 40 + rnd.nextInt(210), 40 + rnd.nextInt(210))
            for (y in y0 until y1) for (x in x0 until x1) {
                val ink = y < y0 + 2 || y >= y1 - 2 || x < x0 + 2 || x >= x1 - 2
                px[y * w + x] = if (ink) rgb(20, 20, 20) else fill
            }
        }
        return PictureFrame(w, h, px)
    }

    private fun film(seed: Int): PictureFrame {
        val rnd = Random(seed)
        fun grain(sd: Double) = (rnd.nextDouble() + rnd.nextDouble() + rnd.nextDouble() - 1.5) * 2 * sd
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val shared = grain(6.0)
            if (x in 100 until 150 && y in 40 until 100) {
                rgb((200 + grain(5.0)).toInt(), (150 + grain(5.0)).toInt(), (120 + grain(5.0)).toInt())
            } else {
                rgb((90 + 60 * sin(x / 23.0 + seed) + shared + grain(3.0)).toInt(),
                    (80 + 50 * cos(y / 17.0) + shared + grain(3.0)).toInt(),
                    (70 + 40 * sin((x + y) / 31.0) + shared + grain(3.0)).toInt())
            }
        }
        return PictureFrame(w, h, px)
    }

    private fun cgi(seed: Int): PictureFrame {
        val cx = 80 + seed * 10; val cy = 70
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val d = sqrt(((x - cx) * (x - cx) + (y - cy) * (y - cy)).toDouble())
            val wave = 25 * sin(x / 40.0 + seed)
            rgb((120 + 100 * exp(-d / 60) + wave).toInt(), (90 + 80 * exp(-d / 90) + wave).toInt(),
                (150 - 60 * exp(-d / 50) + wave).toInt())
        }
        return PictureFrame(w, h, px)
    }

    private fun voteOf(frame: PictureFrame, layout: PictureFrameLayout = PictureFrameLayout.FLAT) =
        (PictureFrameAnalyzer.read(frame, layout) as FrameReading.Accepted).vote

    @Test fun `cel fills with ink outlines vote anime`() {
        repeat(3) { assertEquals(PictureContent.ANIME, voteOf(anime(it))) }
    }

    @Test fun `grainy natural imagery votes film`() {
        repeat(3) { assertEquals(PictureContent.FILM, voteOf(film(it))) }
    }

    @Test fun `clean smooth shading without outlines votes animation`() {
        repeat(3) { assertEquals(PictureContent.ANIMATION, voteOf(cgi(it))) }
    }

    @Test fun `black, credits and fades are rejected`() {
        val black = PictureFrame(w, h, IntArray(w * h) { rgb(3, 3, 3) })
        assertTrue(PictureFrameAnalyzer.read(black) is FrameReading.Rejected)
        val credits = IntArray(w * h) { rgb(5, 5, 5) }
        for (y in 60 until 66) for (x in 90 until 170 step 3) credits[y * w + x] = rgb(240, 240, 240)
        // White text on black is caught as dark or credits; either way it never votes.
        assertTrue(PictureFrameAnalyzer.read(PictureFrame(w, h, credits)) is FrameReading.Rejected)
        val fade = PictureFrame(w, h, IntArray(w * h) { rgb(120, 120, 120) })
        assertEquals(FrameReading.Rejected(FrameRejection.FLAT_OR_FADE), PictureFrameAnalyzer.read(fade))
    }

    @Test fun `letterbox bars are removed before measuring`() {
        val inner = anime(1)
        val barred = IntArray(w * (h + 40)) { rgb(0, 0, 0) }
        System.arraycopy(inner.argb, 0, barred, 20 * w, inner.argb.size)
        val cropped = PictureFrameAnalyzer.cropLetterbox(PictureFrame(w, h + 40, barred))!!
        assertTrue(cropped.height <= h + 2)
        assertEquals(PictureContent.ANIME, voteOf(PictureFrame(w, h + 40, barred)))
    }

    @Test fun `side-by-side frames are analysed one eye at a time`() {
        val left = anime(2)
        val packed = IntArray(w * 2 * h)
        for (y in 0 until h) {
            System.arraycopy(left.argb, y * w, packed, y * 2 * w, w)
            System.arraycopy(left.argb, y * w, packed, y * 2 * w + w, w)
        }
        val frame = PictureFrame(w * 2, h, packed)
        assertEquals(w, PictureFrameAnalyzer.cropEye(frame, PictureFrameLayout.SIDE_BY_SIDE).width)
        assertEquals(PictureContent.ANIME, voteOf(frame, PictureFrameLayout.SIDE_BY_SIDE))
        val tb = PictureFrame(w, h * 2, left.argb + left.argb)
        assertEquals(h, PictureFrameAnalyzer.cropEye(tb, PictureFrameLayout.TOP_BOTTOM).height)
    }

    @Test fun `half packed eyes are measured at their true shape`() {
        val half = PictureFrame(w, h, IntArray(w * h) { rgb(it % 255, 90, 40) })
        assertTrue(PictureFrameAnalyzer.halfPacked(half, PictureFrameLayout.SIDE_BY_SIDE))
        val eye = PictureFrameAnalyzer.cropEye(half, PictureFrameLayout.SIDE_BY_SIDE)
        assertEquals(w, eye.width)
        assertEquals(h, eye.height)
        assertEquals(eye.argb[0], eye.argb[1]) // doubled columns, not invented detail
        val fullSbs = PictureFrame(w * 2, h, IntArray(w * 2 * h))
        assertFalse(PictureFrameAnalyzer.halfPacked(fullSbs, PictureFrameLayout.SIDE_BY_SIDE))
        val halfTb = PictureFrame(w, h, IntArray(w * h))
        assertTrue(PictureFrameAnalyzer.halfPacked(halfTb, PictureFrameLayout.TOP_BOTTOM))
        assertEquals(h, PictureFrameAnalyzer.cropEye(halfTb, PictureFrameLayout.TOP_BOTTOM).height)
        assertFalse(PictureFrameAnalyzer.halfPacked(half, PictureFrameLayout.FLAT))
    }

    @Test fun `summary names rejection reasons and votes`() {
        val black = PictureFrame(w, h, IntArray(w * h) { rgb(3, 3, 3) })
        val line = PictureFrameAnalyzer.summary(listOf(PictureFrameAnalyzer.read(black), PictureFrameAnalyzer.read(anime(1))))
        assertTrue(line, line.contains("DARK=1"))
        assertTrue(line, line.contains("(noise="))
    }

    @Test fun `majority rules give medium, three frames low, splits stay undecided`() {
        val five = List(5) { PictureFrameAnalyzer.read(anime(it)) } + PictureFrameAnalyzer.read(film(0))
        val strong = PictureFrameAnalyzer.verdict(five)
        assertEquals(PictureContent.ANIME, strong.content)
        assertEquals(PictureConfidence.MEDIUM, strong.confidence)

        val three = PictureFrameAnalyzer.verdict(List(3) { PictureFrameAnalyzer.read(cgi(it)) })
        assertEquals(PictureContent.ANIMATION, three.content)
        assertEquals(PictureConfidence.LOW, three.confidence)

        val hybrid = PictureFrameAnalyzer.verdict(List(3) { PictureFrameAnalyzer.read(anime(it)) } +
            List(3) { PictureFrameAnalyzer.read(film(it)) })
        assertNull(hybrid.content)
        assertTrue(hybrid.mixed)

        val tooFew = PictureFrameAnalyzer.verdict(listOf(PictureFrameAnalyzer.read(anime(0))))
        assertNull(tooFew.content)
        assertFalse(tooFew.mixed)
    }

    @Test fun `six samples avoid the opening and the credits`() {
        val times = PictureFrameAnalyzer.sampleTimesMs(100 * 60_000L)
        assertEquals(6, times.size)
        assertTrue(times.first() >= 12 * 60_000L)
        assertTrue(times.last() <= 85 * 60_000L)
        assertTrue(PictureFrameAnalyzer.sampleTimesMs(60_000L).isEmpty())
    }

    @Test fun `every new look uses other moments inside the same safe range`() {
        val film = 100 * 60_000L
        val looks = (0..4).map { PictureFrameAnalyzer.sampleTimesMs(film, look = it) }
        looks.forEach { t ->
            assertEquals(6, t.size)
            assertTrue(t.first() >= 12 * 60_000L && t.last() <= 85 * 60_000L && t == t.sorted())
        }
        for (a in 0..3) assertTrue("look $a", looks[a].zip(looks[a + 1]).count { (x, y) -> kotlin.math.abs(x - y) > 60_000L } >= 5)
    }

    @Test fun `eligibility skips network, protected, HDR, above 4K and short clips`() {
        fun check(path: String = "/storage/x.mkv", stream: Boolean = false, drm: Boolean = false,
                  hdr: Boolean = false, height: Int = 1080, duration: Long = 5_400_000L) =
            PictureVisualEligibility.check(path, stream, drm, hdr, 1920, height, duration).allowed
        assertTrue(check())
        assertTrue(check(path = "content://media/1"))
        assertFalse(check(path = "smb://nas/x.mkv"))
        assertFalse(check(stream = true))
        assertFalse(check(drm = true))
        assertFalse(check(hdr = true))
        assertFalse(check(height = 4320))
        assertFalse(check(duration = 60_000L))
        assertFalse(check(duration = 0L))
    }

    private fun verdict(content: PictureContent?, confidence: PictureConfidence = PictureConfidence.MEDIUM, mixed: Boolean = false) =
        VisualVerdict(content, confidence, if (mixed || content != null) 6 else 1, 0, emptyMap(), "test")

    @Test fun `reliable library metadata is never overruled by the picture`() {
        val library = PictureClassification(PictureContent.FILM, PictureConfidence.HIGH, PictureEvidenceSource.LIBRARY, "genres")
        val result = PictureClassificationCombiner.combine(library, verdict(PictureContent.ANIME))
        assertEquals(PictureContent.FILM, result.content)
        assertTrue(result.conflict!!.contains("anime"))
        assertEquals(PictureEvidenceSource.COMBINED,
            PictureClassificationCombiner.combine(library, verdict(PictureContent.FILM)).source)
    }

    @Test fun `visual-only results stay low confidence and never unlock heavy anime stages`() {
        val result = PictureClassificationCombiner.combine(PictureClassification.SAFE_FALLBACK, verdict(PictureContent.ANIME))
        assertEquals(PictureContent.ANIME, result.content)
        assertEquals(PictureConfidence.LOW, result.confidence)
        assertEquals(PictureEvidenceSource.VISUAL, result.source)
        assertTrue(result.conservative)
        assertFalse(result.heavyAnimeEligible)
    }

    @Test fun `picture resolves the art style of library animation`() {
        val donghua = PictureClassification(PictureContent.ANIMATION, PictureConfidence.MEDIUM,
            PictureEvidenceSource.LIBRARY, "animated, Chinese or Korean origin")
        assertEquals(PictureContent.ANIME, PictureClassificationCombiner.combine(donghua, verdict(PictureContent.ANIME)).content)
        // A low-confidence visual result is not enough to change it.
        assertEquals(PictureContent.ANIMATION, PictureClassificationCombiner.combine(
            donghua, verdict(PictureContent.ANIME, PictureConfidence.LOW)).content)
    }

    @Test fun `mixed frames and manual choices change nothing`() {
        val library = PictureClassification(PictureContent.ANIMATION, PictureConfidence.MEDIUM, PictureEvidenceSource.LIBRARY, "x")
        assertEquals(PictureContent.ANIMATION, PictureClassificationCombiner.combine(library, verdict(null, mixed = true)).content)
        val manual = PictureClassification.manual(PictureContent.FILM)
        assertEquals(manual, PictureClassificationCombiner.combine(manual, verdict(PictureContent.ANIME)))
    }

    private fun id(size: Long = 100L, modified: Long = 5L, layout: PictureFrameLayout = PictureFrameLayout.FLAT,
                   durationSec: Long = 6000L, path: String = "/storage/films/x.mkv") =
        VisualIdentity(path, size, modified, layout, durationSec)

    @Test fun `cache keys change with the file, packing, duration and rules, and hold no path`() {
        val base = PictureVisualCache.key(id())
        assertNotEquals(base, PictureVisualCache.key(id(size = 101L)))
        assertNotEquals(base, PictureVisualCache.key(id(modified = 6L)))
        assertNotEquals(base, PictureVisualCache.key(id(layout = PictureFrameLayout.SIDE_BY_SIDE)))
        assertNotEquals(base, PictureVisualCache.key(id(durationSec = 5999L)))
        assertNotEquals(base, PictureVisualCache.key(id(), version = 99))
        assertNotEquals(PictureVisualCache.key(id(path = "content://a/1", size = 0, modified = 0)),
            PictureVisualCache.key(id(path = "content://a/1", size = 0, modified = 9)))
        assertFalse(base.contains("films"))
    }

    @Test fun `cached results keep votes, reason and mixed or undecided state`() {
        val decided = VisualVerdict(PictureContent.ANIME, PictureConfidence.MEDIUM, 5, 1,
            mapOf(PictureContent.ANIME to 4, PictureContent.FILM to 1), "4 of 5 frames agree", 0.002f)
        val back = PictureVisualCache.decode(PictureVisualCache.encode(decided, 42L))!!
        assertEquals(decided, back)

        val mixed = VisualVerdict(null, PictureConfidence.LOW, 6, 0,
            mapOf(PictureContent.ANIME to 3, PictureContent.FILM to 3), "frames disagree (mixed or hybrid)", 0.004f)
        val mixedBack = PictureVisualCache.decode(PictureVisualCache.encode(mixed, 1L))!!
        assertEquals(mixed, mixedBack)
        assertTrue(mixedBack.mixed)

        val undecided = VisualVerdict(null, PictureConfidence.LOW, 2, 4, emptyMap(), "too few usable frames")
        val undecidedBack = PictureVisualCache.decode(PictureVisualCache.encode(undecided, 1L))!!
        assertEquals(undecided, undecidedBack)
        assertFalse(undecidedBack.mixed)

        // Older-format entries are simply recomputed.
        assertNull(PictureVisualCache.decode("ANIME,MEDIUM,5,1,0.002,42"))
    }

    @Test fun `runtime checks stop for title, setting, background, playback strain and device pressure`() {
        fun stop(same: Boolean = true, auto: Boolean = true, visible: Boolean = true, pressure: Boolean = false, device: String? = null) =
            PictureVisualEligibility.runtimeStop(same, auto, visible, pressure, device)
        assertNull(stop())
        assertEquals("title changed", stop(same = false))
        assertEquals("Auto or enhancement switched off", stop(auto = false))
        assertEquals("app in background", stop(visible = false))
        assertEquals("playback under pressure", stop(pressure = true))
        assertEquals("device is warm", stop(device = "device is warm"))
        assertFalse(PictureVisualEligibility.check("/x.mkv", false, false, false, 1920, 1080, 5_400_000L, lowRamDevice = true).allowed)
    }
}
