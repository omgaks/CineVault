package com.sole.cinevault.mediainfo

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-17/18: what is said about a file, when it is re-read, and what leaves the app. */
class MediaInfoTest {
    private val film = MediaInfoRecord(
        name = "Dune.2021.mkv", sizeBytes = 20_000_000_000, modifiedAt = 5, inspectedAt = 6, outcome = InspectOutcome.READ,
        container = "Matroska", durationMs = 9_300_000,
        tracks = listOf(
            MediaTrack(MediaTrack.VIDEO, "video/hevc", "hvc1.2.4.L153.B0", width = 3840, height = 1600, frameRate = 23.976f,
                range = "HDR10/PQ", colourSpace = "BT.2020", hdrStatic = true),
            MediaTrack(MediaTrack.AUDIO, "audio/true-hd", language = "en", channels = 8, sampleRate = 48_000, default = true),
            MediaTrack(MediaTrack.TEXT, "application/x-subrip", language = "en", forced = true)
        )
    )

    @Test fun summarySaysOnlyWhatTheHeaderProves() {
        assertEquals("4K · HEVC 10-bit · HDR10/PQ · TrueHD 7.1 · 2:35:00 · 18.6 GB", summaryLine(film))
        val bare = MediaInfoRecord("x.mkv", outcome = InspectOutcome.READ, tracks = listOf(MediaTrack(MediaTrack.VIDEO, "video/hevc")))
        assertEquals("HEVC", summaryLine(bare))
        assertNull(rangeLabel(bare.video!!))
        assertEquals("Header couldn't be read", summaryLine(film.copy(outcome = InspectOutcome.UNREADABLE)))
    }

    @Test fun unknownRowsAreLeftOut() {
        val sections = infoSections(film)
        assertEquals(listOf("File", "Video", "Audio 1", "Subtitles"), sections.map { it.title })
        val video = sections[1].rows.toMap()
        assertEquals("23.976 fps", video["Frame rate"])
        assertEquals("10-bit", video["Bit depth"])
        assertFalse("3D signalling" in video)
        assertFalse(sections.flatMap { it.rows }.any { it.second.contains("null") })
        assertEquals("48 kHz", sections[2].rows.toMap()["Sample rate"])
        assertEquals("en · subrip · forced", sections[3].rows.single().second)
    }

    @Test fun averageBitrateNeedsSizeAndDuration() {
        assertEquals(17_204_301L, film.averageBitrate)
        assertNull(film.copy(durationMs = null).averageBitrate)
        assertNull(film.copy(durationMs = 0).averageBitrate)
    }

    @Test fun onlyNewOrChangedFilesAreReadAgain() {
        assertTrue(needsInspection(null, exists = true, size = 1, modified = 1))
        assertFalse(needsInspection(film, true, film.sizeBytes!!, 5))
        assertTrue(needsInspection(film, true, film.sizeBytes!!, 9))
        assertTrue(needsInspection(film.copy(version = 0), true, film.sizeBytes!!, 5))
        assertTrue(needsInspection(film, false, 0, 0))
        assertFalse(needsInspection(MediaInfoRecord("x", outcome = InspectOutcome.MISSING), false, 0, 0))
    }

    @Test fun scanningWaitsForPlaybackAndCapture() {
        assertTrue(scanMayRun(false, false, false))
        assertFalse(scanMayRun(true, false, false))
        assertFalse(scanMayRun(false, true, false))
        assertFalse(scanMayRun(false, false, true))
    }

    @Test fun recordSurvivesStorageAndAnEmptyRowDoesNotCrash() {
        val gson = Gson()
        assertEquals(film, gson.fromJson(gson.toJson(film), MediaInfoRecord::class.java))
        val empty = gson.fromJson("{}", MediaInfoRecord::class.java)
        assertTrue(empty.audio.isEmpty())
        summaryLine(empty); infoSections(empty); libraryStats(listOf(empty))
        assertTrue(needsInspection(MediaInfoRecord(null, outcome = null, version = null), true, 1, 1))
    }

    @Test fun statsCountOnlyFilesThatWereRead() {
        val threeD = film.copy(tracks = listOf(MediaTrack(MediaTrack.VIDEO, "video/avc", width = 1920, height = 1080, stereo = "sbs", bitDepth = 8)))
        val stats = libraryStats(listOf(film, threeD, film.copy(outcome = InspectOutcome.UNREADABLE)))
        assertEquals(LibraryStats(2, 1, 1, 0, 1, 1, 1, 1, 40_000_000_000), stats)
    }

    // ── Exports ──

    @Test fun exportNamesCarryTheRightExtension() {
        MediaInfoFormat.entries.forEach { assertTrue(mediaInfoFileName(it, 0).matches(Regex("CineVault_MediaInfo_\\d{8}_\\d{6}\\.${it.extension}"))) }
    }

    @Test fun csvQuotesAndNeverRunsAFormula() {
        assertEquals("\"a,b\"", csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", csvCell("say \"hi\""))
        assertEquals("'=HYPERLINK(1)", csvCell("=HYPERLINK(1)"))
        assertEquals("plain", csvCell("plain"))
        val rows = renderMediaInfo(MediaInfoFormat.CSV, listOf(ExportEntry("Dune", film), ExportEntry("Empty", MediaInfoRecord("e")))).trim().split("\r\n")
        assertEquals(3, rows.size)
        assertEquals(1, rows.map { it.count { c -> c == ',' } }.toSet().size)
    }

    @Test fun jsonIsReadableByOtherPrograms() {
        val root = JsonParser.parseString(renderMediaInfo(MediaInfoFormat.JSON, listOf(ExportEntry("Dune", film)))).asJsonObject
        val file = root.getAsJsonArray("files")[0].asJsonObject
        assertEquals("Dune", file["title"].asString)
        assertEquals("video/hevc", file.getAsJsonObject("record").getAsJsonArray("tracks")[0].asJsonObject["mime"].asString)
    }

    @Test fun exportsNeverContainAFolder() {
        MediaInfoFormat.entries.forEach { format ->
            assertFalse(renderMediaInfo(format, listOf(ExportEntry("Dune", film))).contains("/storage"))
        }
    }

    @Test fun filtersMatchTheirNames() {
        assertTrue(passesInfoFilter(InfoFilter.UHD, film))
        assertTrue(passesInfoFilter(InfoFilter.HDR, film))
        assertFalse(passesInfoFilter(InfoFilter.STEREO, film))
        assertTrue(passesInfoFilter(InfoFilter.PENDING, null))
        assertFalse(passesInfoFilter(InfoFilter.HDR, null))
    }

    @Test fun aFailedSecondReadKeepsTheGoodResultOfTheSameFile() {
        val failed = film.copy(outcome = InspectOutcome.UNREADABLE, tracks = null)
        assertEquals(film, keepBetter(film, failed))
        assertEquals(failed.copy(modifiedAt = 9), keepBetter(film, failed.copy(modifiedAt = 9)))
        assertEquals(failed, keepBetter(null, failed))
        assertEquals(InfoJob.FAILED, jobResult(InspectOutcome.MISSING))
        assertEquals(InfoJob.DONE, jobResult(InspectOutcome.PARTIAL))
    }

    @Test fun the3dFilterIncludesFilesTheLibraryAlreadyKnowsAre3d() {
        assertTrue(passesInfoFilter(InfoFilter.STEREO, null, marked3d = true))
        assertFalse(passesInfoFilter(InfoFilter.STEREO, null, marked3d = false))
    }

    private val detailed = film.copy(chapters = listOf(MediaChapter(0, "Opening"), MediaChapter(61_500, null)), tracks = listOf(
        MediaTrack(MediaTrack.VIDEO, "video/hevc", "hvc1.2.4.L120.B0", width = 1440, height = 810, chroma = "4:2:0", scan = "Progressive",
            tier = "Main", codedWidth = 1440, codedHeight = 816, crop = listOf(0, 0, 0, 6), fullRange = false)))

    @Test fun setupDetailsAndChaptersAreShown() {
        val sections = infoSections(detailed)
        val video = sections.first { it.title == "Video" }.rows.toMap()
        assertEquals("1440 × 816, 6 rows bottom hidden", video["Coded frame"])
        assertEquals("Limited", video["Levels"]); assertEquals("4:2:0", video["Colour detail"])
        assertEquals(listOf("0:00" to "Opening", "1:01" to "Chapter 2"), sections.last().rows)
        assertEquals("None", infoSections(film.copy(chapters = emptyList())).first().rows.toMap()["Chapters"])
        assertFalse("Chapters" in infoSections(film).first().rows.toMap())
    }

    @Test fun everyExportedValueSaysWhereItCameFromOrThatItIsMissing() {
        val p = provenanceOf(detailed)
        assertEquals(Provenance.CODEC_SETUP, p["scan"]); assertEquals(Provenance.CODEC_STRING, p["bitDepth"])
        assertEquals(Provenance.NOT_STATED, p["stereo"]); assertEquals(Provenance.CALCULATED, p["averageBitrate"])
        val json = JsonParser.parseString(renderMediaInfo(MediaInfoFormat.JSON, listOf(ExportEntry("X", detailed)))).asJsonObject
        assertEquals("NOT_STATED", json.getAsJsonArray("files")[0].asJsonObject.getAsJsonObject("provenance")["range"].asString)
        provenanceOf(MediaInfoRecord(null))
    }

    @Test fun hidingAFileOrFolderNamesItsRecords() {
        val paths = listOf("/s/Movies/a.mkv", "/s/Private/b.mkv", "/s/c.mkv")
        assertEquals(paths.drop(1), hiddenRecords(paths, setOf("/s/c.mkv"), setOf("/s/Private")))
        assertTrue(hiddenRecords(paths, emptySet(), emptySet()).isEmpty())
    }

    @Test fun foldersWithTheSameNameShowTheirParent() {
        assertEquals(listOf("/a/Movies" to "a/Movies 2", "/b/Movies" to "b/Movies 1", "/b/TV" to "TV 1"),
            folderChoices(listOf("/a/Movies/1.mkv", "/a/Movies/2.mkv", "/b/Movies/3.mkv", "/b/TV/4.mkv")))
    }

    @Test fun revisionChangeCannotBorrowPreviousFactsOrLeakIntoExport() {
        val old = film.copy(localRevision = "private-revision-a")
        val fresh = old.copy(localRevision = "private-revision-b", outcome = InspectOutcome.UNREADABLE)
        assertEquals(fresh, keepBetter(old, fresh))
        MediaInfoFormat.entries.forEach {
            assertFalse(renderMediaInfo(it, listOf(ExportEntry("Movie", old))).contains("private-revision"))
        }
    }
}
