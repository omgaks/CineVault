package com.sole.cinevault.library

import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.showsCinemaTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B13-07: grouping without online metadata. Names follow common release patterns. */
class FilmNamesTest {
    private fun film(name: String, tmdb: Int? = null, type: String = "movie") = VideoWithMetadata(
        video = VideoFile(name, "/m/$name", "/m"), title = name, subtitle = "", posterUrl = null, backdropUrl = null,
        overview = null, rating = null, tmdbId = tmdb, type = type)
    private fun names(films: List<VideoWithMetadata>, runtimes: Map<String, Long> = emptyMap()) =
        groupFilmVersions(films) { runtimes[it.removePrefix("/m/")] }.map { g -> g.map { it.video.name }.toSet() }

    @Test fun standaloneWebIsPartOfTheTitle() {
        val files = listOf("The Web of Time 2019.mkv", "The Web of Lies 2019.mkv")
        assertEquals(FilmNameKey("the web of time", 2019), filmNameKey(files.first()))
        for (order in listOf(files, files.reversed())) {
            assertTrue(names(order.map { film(it) }, files.associateWith { 6000000L }).isEmpty())
        }
        assertEquals(FilmNameKey("example", null), filmNameKey("Example.WEB-DL.1080p.mkv"))
    }

    @Test fun titlesAndYearsAreRead() {
        assertEquals(FilmNameKey("world war z", 2013), filmNameKey("World.War.Z.2013.1080p.3D.HSBS.BluRay.x264.mp4"))
        assertEquals(FilmNameKey("gravity", 2013), filmNameKey("Gravity.3D.2013.1080p.BluRay.Half-SBS.mkv"))
        assertEquals(FilmNameKey("avatar", 2009), filmNameKey("Avatar 3d (2009) HSBS BrRip x264.mp4"))
        assertEquals(FilmNameKey("blade runner 2049", 2017), filmNameKey("Blade.Runner.2049.2017.3D.HSBS.mp4"))
        assertEquals(FilmNameKey("wonder woman 1984", 2020), filmNameKey("Wonder.Woman.1984.2020.1080p.mkv"))
        assertEquals(FilmNameKey("2012", 2009), filmNameKey("2012.2009.1080p.mkv"))
        assertEquals(FilmNameKey("promare", null), filmNameKey("[Group] Promare.mkv"))
        assertEquals(FilmNameKey("transformers dark of the moon", null), filmNameKey("Transformers Dark of the Moon 1080p x264 2.9GB.mkv"))
        assertEquals("spider man into the spider verse", filmNameKey("Spider-Man.Into.The.Spider-Verse.2018.3D.mp4")?.title)
    }

    @Test fun episodesHalvesAndExtrasHaveNoFilmName() {
        listOf("Show.S01E02.1080p.mkv", "Show.2x07.WEBRip.mkv", "Show Episode 02.mkv", "Film - E01 (Dub).mp4", "Film.2001.CD1.avi",
            "Film.2001.Trailer.mp4").forEach { assertNull(it, filmNameKey(it)) }
    }

    @Test fun theFlatAnd3dFilesOfOneFilmMeetWithoutOnlineData() {
        val a = "World.War.Z.2013.1080p.3D.HSBS.mp4"; val b = "World.War.Z.2013.1080p.BluRay.mp4"
        assertEquals(listOf(setOf(a, b)), names(listOf(film(a), film(b), film("Gravity.3D.2013.mkv"))))
    }

    @Test fun aMissingYearNeedsTheSameRunningTime() {
        val a = "Avengers.Age.of.Ultron.2015.1080p.3D.HSBS.mp4"; val b = "Avengers Age of Ultron.mkv"
        val films = listOf(film(a), film(b))
        assertTrue("unknown length", names(films).isEmpty())
        assertEquals(listOf(setOf(a, b)), names(films, mapOf(a to 8_484_000L, b to 8_486_000L)))
        assertTrue("other film", names(films, mapOf(a to 8_484_000L, b to 7_200_000L)).isEmpty())
    }

    @Test fun sequelsRemakesAndTwinsStayApart() {
        assertTrue(names(listOf(film("Transformers (2007) 1080p.mkv"), film("Transformers Revenge of the Fallen (2009).mkv"),
            film("Dune.1984.mkv"), film("Dune.2021.mkv"), film("Avengers Endgame.mkv"), film("Avengers Endgame Encore (2026).mkv"))).isEmpty())
        val p = listOf("Pinocchio.2022.1080p.mkv", "Pinocchio.2022.2160p.WEB.mkv")
        assertTrue(names(p.map { film(it) }, mapOf(p[0] to 6_300_000L, p[1] to 3_600_000L)).isEmpty())
    }

    @Test fun aFileThatFitsTwoFilmsJoinsNeither() {
        val a = "Dune.1984.mkv"; val b = "Dune.2021.mkv"; val c = "Dune.mkv"
        assertTrue(names(listOf(film(a), film(b), film(c)), mapOf(a to 8_200_000L, b to 8_200_000L, c to 8_200_000L)).isEmpty())
    }

    @Test fun onlineMatchesStillLeadAndUnmatchedFilesJoinThem() {
        val a = "Heat.1995.1080p.mkv"; val b = "Heat.1995.2160p.mkv"; val c = "Heat (1995) 3D HSBS.mkv"
        assertEquals(listOf(setOf(a, b, c)), names(listOf(film(a, 1), film(b, 1), film(c))))
        // Two different ids are two films, whatever their names say.
        assertTrue(names(listOf(film(a, 1), film(b, 2))).isEmpty())
        assertTrue("fits both", names(listOf(film(a, 1), film(b, 2), film(c))).isEmpty())
    }

    @Test fun runtimeChainsCannotMergeDistantFilms() {
        val paths = listOf("Example.1080p.mkv", "Example.2160p.mkv", "Example.720p.mkv")
        val times = paths.zip(listOf(6000000L, 6080000L, 6160000L)).toMap()
        val grouped = names(paths.map { film(it) }, times)
        assertEquals(listOf(paths.take(2).toSet()), grouped)
        assertEquals(grouped, names(paths.reversed().map { film(it) }, times))
    }

    @Test fun onlyFilmsAreGrouped() {
        val a = "Show.2013.mkv"; val b = "Show.2013.1080p.mkv"
        for (type in listOf("tv", "restricted", "local")) assertTrue(names(listOf(film(a, type = type), film(b, type = type))).isEmpty())
    }

    @Test fun aBigLibraryStaysQuick() {
        val many = List(6_000) { film("Film Number $it (2001) 1080p.mkv") }
        val start = System.nanoTime()
        assertTrue(names(many).isEmpty())
        assertTrue((System.nanoTime() - start) / 1_000_000 < 3_000)
    }

    @Test fun theCinemaTileIsOnEveryFilmPage() {
        assertTrue(showsCinemaTile("All", 1)); assertTrue(showsCinemaTile("Movies", 1))
        assertFalse(showsCinemaTile("All", 0)); assertFalse(showsCinemaTile("TV Shows", 3)); assertFalse(showsCinemaTile("Search", 3))
    }
}
