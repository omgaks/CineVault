package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.io.File
import java.net.InetAddress
import java.net.Socket
import org.junit.Assert.*
import org.junit.Test

class CastMediaServerTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    @Test fun mediaDeliveryAndRevocation() {
        val file = File.createTempFile("cast-test", ".mp4")
        try {
            file.writeBytes(ByteArray(256) { it.toByte() })
            val auth = CastMediaAuthorization()
            val token = auth.issue(CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY))
            val item = ShareableLibraryItem("movie", file.absolutePath, "movies", false)
            CastMediaServer(auth, { id ->
                when (id) {
                    "movie" -> CastMediaServer.Media(item, file, "video/mp4")
                    "secret" -> CastMediaServer.Media(item.copy(id = "secret", isVaultOrSecret = true), file, "video/mp4")
                    else -> null
                }
            }).use { server ->
                val port = server.start(loopback, loopback)
                fun request(method: String = "GET", id: String = "movie", key: String = token, range: String? = null): Pair<String, ByteArray> {
                    return Socket(loopback, port).use { socket ->
                        socket.soTimeout = 5000
                        val request = buildString {
                            append("$method /cast/$id?token=$key HTTP/1.1\r\nHost: localhost\r\n")
                            if (range != null) append("Range: $range\r\n")
                            append("\r\n")
                        }
                        socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                        val raw = socket.getInputStream().readBytes()
                        val split = raw.toString(Charsets.ISO_8859_1).indexOf("\r\n\r\n")
                        assertTrue(split >= 0)
                        raw.copyOfRange(0, split).toString(Charsets.ISO_8859_1) to raw.copyOfRange(split + 4, raw.size)
                    }
                }
                val full = request()
                assertTrue(full.first.startsWith("HTTP/1.1 200"))
                assertArrayEquals(file.readBytes(), full.second)
                val partial = request(range = "bytes=10-19")
                assertTrue(partial.first.startsWith("HTTP/1.1 206"))
                assertTrue(partial.first.contains("Content-Range: bytes 10-19/256"))
                assertArrayEquals(file.readBytes().copyOfRange(10, 20), partial.second)
                assertEquals(0, request(method = "HEAD").second.size)
                assertTrue(request(range = "bytes=999-").first.startsWith("HTTP/1.1 416"))
                assertTrue(request(id = "secret").first.startsWith("HTTP/1.1 403"))
                assertTrue(request(key = "0".repeat(64)).first.startsWith("HTTP/1.1 403"))
                auth.revoke()
                assertTrue(request().first.startsWith("HTTP/1.1 403"))
            }
        } finally { file.delete() }
    }
}
