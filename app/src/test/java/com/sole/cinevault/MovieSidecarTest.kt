package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class MovieSidecarTest {
    @Test fun exactEditionAndLanguageOnly() {
        for (name in listOf("Film", "film.eng.forced", "Film Hindi", "Film.en-US.sdh"))
            assertTrue(name, matchesMovieSidecar("Film", name))
        for (name in listOf("Other", "Film 2", "Film.Extended.en", "Filmography", "Film.S01E01"))
            assertFalse(name, matchesMovieSidecar("Film", name))
        assertFalse(matchesMovieSidecar("Show.S01E01", "Show.S01E02.en"))
    }
}
