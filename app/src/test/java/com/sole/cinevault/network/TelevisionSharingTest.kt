package com.sole.cinevault.network

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.*
import org.junit.Test

class TelevisionSharingTest {
    @Test fun renewedNearbyTokenRetainsFocusButDifferentMoviesStayDistinct() {
        val url = "http://host/v1/media/movie?token="
        val key = posterFingerprint(url + "previous", true)
        assertEquals(key, posterFingerprint(url + "renewed", true))
        assertNotEquals(key, posterFingerprint(url.replace("movie", "other"), true))
        assertNotEquals(posterFingerprint(url + "a", false), posterFingerprint(url + "b", false))
    }

    @Test fun scopedCatalogueAndMidStreamRevocation() {
        val file = File.createTempFile("nearby", ".mp4")
        val auth = CineVaultDirectAuthorization()
        val session = NearbyPairingSession("tv", "a".repeat(64), Long.MAX_VALUE)
        val scope = ShareLibrarySelection(SharedLibraryScope.SELECTED_MOVIES, movieIds = setOf("film", "secret"))
        val film = CineVaultDirectMedia("film", "Film", file, "folder")
        val rows = listOf(film, film.copy(id = "other"), film.copy(id = "secret", isVaultOrSecret = true))
        var calls = 0
        val server = CineVaultDirectServer(auth, { rows }, { scope }, onActivity = {
            // Catalogue, other, secret, movie headers and first chunk.
            if (++calls == 5) auth.revoke(session.sessionToken)
        })
        try {
            file.writeBytes(ByteArray(256 * 1024) { 1 })
            auth.grant(session)
            val port = server.start()
            fun request(path: String, expected: Int, read: (HttpURLConnection) -> Unit = {}) {
                val connection = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
                try {
                    connection.readTimeout = 3000
                    connection.setRequestProperty("Authorization", "Bearer ${session.sessionToken}")
                    assertEquals(expected, connection.responseCode)
                    read(connection)
                } finally { connection.disconnect() }
            }
            request(CineVaultLanProtocol.LIBRARY_PATH, 200) {
                assertEquals("film", parseDirectCatalogue(it.inputStream.bufferedReader().readText()).items.single().id)
            }
            request("/v1/media/other", 404)
            request("/v1/media/secret", 404)
            request("/v1/media/film", 200) {
                assertEquals(64 * 1024, it.inputStream.use { input -> input.readBytes().size })
            }
            request("/v1/media/film", 401)
        } finally {
            server.stop()
            file.delete()
        }
    }

    @Test fun emptySelectionAndExpiredOrReplacedGrantFailClosed() {
        val rows = listOf(ShareableLibraryItem("a", "film", null, false))
        assertTrue(filterShareableLibrary(rows, ShareLibrarySelection(SharedLibraryScope.SELECTED_MOVIES)).isEmpty())
        var now = 1L
        val auth = CineVaultDirectAuthorization { now }
        val original = NearbyPairingSession("a", "a".repeat(64), 5)
        auth.grant(original)
        val lease = auth.streamLease(original)
        assertTrue(lease())
        val replacement = original.copy(remoteDeviceId = "b")
        auth.grant(replacement)
        assertFalse(lease())
        val active = auth.streamLease(replacement)
        now = 5L
        assertFalse(active())
    }
}
