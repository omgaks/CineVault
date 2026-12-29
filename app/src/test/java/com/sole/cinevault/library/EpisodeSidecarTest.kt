package com.sole.cinevault.library

import org.junit.Assert.*
import org.junit.Test

class EpisodeSidecarTest {
    private val info = EpisodeInfo("Local title", 2, 3)

    @Test fun roundTripOnlyForSameEpisode() {
        val xml = episodeNfo(info, "A & B < C")
        assertEquals("A & B < C", episodeTitle(xml, info))
        assertNull(episodeTitle(xml, info.copy(season = 3)))
        assertNull(episodeTitle(xml, info.copy(episode = 2)))
        assertNull(parseNfoTmdbId(xml))
        assertFalse(xml.contains(info.showName))
    }

    @Test fun rejectAmbiguityAndExternalDeclarations() {
        val xml = episodeNfo(info, "Title")
        assertNull(episodeTitle("<!DOCTYPE x>" + xml, info))
        assertNull(episodeTitle(xml.replace("Title", "<other/>"), info))
        assertNull(episodeTitle(xml.replace("<title>", "<episode>3</episode><title>"), info))
        assertNull(episodeTitle(xml.replace("Title", "a".repeat(257)), info))
    }
}
