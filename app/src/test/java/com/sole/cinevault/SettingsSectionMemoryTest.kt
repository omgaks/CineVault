package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Test

/** WP11: Settings reopens on the section last used, never silently on You & app. */
class SettingsSectionMemoryTest {
    private val sections = listOf("Library", "Network", "Playback", "Tutorial", "You")

    @Test fun firstVisitOpensYouAndApp() {
        assertEquals("You", restoreSettingsSection(null, sections, "You"))
    }

    @Test fun rebuiltScreenReturnsToTheLastSection() {
        assertEquals("Library", restoreSettingsSection("Library", sections, "You"))
    }

    @Test fun unknownStoredSectionFallsBackSafely() {
        assertEquals("You", restoreSettingsSection("Removed", sections, "You"))
    }
}
