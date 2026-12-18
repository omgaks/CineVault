package com.sole.cinevault.glasses.capture

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GalleryMigrationTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun migrationKeepsFinishedItemsAndNeverCombinesUnrelatedTracePairs() {
        val old = tmp.newFolder("cache", "one")
        val destination = tmp.newFolder("files", "one")
        val other = tmp.newFolder("files", "two")
        for (name in listOf("film.mp4", "film.txt", "shot.png", "solo.txt", "bad.part", "collision.txt"))
            File(old, name).writeText(name)
        File(destination, "collision.mp4").writeText("new")
        migrateGallery(old, other)
        assertEquals(0, other.listFiles()!!.size)
        repeat(2) { migrateGallery(old, destination) }
        for (name in listOf("film.mp4", "film.txt", "shot.png", "solo.txt"))
            assertEquals(name, File(destination, name).readText())
        assertFalse(File(destination, "bad.part").exists())
        assertFalse(File(destination, "collision.txt").exists())
        assertTrue(File(old, "collision.txt").exists())
        assertEquals("new", File(destination, "collision.mp4").readText())
    }
}
