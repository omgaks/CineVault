package com.sole.cinevault.profiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalLogicTest {
    private val pg = 1

    private fun allowed(cert: String?, approved: Set<String> = emptySet(), isTv: Boolean = false, folder: String = "/m/Kids") =
        ParentalLogic.allowed("/m/Kids/a.mkv", folder, isTv, "Bluey", cert, pg, approved)

    @Test
    fun ratingLadderCoversFilmsAndTv() {
        assertEquals(0, ParentalLogic.rank("G"))
        assertEquals(0, ParentalLogic.rank("tv-y"))
        assertEquals(1, ParentalLogic.rank("TV-PG"))
        assertEquals(2, ParentalLogic.rank("TV-14"))
        assertEquals(3, ParentalLogic.rank("TV-MA"))
        assertEquals(4, ParentalLogic.rank("NC-17"))
        assertNull(ParentalLogic.rank("NR"))
        assertNull(ParentalLogic.rank(null))
    }

    @Test
    fun ratingRuleUsesTheCeiling() {
        assertTrue(allowed("G"))
        assertTrue(allowed("PG"))
        assertFalse(allowed("PG-13"))
        assertFalse(allowed("R"))
    }

    @Test
    fun unratedIsHiddenUnlessApproved() {
        assertFalse(allowed(null))
        assertTrue(allowed(null, setOf(ParentalLogic.filmKey("/m/Kids/a.mkv"))))
        assertTrue(allowed(null, setOf(ParentalLogic.showKey("Bluey")), isTv = true))
        assertTrue(allowed(null, setOf(ParentalLogic.folderKey("/m/Kids"))))
    }

    @Test
    fun approvalBeatsAHighRating() {
        assertTrue(allowed("R", setOf(ParentalLogic.filmKey("/m/Kids/a.mkv"))))
    }

    @Test
    fun approvedFolderCoversSubfoldersButNotSiblings() {
        assertTrue(ParentalLogic.isInside("/m/Kids/Season 1", "/m/Kids"))
        assertTrue(ParentalLogic.isInside("/m/Kids/", "/m/Kids"))
        assertFalse(ParentalLogic.isInside("/m/KidsAdult", "/m/Kids"))
        assertFalse(ParentalLogic.isInside("/m/Other", "/m/Kids"))
    }

    @Test
    fun showApprovalOnlyAppliesToTvTitles() {
        assertFalse(allowed(null, setOf(ParentalLogic.showKey("Bluey")), isTv = false, folder = "/x"))
    }

    @Test
    fun tmdbAnswersPickTheUsRating() {
        val movie = listOf("GB" to listOf("U"), "US" to listOf("", "PG-13"))
        assertEquals("PG-13", ParentalLogic.usMovieCertification(movie))
        assertNull(ParentalLogic.usMovieCertification(listOf("GB" to listOf("U"))))
        assertEquals("TV-Y7", ParentalLogic.usTvRating(listOf("DE" to "6", "US" to "TV-Y7")))
        assertNull(ParentalLogic.usTvRating(listOf("US" to "")))
    }

    @Test
    fun recoveryCodeLooksRightAndNormalises() {
        val code = ParentalLogic.newRecoveryCode()
        assertEquals(11, code.length)
        assertEquals('-', code[5])
        assertEquals(10, ParentalLogic.normaliseRecovery(code).length)
        assertEquals("ABCDE12345", ParentalLogic.normaliseRecovery("abcde-12345"))
    }
}
