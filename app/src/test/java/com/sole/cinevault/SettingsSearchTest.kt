package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    @Test fun findsByTitleDetailAndHiddenWords() {
        assertTrue(settingMatches("Glasses", "Screen size, 3D", "rayneo swap eyes", "3d"))
        assertTrue(settingMatches("Glasses", "Screen size, 3D", "rayneo swap eyes", "RayNeo size"))
        assertFalse(settingMatches("Glasses", "Screen size, 3D", "rayneo swap eyes", "backup"))
    }

    @Test fun fiveGroups() = assertEquals(5, SettingsGroup.entries.size)
}
