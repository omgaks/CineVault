package com.sole.cinevault.library

import com.sole.cinevault.CopyInfo
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.buildPlaybackPlaylist
import com.sole.cinevault.glasses.stereo.PackingChoice
import com.sole.cinevault.planDuplicateFold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-02, B12-03 and B12-04 rules. The Spider-Verse trio is the roadmap's own example. */
class FilmVersionsTest {
    private fun film(path: String, tmdb: Int?, type: String = "movie", poster: String? = null) = VideoWithMetadata(
        video = VideoFile(path.substringAfterLast('/'), path, path.substringBeforeLast('/')), title = "T$tmdb",
        subtitle = "", posterUrl = poster, backdropUrl = null, overview = null, rating = null, tmdbId = tmdb, type = type
    )

    private val flat = film("/m/Spider-Verse.2018.1080p.mkv", 1, poster = "p1")
    private val stereo = film("/m/Spider-Verse.2018.1080p.HSBS.mkv", 1)
    private val uhd = film("/m/Spider-Verse.2018.2160p.HDR.mkv", 1)
    private val other = film("/m/Heat.1995.1080p.mkv", 2)
    private val library = listOf(flat, stereo, uhd, other)
    private val none: (String) -> PackingChoice? = { null }

    private fun versions(vararg items: VideoWithMetadata) = items.map { filmVersion(it, null) }
    private fun start(opened: VideoWithMetadata, origin: FilmOrigin = FilmOrigin.FILM, hw3d: Boolean = false,
                      picked: String? = null, main: Set<String> = emptySet(), progress: Set<String> = emptySet()) =
        initialVersion(versions(flat, stereo, uhd), opened.video.path, origin, hw3d, picked, main, progress).path

    private fun fold(videos: List<VideoWithMetadata>) = planDuplicateFold(
        sameFilmGroups(videos).map { g -> g.map { CopyInfo(it.video.path, it.video.name, 0L) } }, emptySet())
    private fun cinema(videos: List<VideoWithMetadata>, confirmed: (String) -> PackingChoice? = none): List<Cinema3dFilm> {
        val plan = fold(videos)
        return cinema3dFilms(videos.filter { it.video.path !in plan.hiddenPaths }, plan.groupsByMain,
            videos.associateBy { it.video.path }, confirmed)
    }

    // ── Versions ──

    @Test fun everyVersionOfTheFilmIsListedAndNothingElse() {
        assertEquals(setOf(flat, stereo, uhd), versionsOf(flat, library).toSet())
        assertEquals(listOf(other), versionsOf(other, library))
    }

    @Test fun episodesUnmatchedAndUnknownFilesStandAlone() {
        val e1 = film("/tv/S01E01.mkv", 9, "tv"); val e2 = film("/tv/S01E02.mkv", 9, "tv")
        assertEquals(listOf(e1), versionsOf(e1, listOf(e1, e2)))
        val home = film("/m/clip.mkv", null)
        assertEquals(listOf(home), versionsOf(home, library + home))
        // A Secret or restricted file is not in the visible library, so it never pulls versions in.
        val secret = film("/s/Spider-Verse.mkv", 1)
        assertEquals(listOf(secret), versionsOf(secret, library))
    }

    @Test fun layoutNeedsAMarkerOrTheUsersChoice() {
        assertEquals(NativeStereoLayout.HALF_SBS, filmVersion(stereo, null).layout)
        assertEquals(NativeStereoLayout.HALF_SBS, filmVersion(film("/m/X.3D.Half-SBS.mkv", 3), null).layout)
        assertEquals(NativeStereoLayout.FULL_SBS, filmVersion(film("/m/X.3D.FSBS.mkv", 3), null).layout)
        assertEquals(NativeStereoLayout.SIDE_BY_SIDE, filmVersion(film("/m/X.SBS.mkv", 3), null).layout)
        assertEquals(NativeStereoLayout.HALF_TB, filmVersion(film("/m/X.3D.Half-OU.mkv", 3), null).layout)
        // "Full" as a title word is not a layout.
        assertEquals(NativeStereoLayout.HALF_SBS, filmVersion(film("/m/Full.Metal.Jacket.HSBS.mkv", 3), null).layout)
        assertNull(filmVersion(flat, null).layout)
    }

    @Test fun bare3dWordIsNotNative3dUntilTheLayoutIsConfirmed() {
        val endgame = film("/m/Endgame 3D/Avengers Endgame.mkv", 5)
        assertFalse(filmVersion(endgame, null).native3d)
        assertEquals(NativeStereoLayout.HALF_SBS, filmVersion(endgame, PackingChoice.HALF_SBS).layout)
        // Confirmed 2D overrules a file name marker.
        assertFalse(filmVersion(stereo, PackingChoice.MONO).native3d)
    }

    @Test fun containerSignallingFromTheMediaDatabaseCounts() {
        val plain = film("/m/Avatar.mkv", 6)
        assertEquals(NativeStereoLayout.SIDE_BY_SIDE, filmVersion(plain, null, StereoFacts(1920, 1080, "sbs")).layout)
        assertEquals(NativeStereoLayout.FULL_SBS, filmVersion(plain, null, StereoFacts(3840, 1080, "sbs")).layout)
        assertEquals(NativeStereoLayout.TOP_BOTTOM, filmVersion(plain, null, StereoFacts(1920, 1080, "tb")).layout)
        // A wide frame alone is never 3D.
        assertNull(filmVersion(plain, null, StereoFacts(3840, 1080, null)).layout)
        assertNull(filmVersion(plain, null, StereoFacts(1920, 1080, "mono")).layout)
    }

    // ── Which version Play uses ──

    @Test fun environmentDecidesBetween2dAnd3d() {
        assertEquals(uhd.video.path, start(uhd))
        assertEquals(stereo.video.path, start(uhd, hw3d = true))
        assertEquals(stereo.video.path, start(stereo, FilmOrigin.CINEMA_3D))
        // A 3D file behind the poster still gives 2D on the tablet.
        assertEquals(uhd.video.path, start(stereo))
    }

    @Test fun theUsersChoiceAlwaysWins() {
        assertEquals(flat.video.path, start(stereo, FilmOrigin.CINEMA_3D, hw3d = true, picked = flat.video.path))
        assertEquals(stereo.video.path, start(stereo, FilmOrigin.EXACT_FILE))
        assertEquals(flat.video.path, start(flat, hw3d = true, main = setOf(flat.video.path)))
        assertEquals(stereo.video.path, start(stereo, progress = setOf(stereo.video.path)))
    }

    @Test fun aPickOutside3dCinemaDoesNotReachIntoIt() {
        val picks = com.sole.cinevault.FilmVersionPicks
        assertEquals(picks.key("p", 1, FilmOrigin.FILM), picks.key("p", 1, FilmOrigin.EXACT_FILE))
        assertFalse(picks.key("p", 1, FilmOrigin.FILM) == picks.key("p", 1, FilmOrigin.CINEMA_3D))
        assertFalse(picks.key("p", 1, FilmOrigin.FILM) == picks.key("q", 1, FilmOrigin.FILM))
    }

    @Test fun no3dVersionMeansThe2dOneIsRecommendedNotInvented() {
        assertEquals(uhd.video.path, recommendedVersion(versions(flat, uhd), uhd.video.path, want3d = true).path)
        assertEquals(stereo.video.path, recommendedVersion(versions(stereo), stereo.video.path, want3d = false).path)
    }

    @Test fun unknown3dLayoutIsTheLastResortFor2d() {
        val unknown = film("/m/Spider-Verse.3D.2160p.mkv", 1)
        assertEquals(flat.video.path, recommendedVersion(versions(unknown, flat), unknown.video.path, want3d = false).path)
    }

    // ── 3D Cinema ──

    @Test fun eachFilmAppearsOnceOnItsNative3dVersion() {
        val fsbs = film("/m/Spider-Verse.FSBS.mkv", 1)
        val found = cinema(library + fsbs)
        assertEquals(1, found.size)
        assertEquals(stereo.video.path, found[0].item.video.path)
        assertEquals(setOf(NativeStereoLayout.HALF_SBS, NativeStereoLayout.FULL_SBS), found[0].layouts)
    }

    @Test fun tvAndRestrictedFilesStayOut() {
        assertTrue(cinema(listOf(film("/tv/Show.S01E01.HSBS.mkv", 7, "tv"), film("/r/A.HSBS.mkv", 8, "restricted"), flat)).isEmpty())
    }

    @Test fun aFileOnlyMarked3dIsACandidateUntilConfirmed() {
        val b = film("/m/B.3D.mkv", 9)
        assertTrue(cinema(listOf(b)).single().candidate)
        assertFalse(cinema(listOf(b)) { PackingChoice.HALF_SBS }.single().candidate)
        assertTrue(cinema(listOf(b)) { PackingChoice.MONO }.isEmpty())
        // A film with a known 3D version is not a candidate because of another vague file.
        assertFalse(cinema(listOf(stereo, film("/m/Spider-Verse.3D.2160p.mkv", 1))).single().candidate)
    }

    @Test fun confirmingALayoutAddsTheFilmAndRemovingThe3dFileRemovesOnlyThat() {
        val endgame = film("/m/Endgame 3D/Avengers Endgame.mkv", 5)
        assertEquals(1, cinema(listOf(endgame)) { PackingChoice.HALF_SBS }.size)
        assertTrue(cinema(listOf(flat, uhd)).isEmpty())
        assertEquals(setOf(flat, uhd), versionsOf(flat, listOf(flat, uhd)).toSet())
    }

    @Test fun posterFallsBackToTheFilmsOwn() {
        assertEquals("p1", cinema(listOf(flat, stereo.copy(video = stereo.video.copy(name = "Spider-Verse.720p.HSBS.mkv")))).single().item.posterUrl)
    }

    // ── Per-version resume and playlists ──

    @Test fun progressOnAFoldedVersionKeepsTheFilmInContinueWatching() {
        val plan = fold(library)
        val folded = library.filter { it.video.path !in plan.hiddenPaths }
        val by = library.associateBy { it.video.path }
        fun shown(progress: Set<String>, at: Map<String, Long> = emptyMap()) =
            continueWatchingVersions(folded, plan.groupsByMain, by, progress, at).map { it.video.path }
        assertEquals(listOf(stereo.video.path), shown(setOf(stereo.video.path)))
        assertEquals(listOf(stereo.video.path), shown(setOf(stereo.video.path, uhd.video.path),
            mapOf(stereo.video.path to 20L, uhd.video.path to 10L)))
        assertEquals(listOf(uhd.video.path), shown(setOf(stereo.video.path, uhd.video.path)))
        assertTrue(shown(emptySet()).isEmpty())
    }

    @Test fun aWatchedVersionCountsForTheFilm() {
        val plan = fold(library)
        assertTrue(anyVersionIn(uhd.video.path, plan.groupsByMain, setOf(stereo.video.path)))
        assertFalse(anyVersionIn(other.video.path, plan.groupsByMain, setOf(stereo.video.path)))
    }

    @Test fun nextFilmIsNeverAnotherVersionOfTheSameFilm() {
        assertEquals(listOf(stereo, other), buildPlaybackPlaylist(stereo, library) { false })
        assertEquals(listOf(uhd, other), buildPlaybackPlaylist(other, library) { false })
    }

    // ── What the selector says about a file ──

    @Test fun factsAreShownOnlyWhenKnown() {
        assertEquals(listOf("File not found"), versionSummary(VersionFacts(available = false)))
        assertEquals(listOf("Linked source, not checked"), versionSummary(VersionFacts(available = null)))
        assertEquals("1080p · HEVC · Dolby Digital Plus 5.1", versionSummary(VersionFacts(true, null, 1920, 1080,
            "video/hevc", null, "audio/eac3", 6)).joinToString(" · "))
        assertEquals("4K", versionResolution(3840, 1600))
        assertEquals("1080p", versionResolution(3840, 1080))
        assertEquals("1080p", versionResolution(1920, 804))
        assertEquals("720p", versionResolution(1280, 720))
    }
}
