package com.sole.cinevault.casting

import com.sole.cinevault.network.ReceiverProfileGrant
import com.sole.cinevault.network.ShareableLibraryItem
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ReceiverSecurityTest {
    private val file = File.createTempFile("receiver", ".mp4").apply { writeBytes(ByteArray(262144) { 42 }) }
    private val item = ShareableLibraryItem("item", file.absolutePath, "films", false)
    private val media = CastMediaServer.Media(item, file, "video/mp4")
    private val loop = InetAddress.getByName("127.0.0.1")
    private val all = CastLibrarySelection(CastLibraryScope.ENTIRE_LIBRARY)
    @After fun cleanup() { file.delete() }

    private fun fetch(port: Int, token: String, id: String = "item", headers: String = "") =
        Socket(loop, port).use {
            it.soTimeout = 5000
            it.getOutputStream().write("GET /cast/$id?token=$token HTTP/1.1\r\nHost: local\r\n$headers\r\n".toByteArray())
            it.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
        }

    @Test fun profileAndRestrictedAccessFailClosedAcrossSwitchBack() {
        for (change in listOf(Triple("other", false, 0L), Triple("adult", true, 0L), Triple("adult", false, 2L))) {
            val grant = ReceiverProfileGrant("adult", 0)
            assertTrue(grant.permits("adult", false, 0))
            assertFalse(grant.permits(change.first, change.second, change.third))
            assertFalse(grant.permits("adult", false, 0))
        }
    }

    @Test fun grantRotationPreservesDeadlineAndShutdownRejectsLatePreparation() {
        var now = 100L
        var locks = false
        val runtime = CastStreamingRuntime({ now }, { locks = true }, {}, { locks = false })
        runtime.use {
            val first = it.start(loop, loop, all, 100L) { media }
            assertTrue(locks)
            assertFalse(first.toString().contains(first.token))
            now = 195
            val next = it.start(loop, loop, all) { media }
            assertEquals(5L, it.remainingMs())
            assertTrue(fetch(next.port, first.token).startsWith("HTTP/1.1 403"))
            assertTrue(fetch(next.port, next.token).startsWith("HTTP/1.1 200"))
            now = 200
            assertFalse(it.isActive())
            assertTrue(fetch(next.port, next.token).startsWith("HTTP/1.1 403"))
        }
        runtime.close()
        assertFalse(locks)
        assertThrows(IllegalStateException::class.java) { runtime.start(loop, loop, all) { media } }
    }

    @Test fun invalidIdsAndTokensNeverReachResolver() {
        val auth = CastMediaAuthorization()
        val key = auth.issue(all)
        val calls = AtomicInteger()
        CastMediaServer(auth, { calls.incrementAndGet(); media }).use {
            val port = it.start(loop, loop)
            for (id in listOf("../item", "%2e%2e%2fitem", "item/other", "", "x".repeat(129))) {
                assertTrue(fetch(port, key, id).startsWith("HTTP/1.1 403"))
            }
            assertTrue(fetch(port, "0".repeat(64)).startsWith("HTTP/1.1 403"))
            assertEquals(0, calls.get())
            assertTrue(fetch(port, key, "other").startsWith("HTTP/1.1 403"))
            val duplicate = fetch(port, key, headers = "Range: bytes=0-1\r\nrange: bytes=2-3\r\n")
            assertTrue(duplicate.isEmpty())
            for (range in listOf("", "bytes=0-999999999999999999999", "bytes=--1", "bytes=1-2,4-5")) {
                val response = fetch(port, key, headers = "Range: $range\r\n")
                assertTrue(response.startsWith("HTTP/1.1 416"))
                assertFalse(response.contains(key))
                assertFalse(response.contains(file.absolutePath))
            }
        }
    }

    @Test fun concurrentStreamsStopAtRevocationBoundary() {
        val auth = CastMediaAuthorization()
        val key = auth.issue(all)
        val started = CountDownLatch(2)
        val resume = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            CastMediaServer(auth, { media }, {
                started.countDown()
                resume.await(5, TimeUnit.SECONDS)
            }).use { server ->
                val port = server.start(loop, loop)
                val reads = List(2) { pool.submit<String> { fetch(port, key) } }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                auth.revoke()
                resume.countDown()
                reads.forEach {
                    val result = it.get(5, TimeUnit.SECONDS)
                    assertTrue(result.startsWith("HTTP/1.1 200"))
                    assertEquals(65536, result.substringAfter("\r\n\r\n").length)
                }
                assertTrue(fetch(port, key).startsWith("HTTP/1.1 403"))
            }
        } finally {
            resume.countDown()
            pool.shutdownNow()
        }
    }

    @Test fun wrongReceiverCannotOpenAStreamEvenWithCorrectCapability() {
        val auth = CastMediaAuthorization()
        val key = auth.issue(all)
        val calls = AtomicInteger()
        CastMediaServer(auth, { calls.incrementAndGet(); media }).use {
            val port = it.start(loop, InetAddress.getByName("127.0.0.2"))
            val response = try { fetch(port, key) } catch (_: java.net.SocketException) { "" }
            assertTrue(response.isEmpty())
            assertEquals(0, calls.get())
        }
    }
}
