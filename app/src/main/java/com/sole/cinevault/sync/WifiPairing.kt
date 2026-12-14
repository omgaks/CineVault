package com.sole.cinevault.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Base64
import com.google.gson.Gson
import com.sole.cinevault.openSecurePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume

/** A device this one is paired with, and the secret key the two share. */
data class PairedDevice(val id: String, val name: String, val keyB64: String)

/** Wire messages. Every message is encrypted with the pair's shared key; a wrong key simply fails. */
data class PairMessage(val t: String = "", val id: String = "", val name: String = "", val pkg: SyncPackage? = null)

/** Parsed content of the pairing QR code. */
data class PairInvite(val host: String, val port: Int, val keyB64: String, val deviceId: String, val deviceName: String)

object PairCrypto {
    private val rng = SecureRandom()
    private val gson = Gson()

    fun newKey(): ByteArray = ByteArray(32).also(rng::nextBytes)

    fun seal(msg: PairMessage, key: ByteArray): ByteArray {
        val iv = ByteArray(12).also(rng::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return iv + c.doFinal(gson.toJson(msg).toByteArray(Charsets.UTF_8))
    }

    /** Null when the key is wrong or the data is damaged. */
    fun open(bytes: ByteArray, key: ByteArray): PairMessage? {
        if (bytes.size < 12 + 16) return null
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            gson.fromJson(c.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8), PairMessage::class.java)
        } catch (e: AEADBadTagException) {
            null
        } catch (e: java.security.GeneralSecurityException) {
            null
        } catch (e: com.google.gson.JsonParseException) {
            null
        }
    }

    fun encodeKey(key: ByteArray): String = Base64.encodeToString(key, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    fun decodeKey(b64: String): ByteArray = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

/** The QR payload: `cinevault-pair:1?h=host&p=port&k=key&d=deviceId&n=name`. */
object PairInviteCodec {
    private const val PREFIX = "cinevault-pair:1?"

    fun encode(i: PairInvite): String =
        PREFIX + listOf("h" to i.host, "p" to i.port.toString(), "k" to i.keyB64, "d" to i.deviceId, "n" to i.deviceName)
            .joinToString("&") { (k, v) -> k + "=" + java.net.URLEncoder.encode(v, "UTF-8") }

    fun decode(text: String): PairInvite? {
        if (!text.startsWith(PREFIX)) return null
        val map = text.removePrefix(PREFIX).split("&").mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i) to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }.toMap()
        val port = map["p"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val host = map["h"]?.takeIf { it.isNotBlank() } ?: return null
        val key = map["k"]?.takeIf { it.length >= 40 } ?: return null
        val id = map["d"]?.takeIf { it.isNotBlank() } ?: return null
        return PairInvite(host, port, key, id, map["n"].orEmpty().take(40))
    }
}

/** Paired devices, stored encrypted because they hold secret keys. */
object PairedDevices {
    private const val PREFS = "cinevault_wifi_pairs_secure"

    internal fun read(context: Context) = PairedDeviceStoreCodec.read {
        openSecurePrefs(context, PREFS).getString("list", "[]")
    }

    fun list(context: Context): List<PairedDevice> = read(context).orEmpty()

    private fun save(context: Context, list: List<PairedDevice>) {
        openSecurePrefs(context, PREFS).edit().putString("list", PairedDeviceStoreCodec.encode(list)).apply()
    }

    fun add(context: Context, d: PairedDevice) {
        val existing = read(context) ?: error("Cannot read encrypted pairings")
        save(context, existing.filterNot { it.id == d.id } + d)
    }

    fun remove(context: Context, id: String) {
        val existing = read(context) ?: return
        save(context, existing.filterNot { it.id == id })
    }
}

/** Direct Wi-Fi sync between your own paired devices: no server, everything encrypted with the pair's key. */
object WifiSync {
    private const val SERVICE_TYPE = "_cvsync._tcp."
    private const val MAX_FRAME = 64 * 1024 * 1024
    private const val PAIRING_WINDOW_MS = 3 * 60 * 1000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** The name the person gave the phone, else maker and model. */
    private fun deviceName(app: Context): String {
        val given = runCatching { android.provider.Settings.Global.getString(app.contentResolver, "device_name") }.getOrNull()
        return (given?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER} ${Build.MODEL}".trim()).take(40)
    }

    @Volatile private var server: ServerSocket? = null
    @Volatile private var registration: NsdManager.RegistrationListener? = null
    @Volatile private var pairingKey: ByteArray? = null
    @Volatile private var pairingExpires = 0L

    /** Bumped when a device pairs, so the screen refreshes its list. */
    @Volatile var pairedVersion = 0
        private set

    // ── frames ──────────────────────────────────────────────────────────────
    private fun writeFrame(s: Socket, bytes: ByteArray) {
        val out = DataOutputStream(s.getOutputStream())
        out.writeInt(bytes.size); out.write(bytes); out.flush()
    }

    private fun readFrame(s: Socket): ByteArray? {
        val input = DataInputStream(s.getInputStream())
        val n = input.readInt()
        if (n <= 0 || n > MAX_FRAME) return null
        return ByteArray(n).also { input.readFully(it) }
    }

    // ── server ──────────────────────────────────────────────────────────────
    /** Starts listening (once) so paired devices and a pairing scan can reach this one. */
    fun ensureRunning(context: Context) {
        if (server != null) return
        val app = context.applicationContext
        synchronized(this) {
            if (server != null) return
            val socket = runCatching { ServerSocket(0) }.getOrNull() ?: return
            server = socket
            register(app, socket.localPort)
            scope.launch {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { runCatching { handle(app, client) }; runCatching { client.close() } }
                }
            }
        }
    }

    private fun register(app: Context, port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = "cv-" + SyncStores.deviceId(app).take(8)
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("id", SyncStores.deviceId(app).take(8))
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) = Unit
            override fun onServiceUnregistered(i: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) = Unit
        }
        registration = listener
        runCatching { app.getSystemService(NsdManager::class.java).registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private suspend fun handle(app: Context, client: Socket) {
        client.soTimeout = 30_000
        val frame = readFrame(client) ?: return

        // 1. A device scanning our QR code.
        val pk = pairingKey
        if (pk != null && System.currentTimeMillis() < pairingExpires) {
            val msg = PairCrypto.open(frame, pk)
            if (msg != null && msg.t == "pair" && PairedDeviceStoreCodec.validId(msg.id)) {
                PairedDevices.add(app, PairedDevice(msg.id, msg.name.ifBlank { "Device" }, PairCrypto.encodeKey(pk)))
                writeFrame(client, PairCrypto.seal(PairMessage("paired", SyncStores.deviceId(app), deviceName(app)), pk))
                pairingKey = null
                pairedVersion++
                return
            }
        }
        // 2. A paired device asking to sync: the key that opens the message tells us who it is.
        for (d in PairedDevices.list(app)) {
            val key = PairCrypto.decodeKey(d.keyB64)
            val msg = PairCrypto.open(frame, key) ?: continue
            if (msg.t != "sync" || msg.id != d.id || msg.pkg == null) return
            if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return
            val merged = SyncEngine.mergeIn(app, msg.pkg)
            writeFrame(client, PairCrypto.seal(PairMessage("merged", SyncStores.deviceId(app), deviceName(app), merged), key))
            return
        }
    }

    // ── pairing ─────────────────────────────────────────────────────────────
    /** Opens a 3-minute pairing window and returns the text for the QR code. Null if no Wi-Fi address was found. */
    fun beginPairing(context: Context): PairInvite? {
        val app = context.applicationContext
        ensureRunning(app)
        val port = server?.localPort ?: return null
        val host = localAddress() ?: return null
        val key = PairCrypto.newKey()
        pairingKey = key
        pairingExpires = System.currentTimeMillis() + PAIRING_WINDOW_MS
        return PairInvite(host, port, PairCrypto.encodeKey(key), SyncStores.deviceId(app), deviceName(app))
    }

    val pairingExpiresAt: Long get() = pairingExpires

    fun endPairing() { pairingKey = null }

    /** Scanned side: introduce ourselves with the key from the QR code, then store the other device. */
    suspend fun pairWith(context: Context, invite: PairInvite): String = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        runCatching {
            require(PairedDeviceStoreCodec.validId(invite.deviceId)) { "Invalid device ID" }
            val key = PairCrypto.decodeKey(invite.keyB64)
            require(key.size == 32) { "Invalid pairing key" }
            Socket().use { s ->
                s.connect(InetSocketAddress(invite.host, invite.port), 6_000)
                s.soTimeout = 15_000
                writeFrame(s, PairCrypto.seal(PairMessage("pair", SyncStores.deviceId(app), deviceName(app)), key))
                val reply = readFrame(s)?.let { PairCrypto.open(it, key) }
                if (reply == null || reply.t != "paired") error("The other device did not accept the code")
                PairedDevices.add(app, PairedDevice(invite.deviceId, reply.name.ifBlank { invite.deviceName.ifBlank { "Device" } }, PairCrypto.encodeKey(key)))
            }
            pairedVersion++
            syncWith(app, PairedDevices.list(app).first { it.id == invite.deviceId }, InetSocketAddress(invite.host, invite.port))
            "Paired with ${invite.deviceName.ifBlank { "the other device" }} and synced."
        }.getOrElse { "Pairing failed: ${it.message ?: it.javaClass.simpleName}" }
    }

    // ── syncing ─────────────────────────────────────────────────────────────
    private suspend fun syncWith(app: Context, device: PairedDevice, address: InetSocketAddress) {
        val key = PairCrypto.decodeKey(device.keyB64)
        val mine = SyncStores.gather(app)
        Socket().use { s ->
            s.connect(address, 6_000)
            s.soTimeout = 60_000
            writeFrame(s, PairCrypto.seal(PairMessage("sync", SyncStores.deviceId(app), deviceName(app), mine), key))
            val reply = readFrame(s)?.let { PairCrypto.open(it, key) }
            val pkg = reply?.pkg ?: error("No answer from ${device.name}")
            SyncEngine.mergeIn(app, pkg)
        }
    }

    /** Finds every paired device that is on this Wi-Fi right now and syncs with it. */
    suspend fun syncAll(context: Context): String = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val paired = PairedDevices.read(app)
            ?: return@withContext "Cannot read encrypted pairings."
        if (paired.isEmpty()) return@withContext "No paired devices yet."
        ensureRunning(app)
        val found = discover(app)
        var done = 0
        var missing = 0
        var failed = 0
        for (d in paired) {
            val addr = found[d.id.take(8)]
            if (addr == null) { missing++; continue }
            if (runCatching { syncWith(app, d, addr) }.isSuccess) done++ else failed++
        }
        buildString {
            append(if (done == 0) "No device synced." else "Synced with $done device${if (done == 1) "" else "s"}.")
            if (missing > 0) append(" $missing not found on this Wi-Fi.")
            if (failed > 0) append(" $failed failed.")
        }
    }

    /** Quiet run at app start, at most every 10 minutes, never in a Kids profile. */
    @Volatile private var lastAuto = 0L
    suspend fun autoRun(context: Context) {
        if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return
        if (PairedDevices.list(context).isEmpty()) return
        ensureRunning(context)
        if (System.currentTimeMillis() - lastAuto < 10 * 60 * 1000L) return
        lastAuto = System.currentTimeMillis()
        syncAll(context)
    }

    // ── discovery ───────────────────────────────────────────────────────────
    @Suppress("DEPRECATION")
    private suspend fun discover(app: Context, windowMs: Long = 4_000L): Map<String, InetSocketAddress> {
        val nsd = app.getSystemService(NsdManager::class.java)
        val found = ConcurrentHashMap<String, InetSocketAddress>()
        val own = SyncStores.deviceId(app).take(8)
        withTimeoutOrNull(windowMs + 1_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(t: String) = Unit
                    override fun onServiceFound(info: NsdServiceInfo) {
                        if (!info.serviceType.startsWith("_cvsync._tcp")) return
                        nsd.resolveService(info, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(i: NsdServiceInfo, code: Int) = Unit
                            override fun onServiceResolved(r: NsdServiceInfo) {
                                val id = r.attributes["id"]?.toString(Charsets.UTF_8) ?: return
                                if (id == own) return
                                val host = (if (Build.VERSION.SDK_INT >= 34) r.hostAddresses.firstOrNull() else r.host) ?: return
                                found[id] = InetSocketAddress(host, r.port)
                            }
                        })
                    }
                    override fun onServiceLost(i: NsdServiceInfo) = Unit
                    override fun onDiscoveryStopped(t: String) = Unit
                    override fun onStartDiscoveryFailed(t: String, code: Int) { if (cont.isActive) cont.resume(Unit) }
                    override fun onStopDiscoveryFailed(t: String, code: Int) = Unit
                }
                nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    runCatching { nsd.stopServiceDiscovery(listener) }
                    if (cont.isActive) cont.resume(Unit)
                }, windowMs)
                cont.invokeOnCancellation { runCatching { nsd.stopServiceDiscovery(listener) } }
            }
        }
        return found
    }

    private fun localAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()
}
