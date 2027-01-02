package com.sole.cinevault.picture.decision

import org.junit.Assert.*
import org.junit.Test

class PictureDecisionTest {
    private val now = "rev-2"
    private val libraryAnime = Signal(Source.LIBRARY, Kind.ANIME, Confidence.HIGH, "animated, Japanese original language")
    private val libraryFilm = Signal(Source.LIBRARY, Kind.FILM, Confidence.HIGH, "genres are not animation")
    private fun look(kind: Kind?, c: Confidence = Confidence.MEDIUM, rev: String = now) = Signal(Source.VISUAL, kind, c, "test look", rev)
    private fun auto(vararg s: Signal) = PictureDecider.decide(now, emptyList(), s.toList())
    private fun chosen(scope: Scope, kind: Kind?, rev: String? = now) = ManualChoice.byViewer(scope, kind, rev)

    @Test fun mononokeStaysAnimeAndTheLookIsCalledUnclearNotMixed() {
        // Three frames read as anime, three gave no answer, none read as anything else.
        val v = PictureDecider.visual(mapOf(Kind.ANIME to 3), usable = 6, revision = now)
        assertEquals(VisualAnswer.UNCLEAR, v.answer)
        val d = auto(libraryAnime, v.signal)
        assertEquals(Kind.ANIME, d.kind); assertEquals(Confidence.HIGH, d.confidence); assertTrue(d.heavyAnimeEligible)
        assertEquals("Anime, from your library: animated, Japanese original language. " +
            "Visual analysis gave no clear answer: most frames gave no clear answer.", d.explain())
    }

    @Test fun realSplitIsCalledSplit() {
        assertEquals(VisualAnswer.SPLIT, PictureDecider.visual(mapOf(Kind.ANIME to 3, Kind.FILM to 3), 6, now).answer)
        assertEquals(VisualAnswer.SPLIT, PictureDecider.visual(mapOf(Kind.ANIME to 4, Kind.FILM to 2), 6, now).answer)
        assertEquals(VisualAnswer.TOO_FEW, PictureDecider.visual(mapOf(Kind.ANIME to 2), 2, now).answer)
        assertEquals(VisualAnswer.UNCLEAR, PictureDecider.visual(emptyMap(), 6, now).answer)
        assertEquals(Kind.ANIME, PictureDecider.visual(mapOf(Kind.ANIME to 4, Kind.FILM to 1), 6, now).signal.kind)
    }

    @Test fun automaticDecisionsAreNeverStored() {
        for (d in listOf(auto(), auto(libraryAnime), auto(libraryAnime, look(Kind.ANIME)), auto(look(Kind.ANIMATION)))) {
            assertNull(d.toStore()); assertTrue(d.revisable)
        }
        val manual = PictureDecider.decide(now, listOf(chosen(Scope.FILE, Kind.FILM)), listOf(libraryAnime))
        assertEquals(Kind.FILM, manual.toStore()!!.kind); assertFalse(manual.revisable)
    }

    @Test fun evidenceNeverOverridesTheViewer() {
        val d = PictureDecider.decide(now, listOf(chosen(Scope.SERIES, Kind.ANIMATION)), listOf(libraryAnime, look(Kind.ANIME)))
        assertEquals(Kind.ANIMATION, d.kind); assertTrue(d.manual)
    }

    @Test fun narrowestChoiceWinsAndExplicitAutoBlocksTheSeries() {
        val series = chosen(Scope.SERIES, Kind.ANIME)
        assertEquals(Kind.FILM, PictureDecider.decide(now, listOf(series, chosen(Scope.FILE, Kind.FILM)), emptyList()).kind)
        val d = PictureDecider.decide(now, listOf(series, chosen(Scope.FILE, null)), listOf(libraryFilm))
        assertEquals(Kind.FILM, d.kind); assertFalse(d.manual)
    }

    @Test fun orderOfArrivalDoesNotMatter() {
        val s = listOf(libraryFilm, look(Kind.ANIME), Signal(Source.FILENAME, Kind.ANIME, Confidence.MEDIUM, "release group"))
        val orders = listOf(listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 0, 2), listOf(1, 2, 0), listOf(2, 0, 1), listOf(2, 1, 0))
        val all = orders.map { o -> auto(*o.map { s[it] }.toTypedArray()) }
        assertEquals(1, all.toSet().size); assertEquals(Kind.FILM, all[0].kind)
    }

    @Test fun resultsFromAnOldFileAreLeftOut() {
        val d = auto(look(Kind.ANIME, rev = "rev-1"))
        assertEquals(Source.FALLBACK, d.source); assertEquals(1, d.ignored.size)
        // Unknown revision: nothing that was read from the file may count.
        assertEquals(Source.FALLBACK, PictureDecider.decide(null, emptyList(), listOf(look(Kind.ANIME))).source)
    }

    @Test fun aManualChoiceSurvivesAReplacedFileAndSaysSo() {
        val d = PictureDecider.decide(now, listOf(chosen(Scope.FILE, Kind.ANIME, "rev-1")), listOf(libraryFilm))
        assertEquals(Kind.ANIME, d.kind); assertEquals(listOf("The file has changed since you chose"), d.disagreeing)
    }

    @Test fun unknownGenresAreNotProofOfFilm() {
        val d = auto(Signal(Source.LIBRARY, null, Confidence.LOW, "genres in an unknown language"), look(Kind.ANIMATION))
        assertEquals(Kind.ANIMATION, d.kind); assertEquals(Confidence.LOW, d.confidence)
    }

    @Test fun pixelsOrNameAloneNeverUnlockHeavyStages() {
        val name = Signal(Source.FILENAME, Kind.ANIME, Confidence.MEDIUM, "release group")
        assertFalse(auto(look(Kind.ANIME)).heavyAnimeEligible)
        val both = auto(name, look(Kind.ANIME))
        assertFalse(both.heavyAnimeEligible); assertEquals(Confidence.MEDIUM, both.confidence)
    }

    @Test fun mediumLibraryEvidence() {
        val animated = Signal(Source.LIBRARY, Kind.ANIMATION, Confidence.MEDIUM, "animated, Chinese or Korean origin")
        assertEquals(Kind.ANIME, auto(animated, look(Kind.ANIME)).kind)
        assertEquals(Kind.ANIMATION, auto(animated, look(Kind.ANIME, Confidence.LOW)).kind)
        assertEquals(Confidence.HIGH, auto(animated, look(Kind.ANIMATION)).confidence)
    }

    @Test fun selectedAndActiveStayApart() {
        val asked = Selected(true, null, Quality.MAX)
        assertEquals("Standby: too hot", statusLine(asked, Active(false, null, 0f, Scaling.None, "too hot")))
        val screen = PictureDecider.scaling(1280, 720, 1280, 720, 2560, 1440)
        assertEquals(Scaling.ScreenOnly(2f), screen)
        assertEquals("Active, not enlarged: the screen stretches the picture", statusLine(asked, Active(true, Kind.ANIME, .9f, screen, null)))
        assertEquals(Scaling.Enlarged(2560, 1440), PictureDecider.scaling(1280, 720, 2560, 1440, 2560, 1440))
        assertEquals(Scaling.None, PictureDecider.scaling(1920, 1080, 1920, 1080, 1920, 1080))
        assertEquals("Off", statusLine(asked.copy(enabled = false), Active(false, null, 0f, Scaling.None, null)))
    }
}
