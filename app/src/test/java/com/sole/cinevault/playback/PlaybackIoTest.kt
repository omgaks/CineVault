package com.sole.cinevault.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackIoTest {
    @Test
    fun separatesPlaybackFromIndexerAndMeasuresTheOldestWaitingRead() {
        val reader = Any()
        val start = PlaybackIo.snapshot(0)
        PlaybackIo.readStarted(reader, 1_000)
        PlaybackIo.readFinished(reader, 4_096)
        val indexer = Any()
        PlaybackIo.readStarted(indexer, 2_000)
        PlaybackIo.readFinished(indexer, 1_024)
        PlaybackIo.indexerRead(1_024)
        val blocked = Any()
        PlaybackIo.readStarted(blocked, 5_000)
        PlaybackIo.bufferBytes = 2_048
        val now = PlaybackIo.snapshot(20_000)
        assertEquals("playbackBytes=+4096 indexBytes=+1024 longestReadMs=15000 bufferKb=2", now.since(start))
        PlaybackIo.readFinished(blocked, -1)
        assertTrue(PlaybackIo.snapshot(20_000).longestReadMs == 0L)
    }
}
