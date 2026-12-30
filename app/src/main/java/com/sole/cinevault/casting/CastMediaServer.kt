package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

/** Single-use server instance, owned by one Cast session. No Nearby routes or catalogue. */
class CastMediaServer(
    private val authorization: CastMediaAuthorization,
    private val resolve: (String) -> Media?,
    private val onActivity: () -> Unit = {},
) : AutoCloseable {
    data class Media(val item: ShareableLibraryItem, val file: File, val mimeType: String)
    private val workers = Executors.newFixedThreadPool(8)
    private val slots = Semaphore(8)
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private var server: ServerSocket? = null
    private var closed = false

    @Synchronized
    fun start(bindAddress: InetAddress, receiverAddress: InetAddress): Int {
        check(!closed)
        require(!bindAddress.isAnyLocalAddress && !bindAddress.isMulticastAddress)
        require(!receiverAddress.isAnyLocalAddress && !receiverAddress.isMulticastAddress)
        check(server == null)
        val listener = ServerSocket(0, 8, bindAddress)
        server = listener
        Thread {
            while (!listener.isClosed) {
                val client = runCatching { listener.accept() }.getOrNull() ?: break
                synchronized(this) {
                    if (closed || client.inetAddress != receiverAddress || !slots.tryAcquire()) {
                        runCatching { client.close() }
                    } else {
                        clients.add(client)
                        workers.execute {
                            try { client.use { handle(it) } }
                            catch (_: Exception) { /* Isolate individual request failures. */ }
                            finally { clients.remove(client); slots.release() }
                        }
                    }
                }
            }
        }.apply { name = "CastMediaAccept"; isDaemon = true; start() }
        return listener.localPort
    }

    private fun handle(client: Socket) {
        client.soTimeout = 10_000
        val input = client.getInputStream().buffered()
        fun line(): String {
            val bytes = java.io.ByteArrayOutputStream()
            while (bytes.size() < 8192) {
                val b = input.read()
                if (b < 0) throw java.io.EOFException()
                if (b == 10) return bytes.toString("ISO-8859-1").trimEnd('\r')
                bytes.write(b)
            }
            throw java.io.IOException("Header too long")
        }
        val request = line().split(' ')
        if (request.size != 3) return
        val headers = mutableMapOf<String, String>()
        var ended = false
        repeat(64) {
            if (!ended) {
                val value = line()
                if (value.isEmpty()) ended = true
                else {
                    val key = value.substringBefore(':').trim().lowercase()
                    if (key == "range" && key in headers) return
                    headers[key] = value.substringAfter(':', "").trim()
                }
            }
        }
        if (!ended) return
        // Opaque URL-safe media identifiers, never filesystem paths.
        val match = Regex("/cast/([A-Za-z0-9_-]{1,128})\\?token=([a-f0-9]{64})").matchEntire(request[1])
        val id = match?.groupValues?.get(1)
        val token = match?.groupValues?.get(2)
        val media = if (id != null && authorization.authenticates(token)) resolve(id) else null
        val allowed = media != null && media.item.id == id && authorization.permits(token, media.item)
        val response = if (!allowed || media == null) CastMediaResponse(403) else
            planCastMediaResponse(authorization, token, media.item, request[0],
                if (media.file.isFile) media.file.length() else -1L, media.mimeType, headers["range"])
        val out = client.getOutputStream()
        val reason = when (response.status) {
            200 -> "OK"; 206 -> "Partial Content"; 403 -> "Forbidden"
            404 -> "Not Found"; 405 -> "Method Not Allowed"; 416 -> "Range Not Satisfiable"
            else -> "Error"
        }
        val responseHeaders = response.headers.toMutableMap()
        responseHeaders.putIfAbsent("Content-Length", "0")
        responseHeaders["Connection"] = "close"
        out.write(buildString {
            append("HTTP/1.1 ${response.status} $reason\r\n")
            responseHeaders.forEach { (key, value) -> append("$key: $value\r\n") }
            append("\r\n")
        }.toByteArray(Charsets.ISO_8859_1))
        val range = response.range
        if (response.sendBody && range != null && media != null) {
            RandomAccessFile(media.file, "r").use { file ->
                file.seek(range.start)
                var remaining = range.length
                val buffer = ByteArray(64 * 1024)
                while (remaining > 0 && authorization.permits(token, media.item)) {
                    // Re-resolve on every chunk: a revoked privacy decision must
                    // terminate an already-open response, not only future requests.
                    val current = id?.let(resolve) ?: break
                    if (current.item != media.item || current.file != media.file ||
                        !authorization.permits(token, current.item)) break
                    val count = file.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                    if (count <= 0) break
                    out.write(buffer, 0, count)
                    remaining -= count
                    onActivity()
                }
            }
        }
        out.flush()
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        authorization.revoke()
        runCatching { server?.close() }
        clients.forEach { runCatching { it.close() } }
        workers.shutdownNow()
    }
}
