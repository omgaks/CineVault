package com.sole.cinevault

import com.sole.cinevault.library.VideoFile
import org.junit.Assert.*
import org.junit.Test

class ReceiverCompletionSequenceTest {
    private fun episode(id: Int) = VideoWithMetadata(
        video = VideoFile("Episode $id", "/$id"), title = "Episode $id", subtitle = "",
        posterUrl = null, backdropUrl = null, overview = null, rating = null, type = "tv",
    )

    @Test fun consecutiveCountdownTicksAdvanceOnceAndPreserveOutgoingIdentity() {
        var pending: VideoWithMetadata? = null
        var visible = false
        var current = episode(0).video
        var permitted = true
        val played = mutableListOf<String>()
        val coordinator = NextEpisodeCoordinator(
            { pending }, { visible }, { visible = it }, { pending = it }, { assertEquals("tv", it) },
            { current = it }, { played += it.video.path }, { permitted },
        )
        for (index in 0..3) {
            val next = completedNextIndex(true, index, 5)!!
            pending = episode(next)
            visible = true
            permitted = false
            coordinator.playPendingNextEpisode()
            assertEquals("/$index", current.path)
            permitted = true
            visible = false
            coordinator.playPendingNextEpisode()
            assertEquals("/$index", current.path)
            visible = true
            assertTrue(coordinator.shouldRunCountdown())
            repeat(2) { coordinator.playPendingNextEpisode() }
            assertFalse(coordinator.shouldRunCountdown())
            assertEquals("/$next", current.path)
        }
        assertEquals(listOf("/1", "/2", "/3", "/4"), played)
        assertNull(completedNextIndex(true, 4, 5))
        assertNull(completedNextIndex(false, 0, 5))
    }

    @Test fun recreationAndPausedReturnMustNeverAuthorizeLocalAutoplay() {
        assertTrue(allowHostStart(false, false, false))
        for (remote in listOf(false, true)) {
            assertFalse(allowHostStart(true, false, remote))
            assertFalse(allowHostStart(false, true, remote))
        }
        assertFalse(allowHostStart(false, false, true))
    }

    @Test fun interruptionReplayAndExactHistoricalBoundary() {
        assertEquals(0L, startupPosition(100000, 100000))
        assertEquals(99999L, startupPosition(99999, 100000))
        assertEquals(100000L, startupPosition(100000, 0))
        val latch = CompletionLatch()
        assertFalse(latch.accept(false, true, false))
        assertFalse(latch.accept(true, true, true))
        assertTrue(latch.accept(true, true, false))
        assertFalse(latch.accept(true, true, false))
        assertNull(resumeCheckpoint(100000, true, false))
        latch.playing()
        assertTrue(latch.accept(true, true, false))
    }
}
