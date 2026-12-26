package com.sole.cinevault.glasses.stereo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-16: one canonical stereo evidence classification; uncertain layouts are never forced. */
class StereoEvidenceTest {
    private fun classify(file: String, parent: String = "", w: Int? = 1920, h: Int? = 1080,
                         declared: StereoPlaybackMode? = null, confirmed: PackingChoice? = null) =
        StereoPlaybackDetector.classify(file, parent, w, h, declared, confirmed)

    @Test
    fun ownerCaseAFolderMarked3DWithoutALayoutAsksInsteadOfGuessing() {
        // Shape of the owner's report (generic names): a plain file name in a "… 3D" folder, 1920x1080.
        val e = classify("Some Film.mkv", parent = "Some Film 3D")
        assertEquals(StereoEvidenceKind.UNKNOWN_PACKING, e.kind)
        assertNull(e.suggested)
        assertTrue(e.kind.needsConfirmation)
        // Playback detection is unchanged: no marker in the file name means 2D until confirmed.
        assertEquals(StereoPlaybackMode.NORMAL_2D, StereoPlaybackDetector.detect("Some Film.mkv", "Some Film.mkv", 1920, 1080).mode)
    }

    @Test
    fun aConfirmedLayoutWinsAndIsNotReinterpreted() {
        val e = classify("Some Film.mkv", parent = "Some Film 3D", confirmed = PackingChoice.HALF_SBS)
        assertEquals(StereoEvidenceKind.CONFIRMED, e.kind)
        assertEquals(StereoPlaybackMode.SIDE_BY_SIDE, e.suggested)
        assertFalse(e.kind.needsConfirmation)
        assertEquals(StereoEvidenceKind.CONFIRMED, classify("Film.mkv", confirmed = PackingChoice.MONO).kind)
    }

    @Test
    fun autoIsNotAConfirmation() {
        assertEquals(StereoEvidenceKind.UNKNOWN_PACKING, classify("Film 3D.mkv", confirmed = PackingChoice.AUTO).kind)
    }

    @Test
    fun containerSignallingIsDetected() {
        val e = classify("Film.mkv", declared = StereoPlaybackMode.TOP_BOTTOM)
        assertEquals(StereoEvidenceKind.DETECTED, e.kind)
        assertEquals(StereoPlaybackMode.TOP_BOTTOM, e.suggested)
    }

    @Test
    fun fileMarkersAreDetectedWhenDimensionsAgreeAndLikelyOtherwise() {
        assertEquals(StereoEvidenceKind.DETECTED, classify("Film.FSBS.mkv", w = 3840, h = 1080).kind)
        // Half SBS keeps a 16:9 frame, so dimensions cannot confirm it: likely, not detected.
        val half = classify("Film.HSBS.mkv")
        assertEquals(StereoEvidenceKind.LIKELY, half.kind)
        assertEquals(StereoPlaybackMode.SIDE_BY_SIDE, half.suggested)
    }

    @Test
    fun folderMarkersOnlySuggest() {
        val e = classify("Film.mkv", parent = "3D SBS")
        assertEquals(StereoEvidenceKind.LIKELY, e.kind)
        assertEquals(StereoPlaybackMode.SIDE_BY_SIDE, e.suggested)
        assertTrue(e.kind.needsConfirmation)
    }

    @Test
    fun contradictoryMarkersAreConflictingWithNoSuggestion() {
        assertEquals(StereoEvidenceKind.CONFLICTING, classify("Film SBS TAB.mkv").kind)
        assertEquals(StereoEvidenceKind.CONFLICTING, classify("Film.mkv", parent = "SBS and TAB").kind)
        assertNull(classify("Film SBS TAB.mkv").suggested)
    }

    @Test
    fun ordinaryFilmsAndLookalikeWordsStay2D() {
        listOf("House.mkv", "Stable Diffusion.mp4", "Mountain.mkv", "Tablet Review.mp4").forEach {
            assertEquals(it, StereoEvidenceKind.ORDINARY_2D, classify(it, parent = "Movies").kind)
        }
    }

    @Test
    fun aWideFrameAloneIsNever3D() {
        assertEquals(StereoEvidenceKind.ORDINARY_2D, classify("Film.mkv", w = 3840, h = 1080).kind)
    }

    @Test
    fun statusNamesTheKindAndSuggestion() {
        assertEquals("Likely 3D · side by side", classify("Film.HSBS.mkv").status)
        assertEquals("3D · layout unknown", classify("Film.mkv", parent = "Film 3D").status)
        assertEquals("Ordinary 2D", classify("Film.mkv").status)
    }
}
