package com.sole.cinevault.picture

import com.google.gson.Gson
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.mediainfo.MediaInfoRecord
import org.junit.Assert.*
import org.junit.Test

class StyleMemoTest {
    @Test fun cachedStyleSurvivesRestartButDoesNotOutvoteChangedEvidence() {
        val row = Gson().fromJson("""{"video":{"name":"sample.mkv","path":"/v/sample.mkv"},
            "type":"movie","genres":["Animation"],"originalLanguage":"ja","tmdbId":12}""", VideoWithMetadata::class.java)
        val record = MediaInfoRecord("sample.mkv", localRevision = "revision1")
        val updated = rememberStyleEvidence(row.video.path, row, record)
        val loaded = Gson().fromJson(Gson().toJson(updated), MediaInfoRecord::class.java)
        val partial = PictureEvidence("sample.mkv")
        assertEquals(PictureContent.ANIME, resolveStyle(partial, loaded).content)
        assertEquals(PictureContent.ANIME, resolveStyle(partial.copy(language = "ja", keywords = listOf("journey")), loaded).content)
        assertEquals(PictureConfidence.LOW, resolveStyle(partial, loaded.copy(localRevision = null)).confidence)
        assertNull(rememberStyleEvidence("/different", row, record).styleMemo)
        assertEquals(PictureConfidence.LOW, resolveStyle(partial, record).confidence)
        assertEquals(PictureConfidence.LOW, resolveStyle(partial.copy(tmdbId = 123), loaded).confidence)
        assertEquals(PictureContent.FILM, resolveStyle(partial.copy(genres = listOf("Drama")), loaded).content)
    }

    @Test fun embeddedGenreEvidenceIsSeparateFromPackingTransferAndTitles() {
        val unknown = PictureEvidence("unmatched.HEVC.HDR.HSBS.mkv")
        val record = MediaInfoRecord("sample", localRevision = "fixture")
        assertEquals(PictureConfidence.LOW, resolveStyle(unknown, record).confidence)
        assertEquals(PictureContent.ANIMATION, resolveStyle(unknown,
            record.copy(embeddedStyle = embeddedStyleTag("Drama | Animation"))).content)
        assertEquals(PictureContent.ANIME, resolveStyle(unknown.copy(language = "ja"),
            record.copy(embeddedStyle = "animation")).content)
        assertEquals(PictureContent.ANIME, resolveStyle(unknown.copy(language = "ja", keywords = listOf("journey")),
            record.copy(embeddedStyle = "animation")).content)
        assertNull(embeddedStyleTag("Japanese soundtrack"))
    }
}
