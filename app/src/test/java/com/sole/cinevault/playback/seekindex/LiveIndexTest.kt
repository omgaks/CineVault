package com.sole.cinevault.playback.seekindex

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LiveIndexTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun sample(): LiveIndex = LiveIndex().also {
        it.add(0, 100)
        it.add(5_000_000, 600)
        it.add(10_000_000, 1_100)
    }

    @Test
    fun floorPointPicksTheLatestPieceAtOrBeforeTheTime() {
        val live = sample()
        assertEquals(IndexPoint(0, 100), live.floorPoint(0))
        assertEquals(IndexPoint(5_000_000, 600), live.floorPoint(7_000_000))
        assertEquals(IndexPoint(10_000_000, 1_100), live.floorPoint(99_000_000))
        assertNull(LiveIndex().floorPoint(5))
    }

    @Test
    fun aPieceThatGoesBackwardsInTimeIsIgnored() {
        val live = sample()
        assertFalse(live.add(2_000_000, 50))
        assertEquals(3, live.size)
    }

    @Test
    fun jumpAheadPointsAreUsedWhenTheyAreCloserThanTheScan() {
        val live = sample()
        live.addSparse(IndexPoint(60_000_000, 9_000))
        assertEquals(IndexPoint(60_000_000, 9_000), live.floorPoint(65_000_000))
        assertEquals(IndexPoint(10_000_000, 1_100), live.floorPoint(30_000_000))
    }

    @Test
    fun nextAfterGivesTheFollowingScannedPiece() {
        val live = sample()
        assertEquals(IndexPoint(5_000_000, 600), live.nextAfter(1))
        assertNull(live.nextAfter(10_000_000))
    }

    @Test
    fun growsPastItsFirstSize() {
        val live = LiveIndex()
        for (i in 0 until 5_000) live.add(i * 1_000L, i * 10L)
        assertEquals(5_000, live.size)
        assertEquals(4_999_000L, live.lastTimeUs)
    }

    @Test
    fun savedIndexComesBackAndKeepsWhereTheScanStopped() {
        SeekIndexStore.useDirectory(File(folder.root, "idx"))
        val live = sample()
        live.durationUs = 42_000_000
        live.resumeAt = 1_500
        SeekIndexStore.save("smb://nas/films/a.mkv", 9_999, 0, live)
        val saved = SeekIndexStore.load("smb://nas/films/a.mkv", 9_999, 0)
        assertNotNull(saved)
        saved!!
        assertEquals(listOf(0L, 5_000_000L, 10_000_000L), saved.times.toList())
        assertEquals(1_500L, saved.resumeAt)
        assertEquals(42_000_000L, saved.durationUs)
        assertFalse(saved.complete)
    }

    @Test
    fun aFileThatChangedThrowsItsOldIndexAway() {
        SeekIndexStore.useDirectory(File(folder.root, "idx2"))
        SeekIndexStore.save("smb://nas/films/b.mkv", 100, 0, sample())
        assertNull(SeekIndexStore.load("smb://nas/films/b.mkv", 101, 0))
        // It was removed, so even the original size no longer finds it.
        assertNull(SeekIndexStore.load("smb://nas/films/b.mkv", 100, 0))
    }

    @Test
    fun deleteRemovesTheSavedIndex() {
        SeekIndexStore.useDirectory(File(folder.root, "idx3"))
        SeekIndexStore.save("smb://nas/films/c.mkv", 100, 0, sample())
        assertTrue(SeekIndexStore.load("smb://nas/films/c.mkv", 100, 0) != null)
        SeekIndexStore.delete("smb://nas/films/c.mkv")
        assertNull(SeekIndexStore.load("smb://nas/films/c.mkv", 100, 0))
    }
}

class SeekIndexProgressTest {
    @Test
    fun showsHowMuchOfTheFilmIsScannedAndNothingOnceFinished() {
        val live = LiveIndex()
        live.add(0, 10)
        live.add(30_000_000, 900)
        live.durationUs = 120_000_000
        SeekIndexProgress.register("smb://nas/films/p.mkv", live)
        assertEquals(0.25f, SeekIndexProgress.scannedFraction("smb://nas/films/p.mkv"), 0.001f)
        live.complete = true
        assertEquals(1f, SeekIndexProgress.scannedFraction("smb://nas/films/p.mkv"), 0.001f)
        SeekIndexProgress.unregister(live)
        assertEquals(1f, SeekIndexProgress.scannedFraction("smb://nas/films/p.mkv"), 0.001f)
    }
}
