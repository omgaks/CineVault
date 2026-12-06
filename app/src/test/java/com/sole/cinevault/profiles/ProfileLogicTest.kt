package com.sole.cinevault.profiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileLogicTest {
    @Test
    fun firstProfileKeepsOriginalNames() {
        assertEquals("cinevault_watch_history.db", ProfileLogic.scopedName("cinevault_watch_history.db", MAIN_PROFILE_ID))
        assertEquals("x__p1", ProfileLogic.scopedName("x", "p1"))
    }

    @Test
    fun pinHashingVerifiesOnlyTheRightPin() {
        val salt = ProfileLogic.newSalt()
        val hash = ProfileLogic.hashPin("2468", salt)
        assertTrue(ProfileLogic.verifyPin("2468", salt, hash))
        assertFalse(ProfileLogic.verifyPin("2469", salt, hash))
        assertFalse(ProfileLogic.verifyPin("2468", salt, ""))
    }

    @Test
    fun pinRules() {
        assertTrue(ProfileLogic.isValidPin("1234"))
        assertFalse(ProfileLogic.isValidPin("123"))
        assertFalse(ProfileLogic.isValidPin("12a4"))
        assertFalse(ProfileLogic.isValidPin("123456789"))
    }

    @Test
    fun profilesSurviveEncodeDecode() {
        val list = listOf(
            Profile("main", "Ash", createdAt = 1, updatedAt = 2),
            Profile("p9", "Kids", ProfileKind.KIDS, biometric = false, createdAt = 3, updatedAt = 4)
        )
        assertEquals(list, ProfileLogic.decode(ProfileLogic.encode(list)))
        assertTrue(ProfileLogic.decode("not json").isEmpty())
    }
}
