package com.sole.cinevault.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ShowMatchesTest {
    @Test
    fun showKeyIgnoresCaseSpacingAndPunctuation() {
        assertEquals("dawangraoming", showKey("Dawang Raoming"))
        assertEquals("dawangraoming", showKey("Da Wang Rao-Ming"))
    }

    @Test
    fun knownAlternativeTitlesFollowTheFilenameSpelling() {
        val queries = showSearchQueries("Dawang Raoming")
        assertEquals("Dawang Raoming", queries.first())
        assertTrue(queries.contains("Spare Me, Great Lord!"))
        assertTrue(queries.contains("大王饶命"))
    }

    @Test
    fun unknownShowsOnlyTryTheirOwnName() {
        assertEquals(listOf("Some Show"), showSearchQueries("Some Show"))
    }

    @Test
    fun filmDetectedOnlyWhenMovieMatchesAndNoSeriesDoes() {
        assertTrue(bareNameIsFilm("Evangelion 1.0 You Are Not Alone", emptyList(), listOf("Evangelion: 1.0 You Are (Not) Alone")))
        assertFalse(bareNameIsFilm("Chainsaw Man", listOf("Chainsaw Man"), listOf("Chainsaw Man")))
        assertFalse(bareNameIsFilm("Dawang Raoming", emptyList(), emptyList()))
    }

    @Test
    fun filmTitlesNeedOnlyBeAboutTheSame() {
        assertTrue(
            bareNameIsFilm(
                "Chainsaw Man the Movie Reze Arc",
                listOf("Chainsaw Man"),
                listOf("Chainsaw Man - The Movie: Reze Arc"),
            ),
        )
        assertTrue(
            bareNameIsFilm(
                "Overlord The Sacred Kingdom",
                listOf("Overlord"),
                listOf("Overlord: The Sacred Kingdom"),
            ),
        )
        assertFalse(bareNameIsFilm("Overlord", listOf("Overlord"), listOf("Overlord: The Sacred Kingdom")))
    }
}
