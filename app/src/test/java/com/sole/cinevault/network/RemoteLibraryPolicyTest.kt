package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class RemoteLibraryPolicyTest {
    @Test fun friendlyTypesCoverEveryNetworkEngine() {
        NetworkType.entries.forEach { assertTrue(it.friendlyType().isNotBlank()) }
    }

    @Test fun duplicateRemoteItemsCanBeCollapsedByPath() {
        val videos = listOf(
            NetworkVideo("/a/movie.mkv", "Movie"),
            NetworkVideo("/a/movie.mkv", "Movie duplicate"),
            NetworkVideo("/b/movie.mkv", "Other"),
        )
        assertEquals(2, videos.distinctBy { it.path }.size)
    }
}
