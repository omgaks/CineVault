package com.sole.cinevault.network

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class RemoteCatalogueRaceTest {
    private fun source(label: String, result: suspend () -> List<NetworkVideo>) = object : NetworkSource {
        override val id = "same"
        override val displayName = label
        override val type = NetworkType.CINEVAULT_GATEWAY
        override fun createDataSourceFactory(): Nothing = error("no playback")
        override suspend fun scan() = result()
        override suspend fun testConnection() = NetworkConnectionResult.Connected
    }

    @Test fun cancelledScanCannotOverwriteReplacementWithSameId() = runBlocking {
        val states = mutableListOf<RemoteLibraryState>()
        val controller = RemoteLibraryController(this) { states.add(it) }
        val release = CompletableDeferred<Unit>()
        controller.open(source("old") { withContext(NonCancellable) { release.await() }; emptyList() })
        yield()
        controller.open(source("new") { listOf(NetworkVideo("/1","new")) })
        yield()
        release.complete(Unit)
        yield()
        assertEquals("new", states.last().sourceName)
        assertEquals(1, states.last().videos.size)
        controller.close()
    }

    @Test fun rawEndpointNeverEscapesFailure() = runBlocking {
        var last = RemoteLibraryState()
        val controller = RemoteLibraryController(this) { last = it }
        controller.open(source("tv") { error("http://receiver/private/path?token=secret") })
        yield()
        assertFalse(last.errorMessage.orEmpty().contains("secret"))
        assertFalse(last.connected)
        controller.close()
    }
}
