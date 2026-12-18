package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.io.File
import java.net.*
import java.nio.file.Files
import java.security.KeyStore
import javax.net.ssl.*
import org.junit.Assert.*
import org.junit.Test

class BrowserReceiverTest {
    @Test fun rejectCrossOriginAndAmbiguousHeaders() {
        val origin = URI("https://tv.example:9000")
        fun parse(extra: String) = readBrowserRequest(("POST /join HTTP/1.1\r\nHost: tv.example:9000\r\n" +
            "X-CineVault: 1\r\n$extra\r\n\r\n").byteInputStream(), origin)
        assertNotNull(parse("Origin: $origin"))
        assertNull(parse("Origin: https://other.example"))
        assertNull(parse("Origin: $origin\r\nOrigin: $origin"))
        assertNull(parse("Origin: $origin\r\nTransfer-Encoding: chunked"))
        assertNull(parse("Origin: $origin\r\nContent-Length: 1"))
        assertNull(parse("X: missing"))
    }

    @Test fun authenticatedTlsRangeConsentAndRevocation() {
        val temp = Files.createTempDirectory("browser-test").toFile()
        try {
            val store = File(temp, "test.p12")
            val password = java.util.UUID.randomUUID().toString()
            val result = ProcessBuilder(File(System.getProperty("java.home"), "bin/keytool").path,
                "-genkeypair","-alias","receiver","-keyalg","RSA","-keystore",store.path,
                "-storetype","PKCS12","-storepass",password,"-dname","CN=localhost","-ext","SAN=dns:localhost","-validity","1")
                .start().waitFor()
            assertEquals(0, result)
            val keys = KeyStore.getInstance("PKCS12")
            store.inputStream().use { keys.load(it, password.toCharArray()) }
            val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            km.init(keys, password.toCharArray())
            val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tm.init(keys)
            val tls = SSLContext.getInstance("TLS")
            tls.init(km.keyManagers, tm.trustManagers, null)
            val socket = tls.serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
            val file = File(temp, "example.mp4").apply { writeText("0123456789") }
            val item = ShareableLibraryItem("one", file.path, "movies", false)
            var now = 1L
            val grant = BrowserApproval(CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, "one"), { 1L }, { now }, { true })
            BrowserReceiver(socket, "localhost", grant, item, file, byteArrayOf(), byteArrayOf(), 12L) { now }.use { server ->
                server.start()
                val origin = "https://localhost:${socket.localPort}"
                fun call(verb: String, path: String, extra: String): String {
                    val s = tls.socketFactory.createSocket("127.0.0.1", socket.localPort)
                    return (tls.socketFactory.createSocket(s, "localhost", socket.localPort, true) as SSLSocket).use {
                        it.soTimeout = 4000
                        it.sslParameters = it.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                        it.outputStream.write(("$verb /$path HTTP/1.1\r\nHost: localhost:${socket.localPort}\r\n" +
                            "Origin: $origin\r\nX-CineVault: 1\r\nSec-Fetch-Site: same-origin\r\n$extra\r\n\r\n").toByteArray())
                        it.inputStream.bufferedReader().readText()
                    }
                }
                val invite = "X-Invite: " + URI(server.invitation).fragment
                val reply = call("POST","join",invite)
                val cookie = "Cookie: " + reply.substringAfter("Set-Cookie: ").substringBefore(';')
                assertTrue(call("POST","join",invite).startsWith("HTTP/1.1 403"))
                assertTrue(call("GET","movie",cookie).startsWith("HTTP/1.1 202"))
                assertTrue(server.approve(reply.substringAfter("\r\n\r\n")))
                assertTrue(call("GET","movie","Cookie: invalid").startsWith("HTTP/1.1 403"))
                val chunk = call("GET","movie","$cookie\r\nRange: bytes=2-5")
                assertTrue(chunk.startsWith("HTTP/1.1 206"))
                assertTrue(chunk.endsWith("2345"))
                assertTrue(call("POST","status","$cookie\r\nX-State: paused\r\nX-Position: 142").endsWith("video/mp4 12"))
                assertEquals(142L, server.progress.position)
                now += 20000
                assertFalse(server.alive)
            }
            assertTrue(socket.isClosed)
        } finally { temp.deleteRecursively() }
    }
}
