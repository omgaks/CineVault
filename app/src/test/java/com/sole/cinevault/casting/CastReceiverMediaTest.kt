package com.sole.cinevault.casting

import java.net.InetAddress
import java.net.Inet4Address
import org.junit.Assert.*
import org.junit.Test

class CastReceiverMediaTest {
    private val address = InetAddress.getByName("192.168.1.20") as Inet4Address
    private val token = "a".repeat(64)

    @Test fun preparesExpectedUrlAndMime() {
        val media = requireNotNull(prepareCastReceiverMedia(address, 8080, token, "movie_1", "Movie.MP4"))
        assertEquals("http://192.168.1.20:8080/cast/movie_1?token=$token", media.url)
        assertEquals("video/mp4", media.mimeType)
        assertFalse(media.toString().contains(token))
        assertFalse(media.toString().contains(media.url))
    }

    @Test fun rejectsMalformedCredentialsAndPaths() {
        for (id in listOf("", "../movie", "movie?token=x", "a".repeat(129))) {
            assertNull(prepareCastReceiverMedia(address, 8080, token, id, "movie.mp4"))
        }
        for (badToken in listOf("", "a".repeat(63), "g".repeat(64))) {
            assertNull(prepareCastReceiverMedia(address, 8080, badToken, "movie", "movie.mp4"))
        }
        for (port in listOf(-1, 0, 65536)) {
            assertNull(prepareCastReceiverMedia(address, port, token, "movie", "movie.mp4"))
        }
    }

    @Test fun rejectsUnsuitableAddresses() {
        for (host in listOf("0.0.0.0", "127.0.0.1", "224.0.0.1")) {
            val ip = InetAddress.getByName(host) as Inet4Address
            assertNull(prepareCastReceiverMedia(ip, 8080, token, "movie", "movie.mp4"))
            assertNull(castLocalAddress(ip))
        }
        assertNull(castLocalAddress(InetAddress.getByName("::1")))
    }

    @Test fun identifiesContainersWithoutClaimingCodecSupport() {
        val expected = mapOf("mp4" to "video/mp4", "m4v" to "video/mp4",
            "webm" to "video/webm", "mkv" to "video/x-matroska",
            "mov" to "video/quicktime", "avi" to "video/x-msvideo",
            "ts" to "video/mp2t", "m2ts" to "video/mp2t")
        expected.forEach { (extension, mime) ->
            assertEquals(mime, castMediaMimeType("movie.$extension"))
        }
        assertNull(castMediaMimeType("movie"))
        assertNull(prepareCastReceiverMedia(address, 8080, token, "movie", "movie.exe"))
    }
}
