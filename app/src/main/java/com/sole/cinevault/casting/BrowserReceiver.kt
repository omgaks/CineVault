package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import java.io.*
import java.net.*
import java.security.SecureRandom
import java.util.concurrent.*
import javax.net.ssl.*

internal data class BrowserProgress(val position: Long, val state: String)

/** One file, one peer, no directory service. All credentials die with this listener. */
internal class BrowserReceiver(
    private val listener: SSLServerSocket,
    host: String,
    private val grant: BrowserApproval,
    private val item: ShareableLibraryItem,
    private val file: File,
    private val page: ByteArray,
    private val script: ByteArray,
    private val resume: Long,
    private val clock: () -> Long,
) : Closeable {
    private val origin = URI("https://$host:${listener.localPort}")
    val invitation = checkNotNull(grant.invite(origin))
    private val mime = checkNotNull(castMediaMimeType(file.name))
    private val session = ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    private val cookie = "__Host-CineVault=$session"
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private val pool = Executors.newFixedThreadPool(6)
    private val size = file.length()
    private val stamp = file.lastModified()
    @Volatile private var peer = ""
    @Volatile private var token: String? = null
    @Volatile var pending: String? = null
        private set
    @Volatile var progress = BrowserProgress(resume, "waiting")
        private set
    @Volatile private var last = 0L
    val active get() = token != null
    val alive get() = !listener.isClosed && grant.alive() && (!active || clock() - last < 20_000)

    @Synchronized fun approve(id: String): Boolean {
        if (id != pending || !alive) return false
        last = clock()
        token = grant.approve(id, peer) ?: return false
        pending = null
        return true
    }

    fun start() {
        pool.execute {
            try {
                while (alive) {
                    val socket = listener.accept() as SSLSocket
                    if ((!socket.inetAddress.isSiteLocalAddress && !(listener.inetAddress.isLoopbackAddress && socket.inetAddress.isLoopbackAddress)) || clients.size >= 5) {
                        socket.close()
                        continue
                    }
                    clients.add(socket)
                    if (!alive) { socket.close(); break }
                    pool.execute {
                        try {
                            socket.use {
                                it.soTimeout = 5000
                                it.startHandshake()
                                handle(it)
                            }
                        } catch (_: IOException) {
                            // Ranges are routinely cancelled by browsers during seek.
                        } finally { clients.remove(socket) }
                    }
                }
            } catch (_: IOException) {
                close()
            } catch (_: RejectedExecutionException) { close() }
        }
    }

    private fun handle(socket: Socket) {
        val input = socket.getInputStream().buffered()
        val out = socket.getOutputStream()
        val address = socket.inetAddress.hostAddress ?: return
        val request = readBrowserRequest(input, origin) ?: return
        val (method, path, headers) = request
        fun send(code: Int, bytes: ByteArray = byteArrayOf(), type: String = "text/plain", extra: Map<String, String> = emptyMap()) {
            val fields = mapOf("Content-Length" to bytes.size.toString(), "Content-Type" to type,
                "Cache-Control" to "no-store", "Connection" to "close", "Referrer-Policy" to "no-referrer",
                "X-Content-Type-Options" to "nosniff", "Cross-Origin-Resource-Policy" to "same-origin",
                "Content-Security-Policy" to "default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; media-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'") + extra
            out.write(("HTTP/1.1 $code Response\r\n" + fields.entries.joinToString("") { "${it.key}: ${it.value}\r\n" } + "\r\n").toByteArray())
            if (method != "HEAD") out.write(bytes)
        }
        if (!alive) return send(403)
        if (method == "GET" && path == "/receiver") return send(200, page, "text/html; charset=utf-8")
        if (method == "GET" && path == "/app.js") return send(200, script, "text/javascript")
        if (method == "POST" && path == "/join") {
            val id = grant.request(headers["x-invite"].orEmpty(), address, true) ?: return send(403)
            peer = address
            pending = id
            return send(200, id.toByteArray(), extra = mapOf("Set-Cookie" to "$cookie; Secure; HttpOnly; SameSite=Strict; Path=/; Max-Age=1890"))
        }
        if (address != peer || headers["cookie"]?.split("; ")?.contains(cookie) != true) return send(403)
        if (!active) return send(202)
        if (file.length() != size || file.lastModified() != stamp || !grant.permits(peer, token, item)) return send(403)
        if (method == "POST" && path == "/status") {
            val state = headers["x-state"]
            if (state != null) {
                if (state !in setOf("playing","paused","ended","unsupported","returned","waiting")) return send(400)
                val pos = headers["x-position"]?.toLongOrNull()?.takeIf { it in 0..604800000L } ?: return send(400)
                progress = BrowserProgress(pos, state)
            }
            last = clock()
            return send(200, "$mime $resume".toByteArray())
        }
        if (path != "/movie" || method == "POST") return send(403)
        val response = grant.response(peer, token, item, method, size, mime, headers["range"])
        send(response.status, extra = response.headers)
        val range = response.range ?: return
        if (!response.sendBody) return
        RandomAccessFile(file, "r").use { source ->
            source.seek(range.start)
            var left = range.length
            val buf = ByteArray(65536)
            while (left > 0 && alive && grant.permits(peer, token, item)) {
                val count = source.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
                if (count <= 0) break
                out.write(buf, 0, count)
                left -= count
            }
        }
    }

    /** Revoke synchronously. TLS shutdown may flush close_notify and must stay off the UI thread. */
    fun revokeFromUi() {
        grant.close()
        token = null
        kotlinx.coroutines.Dispatchers.IO.dispatch(kotlin.coroutines.EmptyCoroutineContext, Runnable { close() })
    }

    override fun close() {
        runCatching { listener.close() }
        clients.forEach { runCatching { it.close() } }
        pool.shutdownNow()
        grant.close()
        token = null
    }
}

internal fun readBrowserRequest(input: InputStream, origin: URI): Triple<String, String, Map<String,String>>? {
    val data = StringBuilder()
    while (true) {
        val ch = input.read()
        if (data.length >= 8192 || (ch !in 32..126 && ch != 13 && ch != 10)) return null
        data.append(ch.toChar())
        if (data.endsWith("\r\n\r\n")) break
    }
    val lines = data.dropLast(4).toString().split("\r\n")
    val parts = lines.first().split(' ')
    if (parts.size != 3 || parts.last() != "HTTP/1.1" || parts.first() !in setOf("GET","HEAD","POST")) return null
    val headers = mutableMapOf<String,String>()
    for (line in lines.drop(1)) {
        val key = line.substringBefore(':').lowercase()
        if (':' !in line || !key.matches(Regex("[a-z0-9-]+")) || key in headers || '\n' in line || '\r' in line) return null
        headers[key] = line.substringAfter(':').trim()
    }
    if (headers["host"] != origin.rawAuthority || "transfer-encoding" in headers ||
        (headers["content-length"] ?: "0") != "0") return null
    if ("origin" in headers && headers["origin"] != origin.toString()) return null
    if (parts.first() == "POST" && (headers["origin"] != origin.toString() || headers["x-cinevault"] != "1")) return null
    if (parts[1] == "/movie" && headers["sec-fetch-site"] != "same-origin") return null
    return Triple(parts.first(), parts[1], headers)
}
