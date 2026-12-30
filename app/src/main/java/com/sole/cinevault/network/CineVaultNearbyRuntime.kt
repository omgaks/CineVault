package com.sole.cinevault.network

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.sole.cinevault.library.isRestrictedFolderItem
import com.sole.cinevault.library.loadLibraryCache
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.UUID
import com.sole.cinevault.profiles.ProfileStore
import com.sole.cinevault.profiles.ParentalPolicy
import com.sole.cinevault.library.secretVisibilityRevision
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CineVaultSharingState(
    val running: Boolean = false,
    val endpoint: String? = null,
    val invite: NearbyPairingInvite? = null,
    val pending: NearbyPairingRequest? = null,
    val approved: NearbyPairingSession? = null,
)

class CineVaultNearbyRuntime(context: Context) {
    private val app = context.applicationContext
    private val authorization = CineVaultDirectAuthorization()
    private val policy = NearbyPairingPolicy()
    private val advertiser = CineVaultLanAdvertiser(app)
    private val sharingLocks = CineVaultSharingLocks(app)
    private val discovery = CineVaultLanDiscoveryProvider(app)
    private val directClient = CineVaultDirectClient()
    private val reconnectStore = CineVaultReconnectStore(app)
    private val startLock = Mutex()
    @Volatile private var scopeLive: () -> Boolean = { false }
    @Volatile private var selection = ShareLibrarySelection(SharedLibraryScope.ENTIRE_LIBRARY)
    private val server = CineVaultDirectServer(
        authorization = authorization,
        mediaProvider = { mediaSnapshot },
        scopeLive = { scopeLive() },
        selectionProvider = { selection },
        onActivity = sharingLocks::onActivity,
    )
    @Volatile private var mediaSnapshot: List<CineVaultDirectMedia> = emptyList()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var discoveryJob: Job? = null
    private var pairingJob: Job? = null
    private var hostApprovalJob: Job? = null

    private val _connectState = MutableStateFlow(CineVaultConnectState())
    val connectState: StateFlow<CineVaultConnectState> = _connectState.asStateFlow()

    val deviceId: String by lazy {
        val prefs = app.getSharedPreferences("cinevault_nearby", Context.MODE_PRIVATE)
        prefs.getString("device_id", null)?.takeIf(::isSafeLanDeviceId)
            ?: ("cv_" + UUID.randomUUID().toString().replace("-", "")).also {
                prefs.edit().putString("device_id", it).apply()
            }
    }

    val deviceName: String
        get() = "CineVault • " + (Build.MODEL?.trim()?.takeIf(String::isNotBlank) ?: "Android")

    val rememberedPeer: RememberedCineVaultPeer?
        get() = reconnectStore.load()

    private fun update(block: (CineVaultConnectState) -> CineVaultConnectState) {
        _connectState.value = block(_connectState.value)
    }

    private fun publish(sharing: CineVaultSharingState): CineVaultSharingState {
        update { it.withSharing(sharing) }
        return sharing
    }

    suspend fun startSharing(newSelection: ShareLibrarySelection): CineVaultSharingState =
        startLock.withLock {
            check(!server.isRunning()) { "Stop sharing before changing access." }
            val owner = ReceiverProfileGrant(ProfileStore.activeProfileId(), ProfileStore.receiverProfileRevision)
            val revision = secretVisibilityRevision.get()
            val live = { owner.permits(ProfileStore.activeProfileId(), ParentalPolicy.isKids,
                ProfileStore.receiverProfileRevision) && secretVisibilityRevision.get() == revision }
            val requested = newSelection.copy(folderIds = newSelection.folderIds.toSet(),
                movieIds = newSelection.movieIds.toSet())
            val candidates = eligibleNearbyMedia()
            val allowed = filterShareableLibrary(candidates.map {
                ShareableLibraryItem(it.id, it.file.absolutePath, it.folderId, it.isVaultOrSecret)
            }, requested).mapTo(hashSetOf()) { it.id }
            require(allowed.isNotEmpty()) { "Select at least one eligible local movie." }
            withContext(Dispatchers.IO) {
                runCatching {
                    check(live()) { "Profile or privacy changed. Select movies again." }
                    scopeLive = live
                    selection = requested
                    mediaSnapshot = candidates.filter { it.id in allowed }
                    val port = server.start()
                    val host = localIpv4Address() ?: run {
                        server.stop()
                        error("CineVault could not determine this device's Wi-Fi address.")
                    }
                    advertiser.start(deviceId, deviceName, port)
                    sharingLocks.onSharingStarted()
                    val invite = policy.createInvite(deviceId, deviceName)
                    val sharing = publish(CineVaultSharingState(true, "http://$host:$port", invite))

                    // Device 1 must notice a genuine new/reconnect request without requiring
                    // the user to reopen Share Library or touch the Sharing On control.
                    startHostApprovalWatcher()

                    // The host is now serving real media bytes. Keep that ownership outside
                    // MainActivity so Home/Recents/WhatsApp/calls do not tear down the LAN
                    // endpoint while a second CineVault is watching.
                    ContextCompat.startForegroundService(
                        app,
                        Intent(app, CineVaultNearbySharingService::class.java),
                    )
                    sharing
                }.getOrElse { failure ->
                    stopHostApprovalWatcher()
                    advertiser.stop()
                    server.stop()
                    sharingLocks.releaseAll()
                    mediaSnapshot = emptyList()
                    update { it.withError(failure.message ?: "Could not start CineVault sharing.") }
                    throw failure
                }
            }
        }

    private fun startHostApprovalWatcher() {
        hostApprovalJob?.cancel()
        hostApprovalJob = engineScope.launch {
            while (isActive) {
                val current = _connectState.value.sharing
                if (!current.running || !server.isRunning()) break

                if (!scopeLive()) {
                    stopSharing()
                    break
                }
                val requests = runCatching { server.pendingRequests() }.getOrDefault(emptyList())
                val request = requests.firstOrNull { it.inviteNonce == current.invite?.nonce }
                    ?: requests.firstOrNull()

                if (request != current.pending) {
                    publish(current.copy(pending = request))
                }

                delay(HOST_APPROVAL_POLL_MS)
            }
        }
    }

    private fun stopHostApprovalWatcher() {
        hostApprovalJob?.cancel()
        hostApprovalJob = null
    }

    fun refresh(state: CineVaultSharingState = _connectState.value.sharing): CineVaultSharingState {
        if (!state.running) return publish(state)
        val requests = server.pendingRequests()
        val request = requests.firstOrNull { it.inviteNonce == state.invite?.nonce }
            ?: requests.firstOrNull()
        return publish(state.copy(pending = request))
    }

    fun approve(state: CineVaultSharingState): CineVaultSharingState {
        val invite = state.invite ?: return state
        val request = state.pending ?: return state
        val session = if (request.inviteNonce == invite.nonce) server.approve(invite, request, policy)
        else server.approveDiscovered(request)
        return session?.let { publish(state.copy(pending = null, approved = it)) } ?: state
    }

    fun deny(state: CineVaultSharingState): CineVaultSharingState {
        state.pending?.let(server::deny)
        return publish(state.copy(pending = null))
    }

    fun stopSharing(): CineVaultSharingState {
        scopeLive = { false }
        stopHostApprovalWatcher()
        advertiser.stop()
        server.stop()
        sharingLocks.releaseAll()
        mediaSnapshot = emptyList()
        val stopped = publish(CineVaultSharingState())
        app.stopService(Intent(app, CineVaultNearbySharingService::class.java))
        return stopped
    }

    /** Safety net for the foreground owner: never leave locks held if it goes away. */
    fun releaseSharingLocks() = sharingLocks.releaseAll()

    /** Used by the foreground owner without exposing the server itself. */
    fun isSharingActive(): Boolean = server.isRunning() && _connectState.value.sharing.running

    fun findCineVaultPeers() {
        discoveryJob?.cancel()
        discoveryJob = engineScope.launch {
            update {
                it.copy(
                    enabled = true,
                    phase = CineVaultConnectPhase.DISCOVERING,
                    discoveredPeers = emptyList(),
                    message = null,
                )
            }
            val peers = runCatching { discovery.discover() }
                .getOrElse {
                    update { state -> state.withError("Nearby discovery failed. ${it.message.orEmpty()}".trim()) }
                    return@launch
                }
                .filter { it.kind == NetworkDiscoveryKind.CINEVAULT && it.id != deviceId }

            update { current ->
                current.copy(
                    enabled = current.sharing.running || current.remoteConnection != null,
                    phase = when {
                        current.remoteConnection != null -> CineVaultConnectPhase.CONNECTED
                        current.sharing.pending != null -> CineVaultConnectPhase.APPROVAL_REQUIRED
                        current.sharing.approved != null -> CineVaultConnectPhase.APPROVED
                        current.sharing.running -> CineVaultConnectPhase.AVAILABLE
                        else -> CineVaultConnectPhase.OFF
                    },
                    discoveredPeers = sanitizeDiscoveredDevices(peers),
                    message = null,
                )
            }
        }
    }

    fun reconnectLastPeer(onConnected: (NetworkSource) -> Unit = {}) {
        val remembered = reconnectStore.load()
        if (remembered == null) {
            update { it.withError("No previous CineVault device is remembered.") }
            return
        }
        connectToPeer(remembered.asDiscoveredDevice(), onConnected = onConnected)
    }

    fun forgetLastPeer() {
        reconnectStore.clear()
    }

    fun connectToPeer(
        device: DiscoveredNetworkDevice,
        qr: CineVaultQrPayload? = null,
        onConnected: (NetworkSource) -> Unit = {},
    ) {
        if (pairingJob?.isActive == true) return
        pairingJob = engineScope.launch {
            val endpoint = device.addressHint
            if (endpoint.isNullOrBlank()) {
                update { it.withError("This CineVault device did not provide a usable Nearby address.") }
                return@launch
            }
            val request = createNearbyPairRequest(deviceId, deviceName, qr)
            update {
                it.copy(
                    enabled = true,
                    phase = CineVaultConnectPhase.REQUESTING_APPROVAL,
                    connectingPeer = device,
                    connectingCode = request?.let { r -> pairingCode(r.inviteNonce) },
                    message = "Waiting for approval on ${device.displayName}…",
                )
            }
            try {
                request ?: error("Could not create pairing request.")
                val initial = directClient.requestPairing(endpoint, request)
                if (initial.state == "error" || initial.state == "denied") {
                    error(initial.message ?: "Pairing request failed.")
                }
                var approved = initial.takeIf { it.state == "approved" }
                repeat(120) {
                    if (approved != null) return@repeat
                    delay(750)
                    val result = directClient.pollApproval(endpoint, request.remoteDeviceId, request.inviteNonce)
                    when (result.state) {
                        "approved" -> approved = result
                        "denied", "error" -> error(result.message ?: "The sharing device declined the request.")
                    }
                }
                val result = approved ?: error("Approval timed out. Try again when the other device is ready.")
                val token = result.sessionToken ?: error("The approved session did not contain an access token.")
                val expiry = result.expiresAtEpochMs ?: error("The approved session did not contain an expiry.")
                val session = NearbyPairingSession(device.id, token, expiry)
                val source = CineVaultDirectNetworkSource(device.displayName, endpoint, session)
                when (val test = source.testConnection()) {
                    NetworkConnectionResult.Connected -> Unit
                    is NetworkConnectionResult.Failed -> error(test.userMessage)
                    else -> error("CineVault Nearby connection could not be verified.")
                }
                val connection = CineVaultRemoteConnection(device, endpoint, session)
                val sharedCount = source.scan().size
                reconnectStore.remember(connection)
                update {
                    it.copy(
                        enabled = true,
                        phase = CineVaultConnectPhase.CONNECTED,
                        connectingPeer = null,
                        connectingCode = null,
                        remoteConnection = connection,
                        remoteVideoCount = sharedCount,
                        message = null,
                    )
                }
                withContext(Dispatchers.Main.immediate) { onConnected(source) }
            } catch (t: Throwable) {
                update { it.withError(t.message ?: "Could not connect to this CineVault device.") }
            }
        }
    }

    internal fun libraryResult(source: CineVaultDirectNetworkSource, result: RemoteLibraryState) {
        if (result.loading) return
        update { old ->
            val connection = old.remoteConnection
            if (connection == null || !source.matches(connection)) old
            else if (result.connected) old.copy(phase = CineVaultConnectPhase.CONNECTED,
                remoteVideoCount = result.videos.size, message = null)
            else old.copy(remoteConnection = null, remoteVideoCount = null)
                .withError(result.errorMessage ?: "Library unavailable. Reconnect to the host.")
        }
    }

    fun disconnectPeer() {
        pairingJob?.cancel()
        pairingJob = null
        update { current ->
            current.copy(
                enabled = current.sharing.running,
                phase = when {
                    current.sharing.pending != null -> CineVaultConnectPhase.APPROVAL_REQUIRED
                    current.sharing.approved != null -> CineVaultConnectPhase.APPROVED
                    current.sharing.running -> CineVaultConnectPhase.AVAILABLE
                    else -> CineVaultConnectPhase.OFF
                },
                connectingPeer = null,
                connectingCode = null,
                remoteConnection = null,
                remoteVideoCount = null,
                message = null,
            )
        }
    }

    fun clearConnectMessage() = update { it.afterMessageDismissed() }

    fun qrPayload(state: CineVaultSharingState): String? {
        val invite = state.invite ?: return null
        val endpoint = state.endpoint ?: return null
        fun enc(v: String) = URLEncoder.encode(v, Charsets.UTF_8.name()).replace("+", "%20")
        return "cinevault://nearby?id=${enc(deviceId)}&name=${enc(deviceName)}&endpoint=${enc(endpoint)}" +
            "&nonce=${enc(invite.nonce)}&expires=${invite.expiresAtEpochMs}"
    }

    fun selectionForFolders(folderIds: Set<String>) = shareSelectionForFolders(folderIds)

    /** Reuse local-file privacy filtering without initializing any Cast services. */
    internal suspend fun eligibleNearbyMedia(): List<CineVaultDirectMedia> = withContext(Dispatchers.IO) {
        availableCastMedia().distinctBy { it.id }.sortedBy { it.title.lowercase() }
    }

    /** Read-only catalogue for Cast; does not start or modify Nearby sharing. */
    suspend fun availableCastMedia(): List<CineVaultDirectMedia> = withContext(Dispatchers.IO) {
        if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return@withContext emptyList()
        val live = com.sole.cinevault.casting.CastLivePrivacy(app)
        val hiddenPaths = com.sole.cinevault.library.loadSecretVideoPaths(app)
        val hiddenFolders = com.sole.cinevault.library.loadSecretFolderPaths(app)
        loadLibraryCache(app)?.videos.orEmpty().mapNotNull { item ->
            if (isRestrictedFolderItem(item) ||
                com.sole.cinevault.library.isSecretItem(item, hiddenPaths, hiddenFolders)) return@mapNotNull null
            val file = File(item.video.path)
            if (!file.isFile) null else CineVaultDirectMedia(
                id = com.sole.cinevault.casting.castFileId(file.absolutePath),
                title = item.title.ifBlank { item.video.name },
                file = file,
                folderId = item.video.folderPath,
                posterRemoteUrl = item.posterUrl,
                isVaultOrSecret = false,
            ).takeIf(live::permits)
        }
    }

    /** Capture eligible metadata once; re-read live Secret preferences for each authorization.
     * Invoke the returned predicate on IO/server threads. Fail closed on preference errors. */
    suspend fun castPrivacyPredicate(profileRevision: Long): (CineVaultDirectMedia) -> Boolean = withContext(Dispatchers.IO) {
        val profileGrant = ReceiverProfileGrant(com.sole.cinevault.profiles.ProfileStore.activeProfileId(), profileRevision)
        val live = com.sole.cinevault.casting.CastLivePrivacy(app)
        val indexed = loadLibraryCache(app)?.videos.orEmpty().groupBy {
            File(it.video.path).absolutePath
        }
        val predicate: (CineVaultDirectMedia) -> Boolean = { media ->
            runCatching {
                val matches = indexed[media.file.absolutePath].orEmpty()
                val hiddenPaths = com.sole.cinevault.library.loadSecretVideoPaths(app)
                val hiddenFolders = com.sole.cinevault.library.loadSecretFolderPaths(app)
                profileGrant.permits(com.sole.cinevault.profiles.ProfileStore.activeProfileId(),
                    com.sole.cinevault.profiles.ParentalPolicy.isKids,
                    com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision) && live.permits(media) &&
                    !media.isVaultOrSecret && matches.isNotEmpty() && matches.none {
                    isRestrictedFolderItem(it) ||
                        com.sole.cinevault.library.isSecretItem(it, hiddenPaths, hiddenFolders)
                }
            }.getOrDefault(false)
        }
        predicate
    }

    private fun localIpv4Address(): String? =
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().asSequence()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { it.inetAddresses.toList().asSequence() }.filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress

    companion object {
        private const val HOST_APPROVAL_POLL_MS = 400L

        @Volatile private var instance: CineVaultNearbyRuntime? = null
        fun get(context: Context): CineVaultNearbyRuntime =
            instance ?: synchronized(this) {
                instance ?: CineVaultNearbyRuntime(context.applicationContext).also { instance = it }
            }
    }
}

internal fun shareSelectionForFolders(folderIds: Set<String>) =
    ShareLibrarySelection(SharedLibraryScope.SELECTED_FOLDERS, folderIds)

fun createNearbyPairRequest(
    localDeviceId: String,
    localDeviceName: String,
    qr: CineVaultQrPayload?,
): NearbyPairingRequest? {
    val nonce = qr?.nonce ?: ByteArray(18).also(SecureRandom()::nextBytes)
        .joinToString("") { "%02x".format(it) }
    return NearbyPairingRequest(localDeviceId, localDeviceName, nonce)
}
