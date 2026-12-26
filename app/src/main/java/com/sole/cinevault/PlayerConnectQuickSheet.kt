package com.sole.cinevault

import androidx.compose.animation.core.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.casting.CastSessionRuntime
import com.sole.cinevault.casting.CastLibraryScope
import com.sole.cinevault.casting.CastSessionOwner
import com.sole.cinevault.casting.prepareCastStartRequest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.sole.cinevault.network.CineVaultConnectState
import com.sole.cinevault.network.CineVaultNearbyRuntime
import com.sole.cinevault.network.DiscoveredNetworkDevice
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

private val ConnectCyan = Color(0xFF39D9FF)
private val ConnectViolet = Color(0xFF9C7CFF)
private val ConnectGreen = Color(0xFF5BE39D)

/** Shared on/off for the Connect window: the pill toggles it, the close coordinator closes it. */
internal object PlayerConnectUi {
    var visible by mutableStateOf(false)
}

internal data class CastPlayerSnapshot(val path: String, val positionMs: Long, val playWhenReady: Boolean)

@Composable
internal fun BoxScope.PlayerConnectWindow(
    hostPlayer: androidx.media3.common.Player,
    isLandscape: Boolean,
    railBottomInset: Dp,
    keepControlsVisible: () -> Unit,
    currentPlayback: (() -> CastPlayerSnapshot)? = null,
    onCastConfirmed: (String) -> Unit = {},
    sessionOwner: CastSessionOwner,
    compatibility: com.sole.cinevault.casting.ReceiverCompatibility?,
    dlnaMuted: Boolean?,
    onDlnaMute: (Boolean) -> Unit,
    onStartDlna: ((com.sole.cinevault.network.DiscoveredDlnaRenderer) -> Unit)? = null,
    dlnaPhase: com.sole.cinevault.network.DlnaSessionOwner.Phase = com.sole.cinevault.network.DlnaSessionOwner.Phase.IDLE,
    dlnaReceiverStatus: com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus = com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.UNKNOWN,
    onStopDlna: () -> Unit = {},
    onReturnToLocal: (String, CastSessionOwner.ReceiverState) -> Unit = { _, _ -> },
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val runtime = remember(context) { CineVaultNearbyRuntime.get(context) }
    val state by runtime.connectState.collectAsState()
    val castRuntime = remember { CastSessionRuntime() }
    val castState by castRuntime.state.collectAsState()
    DisposableEffect(castRuntime, context) {
        castRuntime.start(context)
        onDispose { castRuntime.stop() }
    }
    val owner = sessionOwner
    val ownerPhase by owner.state.collectAsState()
    val activeMediaId by owner.activeMediaId.collectAsState()
    var switchingMovie by remember(owner) { mutableStateOf(false) }
    val activationScope = rememberCoroutineScope()
    val dlnaBusy by rememberUpdatedState(dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING ||
        dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING)
    val eligible = compatibility?.eligible == true && !com.sole.cinevault.profiles.ParentalPolicy.isKids
    val hostPlayback by rememberUpdatedState(currentPlayback)
    val latestPlayback by rememberUpdatedState(currentPlayback.takeIf { eligible })
    val latestConfirmation by rememberUpdatedState(onCastConfirmed)
    val latestReturn by rememberUpdatedState(onReturnToLocal)
    var handedOverPath by remember(owner) { mutableStateOf<String?>(null) }
    var pendingHandoverPath by remember(owner) { mutableStateOf<String?>(null) }
    LaunchedEffect(ownerPhase, pendingHandoverPath) {
        val path = pendingHandoverPath ?: return@LaunchedEffect
        when (ownerPhase) {
            CastSessionOwner.Phase.PLAYING, CastSessionOwner.Phase.PAUSED -> {
                pendingHandoverPath = null
                if (hostPlayback?.invoke()?.path == path) { handedOverPath = path; latestConfirmation(path) }
                else owner.stop()
            }
            CastSessionOwner.Phase.FAILED, CastSessionOwner.Phase.DISCONNECTED -> pendingHandoverPath = null
            else -> Unit
        }
    }
    var preparing by remember { mutableStateOf(false) }
    var activationError by remember { mutableStateOf<String?>(null) }
    val visible = PlayerConnectUi.visible
    val television = remember(context) {
        com.sole.cinevault.tvmode.TelevisionModeDetector.isRunningOnTelevision(context)
    }
    BackHandler(enabled = visible) { PlayerConnectUi.visible = false }
    LaunchedEffect(visible) {
        while (visible) {
            keepControlsVisible()
            kotlinx.coroutines.delay(1500)
        }
    }
    LaunchedEffect(ownerPhase) {
        if (ownerPhase in setOf(CastSessionOwner.Phase.IDLE, CastSessionOwner.Phase.FAILED, CastSessionOwner.Phase.DISCONNECTED)) switchingMovie = false
    }
    LumenWindow(
        visible = visible,
        accent = LumenSky,
        title = "Quick Connect",
        icon = Icons.Rounded.CastConnected,
        size = LumenSize.M,
        isLandscape = isLandscape,
        bottomInset = railBottomInset,
    ) {
        if (television) {
            val closeFocus = remember { FocusRequester() }
            QuickAction("Close Connect", Icons.Rounded.Close, ConnectCyan,
                modifier = Modifier.focusRequester(closeFocus), onClick = { PlayerConnectUi.visible = false })
            LaunchedEffect(visible) {
                if (visible) {
                    withFrameNanos { }
                    runCatching { closeFocus.requestFocus() }
                }
            }
        }
        Text(state.statusLabel, color = statusAccent(state), fontSize = LumenType.caption, fontWeight = FontWeight.Bold)
        if (activeMediaId == null && !dlnaBusy) {
            compatibility?.let { Text(it.message, color = TextMuted, fontSize = 11.sp) }
            if (visible && compatibility?.eligible == true && !preparing && currentPlayback != null &&
                ownerPhase in setOf(CastSessionOwner.Phase.IDLE, CastSessionOwner.Phase.DISCONNECTED, CastSessionOwner.Phase.FAILED)) {
                val path = currentPlayback().path
                key(path, hostPlayer) { BrowserPanel(hostPlayer, path, runtime) }
            }
            Text("Use the same trusted Wi-Fi or hotspot. Cast discovery may need internet. For compatible Samsung TVs try DLNA.", color = TextMuted, fontSize = 11.sp)
        } else {
            Text("TV decoding · Local Picture Enhancement, Audio FX and subtitle overlays stay on this device.", color = TextMuted, fontSize = 11.sp)
            if (dlnaBusy && dlnaMuted != null) {
                TextButton(onClick = { onDlnaMute(!dlnaMuted) }) { Text(if (dlnaMuted) "Unmute TV" else "Mute TV") }
            }
        }
        if (visible && state.sharing.running) {
            state.sharing.pending?.let { request ->
                val code = com.sole.cinevault.network.formatMatchCode(com.sole.cinevault.network.pairingCode(request.inviteNonce))
                Text("Approve ${request.remoteDeviceName} only if the code matches · $code", color = TextBright)
                Row {
                    TextButton(onClick = { runtime.approve(state.sharing) }) { Text("Approve") }
                    TextButton(onClick = { runtime.deny(state.sharing) }) { Text("Deny") }
                }
            }
            TextButton(onClick = { runtime.stopSharing() }) { Text("Stop Nearby sharing") }
        } else if (visible && currentPlayback != null && activeMediaId == null && !dlnaBusy &&
            !com.sole.cinevault.profiles.ParentalPolicy.isKids) {
            var sharing by remember { mutableStateOf(false) }
            var shareNote by remember { mutableStateOf<String?>(null) }
            TextButton(enabled = !sharing, onClick = {
                val path = currentPlayback().path
                sharing = true
                hostPlayer.pause()
                activationScope.launch {
                    try {
                        val id = com.sole.cinevault.casting.castFileId(java.io.File(path).absolutePath)
                        runtime.startSharing(com.sole.cinevault.network.ShareLibrarySelection(
                            com.sole.cinevault.network.SharedLibraryScope.SELECTED_MOVIES, movieIds = setOf(id)))
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        shareNote = "Could not share. Choose an eligible local library movie and check Wi-Fi."
                    } finally {
                        sharing = false
                    }
                }
            }) { Text("Pause and share this movie with CineVault") }
            shareNote?.let { Text(it, color = TextMuted) }
        }
        ConnectContent(runtime, state, castState, currentPlayback.takeIf { eligible && !dlnaBusy }, ownerPhase, preparing, activationError, owner, activeMediaId, switchingMovie,
            onSwitchMovie = { movie ->
                if (!switchingMovie) {
                    switchingMovie = true
                    activationError = null
                    owner.switchMovie(movie.id) { success ->
                        switchingMovie = false
                        if (success) handedOverPath = movie.file.absolutePath
                        else activationError = "Unable to switch movie on television."
                    }
                }
            },
            onStartCast = { selectedScope, movies, folders ->
                val session = castRuntime.connectedSession()
                val snapshot = latestPlayback?.invoke()
                if (!dlnaBusy && !preparing && session != null && snapshot != null) {
                    preparing = true
                    activationError = null
                    val profileRevision = com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision
                    activationScope.launch {
                        try {
                            val receiver = session.castDevice?.inetAddress ?: error("Receiver address unavailable")
                            val catalogue = runtime.availableCastMedia()
                            val privacy = runtime.castPrivacyPredicate(profileRevision)
                            val request = withContext(Dispatchers.IO) {
                                prepareCastStartRequest(catalogue, snapshot.path, snapshot.positionMs,
                                    snapshot.playWhenReady, selectedScope, movies, folders)
                            }
                            if (request == null) {
                                activationError = "Current movie is unavailable or outside the selected scope."
                            } else if (profileRevision != com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision || dlnaBusy || castRuntime.connectedSession() !== session || latestPlayback?.invoke()?.path != snapshot.path) {
                                activationError = "Movie or receiver changed. Try again."
                            } else {
                                val latest = latestPlayback?.invoke() ?: error("Playback unavailable")
                                pendingHandoverPath = latest.path
                                owner.start(session, receiver, request.plan.media, request.plan.selection,
                                    request.mediaId, latest.positionMs, latest.playWhenReady, privacy)
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            pendingHandoverPath = null
                            activationError = "Unable to prepare Cast playback."
                        } finally { preparing = false }
                    }
                }
            }, onStartDlna = if (!eligible || preparing || ownerPhase !in setOf(CastSessionOwner.Phase.IDLE, CastSessionOwner.Phase.DISCONNECTED, CastSessionOwner.Phase.FAILED)) null else onStartDlna, dlnaPhase = dlnaPhase, dlnaReceiverStatus = dlnaReceiverStatus, onStopDlna = onStopDlna, onStopCast = {
                pendingHandoverPath = null
                val path = owner.activeMovie.value?.path ?: handedOverPath
                if (path != null && ownerPhase in setOf(CastSessionOwner.Phase.PLAYING, CastSessionOwner.Phase.PAUSED)) {
                    val revision = com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision
                    val localPath = hostPlayback?.invoke()?.path
                    owner.returnToLocal { snapshot ->
                        if (snapshot != null && revision == com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision &&
                            localPath != null && hostPlayback?.invoke()?.path == localPath) {
                            handedOverPath = null
                            latestReturn(path, snapshot)
                        } else activationError = "TV stop not confirmed. Try again or disconnect the receiver."
                    }
                } else owner.stop()
            })
    }
}

@Composable
private fun ConnectContent(runtime: CineVaultNearbyRuntime, state: CineVaultConnectState, castState: CastSessionRuntime.State, currentPlayback: (() -> CastPlayerSnapshot)?, ownerPhase: CastSessionOwner.Phase, preparing: Boolean, activationError: String?, owner: CastSessionOwner, activeMediaId: String?, switchingMovie: Boolean, onSwitchMovie: (com.sole.cinevault.network.CineVaultDirectMedia) -> Unit, onStartCast: (CastLibraryScope, Set<String>, Set<String>) -> Unit, onStopCast: () -> Unit, onStartDlna: ((com.sole.cinevault.network.DiscoveredDlnaRenderer) -> Unit)?, dlnaPhase: com.sole.cinevault.network.DlnaSessionOwner.Phase, dlnaReceiverStatus: com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus, onStopDlna: () -> Unit) {
        Spacer(Modifier.height(16.dp))
        ProviderStrip(
            title = "CineVault",
            subtitle = "Nearby library • direct stream",
            icon = Icons.Rounded.Devices,
            accent = ConnectViolet,
            active = state.isConnected || state.isProviding,
        )
        ProviderStrip(
            title = "Cast",
            subtitle = "Chromecast / Google TV",
            icon = Icons.Rounded.Cast,
            accent = ConnectCyan,
            active = castState.phase == CastSessionRuntime.Phase.CONNECTED,
            note = when (castState.phase) {
                CastSessionRuntime.Phase.UNAVAILABLE -> "Cast unavailable · use Network → Find Devices for CineVault"
                CastSessionRuntime.Phase.DISCONNECTED -> "Not connected"
                CastSessionRuntime.Phase.CONNECTING -> "Connecting…"
                CastSessionRuntime.Phase.CONNECTED -> castState.deviceName
                CastSessionRuntime.Phase.SUSPENDED -> "Connection suspended"
                CastSessionRuntime.Phase.DISCONNECTING -> "Disconnecting…"
                CastSessionRuntime.Phase.FAILED -> "Connection failed"
            },
        )
        if (castState.phase != CastSessionRuntime.Phase.UNAVAILABLE) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        castState.deviceName ?: "Select a television",
                        color = TextBright,
                        fontSize = 12.sp,
                    )
                    Text("Chromecast • Google TV", color = TextMuted, fontSize = 11.sp)
                }
                CastRouteControl()
            }
        }
        if (castState.phase == CastSessionRuntime.Phase.CONNECTED) {
            if (ownerPhase in setOf(CastSessionOwner.Phase.PLAYING, CastSessionOwner.Phase.PAUSED) || switchingMovie) {
                CastReceiverControls(owner)
                CastSharedMovieBrowser(owner, activeMediaId, switchingMovie, onSwitchMovie)
                activationError?.let { Text(it, color = AmberCore, fontSize = 11.sp) }
                OutlinedButton(onClick = onStopCast, enabled = !switchingMovie) { Text("Return to device") }
                Text("Return to device restores the confirmed television movie.", color = TextMuted, fontSize = 11.sp)
            } else {
                CastScopePreview(castState.deviceName, runtime, currentPlayback, ownerPhase, preparing, activationError, onStartCast, onStopCast)
            }
        }
        DlnaRendererPicker(onStartDlna, dlnaPhase, dlnaReceiverStatus, onStopDlna)
        ProviderStrip(
            title = "Media Servers",
            subtitle = "Jellyfin • Emby • DLNA",
            icon = Icons.Rounded.Dns,
            accent = AmberCore,
            active = false,
            note = "Available from Network",
        )

        Spacer(Modifier.height(12.dp))
        if (state.remoteConnection != null) {
            ConnectedPeerCard(
                state.remoteConnection.device,
                onDisconnect = runtime::disconnectPeer,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction(
                    label = if (state.isBusy) "Finding…" else "Find CineVaults",
                    icon = Icons.Rounded.Radar,
                    accent = ConnectCyan,
                    enabled = !state.isBusy,
                    onClick = runtime::findCineVaultPeers,
                )
            }

            if (state.discoveredPeers.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("NEARBY", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                state.discoveredPeers.forEach { peer ->
                    NearbyPeer(
                        peer = peer,
                        connecting = state.connectingPeer?.id == peer.id,
                        onClick = { runtime.connectToPeer(peer) },
                    )
                    Spacer(Modifier.height(7.dp))
                }
            } else {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Tap Find CineVaults. Devices sharing on the same local network will appear here.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }

        if (state.isProviding) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Your library is also visible nearby — sharing stays active while you connect.",
                color = ConnectViolet,
                fontSize = 11.sp,
            )
        }
}

@Composable
private fun ProviderStrip(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    active: Boolean,
    note: String? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(accent.copy(alpha = if (active) 0.12f else 0.055f), LumenCardShape)
            .border(1.dp, accent.copy(alpha = if (active) 0.42f else 0.16f), LumenCardShape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(11.dp))
        // The note sits under the subtitle rather than beside the title: side by side it took
        // the title's width in a narrow sheet and "Media Servers" wrapped onto three lines (b8).
        Column(Modifier.weight(1f)) {
            Text(title, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(subtitle, color = TextMuted, fontSize = 11.sp)
            if (!active && note != null) Text(note, color = TextMuted, fontSize = 10.sp)
        }
        if (active) Text("ACTIVE", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

/** Keep native clickable semantics and add a visible keyboard/D-pad focus outline. */
@Composable
private fun Modifier.connectFocusableClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    return this
        .then(if (focused) Modifier.border(2.dp, Color.White, LumenCardShape) else Modifier)
        .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current,
            enabled = enabled, onClick = onClick)
}

@Composable
private fun NearbyPeer(
    peer: DiscoveredNetworkDevice,
    connecting: Boolean,
    onClick: () -> Unit,
) {
    val pulse by rememberInfiniteTransition(label = "peerPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "peerAlpha",
    )
    Row(
        Modifier.fillMaxWidth()
            .background(ConnectViolet.copy(alpha = 0.07f), LumenCardShape)
            .border(
                1.dp,
                ConnectViolet.copy(alpha = if (connecting) pulse else 0.20f),
                LumenCardShape,
            )
            .connectFocusableClick(enabled = !connecting, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PhoneAndroid, null, tint = ConnectViolet)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(peer.displayName, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (connecting) "Waiting for approval…" else "Tap to connect",
                color = if (connecting) ConnectCyan else TextMuted,
                fontSize = 11.sp,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = ConnectViolet)
    }
}

@Composable
private fun ConnectedPeerCard(
    peer: DiscoveredNetworkDevice,
    onDisconnect: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .background(ConnectGreen.copy(alpha = 0.09f), LumenCardShape)
            .border(1.dp, ConnectGreen.copy(alpha = 0.36f), LumenCardShape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Link, null, tint = ConnectGreen)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(peer.displayName, color = TextBright, fontWeight = FontWeight.SemiBold)
                Text("CineVault connection active", color = ConnectGreen, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        QuickAction("Disconnect", Icons.Rounded.LinkOff, ConnectGreen, onClick = onDisconnect)
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier.background(accent.copy(alpha = 0.10f), LumenCardShape)
            .border(1.dp, accent.copy(alpha = 0.40f), LumenCardShape)
            .connectFocusableClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = TextBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CastSharedMovieBrowser(
    owner: CastSessionOwner,
    activeMediaId: String?,
    switching: Boolean,
    onSwitch: (com.sole.cinevault.network.CineVaultDirectMedia) -> Unit,
) {
    var query by remember(owner) { mutableStateOf("") }
    var refresh by remember(owner) { mutableIntStateOf(0) }
    val movies by produceState<List<com.sole.cinevault.network.CineVaultDirectMedia>?>(null, owner, activeMediaId, refresh) {
        while (true) {
            value = try { owner.availableMovies() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { emptyList() }
            kotlinx.coroutines.delay(3000L)
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)
        .background(ConnectCyan.copy(alpha = 0.055f), LumenCardShape)
        .border(1.dp, ConnectCyan.copy(alpha = 0.20f), LumenCardShape).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SHARED MOVIES", color = ConnectCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { refresh++ }) { Text("Refresh") }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text("Search shared movies") }, modifier = Modifier.fillMaxWidth())
        val filtered = movies.orEmpty().filter { it.title.contains(query, ignoreCase = true) }
        Text(if (switching) "Switching movie…" else if (movies == null) "Loading shared movies…" else "${filtered.size} of ${movies.orEmpty().size} movies", color = TextMuted, fontSize = 11.sp)
        if (movies != null && filtered.isEmpty()) Text("No matching shared movies", color = TextMuted, fontSize = 11.sp)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
            items(filtered.size, key = { filtered[it].id }) { index ->
                val movie = filtered[index]
                val active = movie.id == activeMediaId
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .connectFocusableClick(enabled = !switching && !active) { onSwitch(movie) }
                    .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Cast, null, tint = if (active) ConnectGreen else ConnectCyan)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(movie.title, color = TextBright, fontSize = 13.sp)
                        Text(if (active) "Current on TV" else "Tap to play on TV", color = if (active) ConnectGreen else TextMuted, fontSize = 11.sp)
                    }
                    if (!active) Icon(Icons.Rounded.PlayArrow, "Play on TV", tint = ConnectCyan)
                }
            }
        }
    }
}

private fun statusAccent(state: CineVaultConnectState): Color = when {
    state.isConnected -> ConnectGreen
    state.isBusy -> ConnectCyan
    state.isProviding -> ConnectViolet
    else -> AmberCore
}

/** Scope draft only; no grant is issued until the playback controller is wired. */
@Composable
private fun CastScopePreview(
    deviceName: String?,
    runtime: CineVaultNearbyRuntime,
    currentPlayback: (() -> CastPlayerSnapshot)?,
    ownerPhase: CastSessionOwner.Phase,
    preparing: Boolean,
    activationError: String?,
    onStartCast: (CastLibraryScope, Set<String>, Set<String>) -> Unit,
    onStopCast: () -> Unit,
) {
    var scope by remember(deviceName) { mutableStateOf(CastLibraryScope.CURRENT_MOVIE) }
    var movies by remember(deviceName) { mutableStateOf(emptySet<String>()) }
    var folders by remember(deviceName) { mutableStateOf(emptySet<String>()) }
    var query by remember(deviceName, scope) { mutableStateOf("") }
    var failed by remember(deviceName) { mutableStateOf(false) }
    val catalogue by produceState<List<com.sole.cinevault.network.CineVaultDirectMedia>?>(null, runtime, deviceName) {
        try { value = runtime.availableCastMedia() }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true; value = emptyList() }
    }
    Column(
        Modifier.fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(ConnectCyan.copy(alpha = 0.055f), LumenCardShape)
            .border(1.dp, ConnectCyan.copy(alpha = 0.20f), LumenCardShape)
            .padding(12.dp),
    ) {
        val current = currentPlayback?.invoke()
        if (current != null) {
            val eligible = catalogue.orEmpty().any { it.file.absolutePath == java.io.File(current.path).absolutePath }
            Text(if (catalogue == null) "Checking current movie…" else if (eligible) "Current movie available for Cast" else "Current movie unavailable for local Cast", color = TextMuted, fontSize = 11.sp)
        }
        Text("CAST SHARING SCOPE", color = ConnectCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        CastLibraryScope.entries.forEach { option ->
            val (label, detail) = when (option) {
                CastLibraryScope.CURRENT_MOVIE -> "Current movie" to "Only the current video"
                CastLibraryScope.SELECTED_MOVIES -> "Selected movies" to "Choose individual videos"
                CastLibraryScope.SELECTED_FOLDERS -> "Selected folders" to "Choose complete folders"
                CastLibraryScope.ENTIRE_LIBRARY -> "Entire library" to "All eligible local videos"
            }
            Row(
                Modifier.fillMaxWidth()
                    .connectFocusableClick { scope = option }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = scope == option,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(selectedColor = ConnectCyan, unselectedColor = TextMuted),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, color = TextBright, fontSize = 13.sp)
                    Text(detail, color = TextMuted, fontSize = 11.sp)
                }
            }
        }
        if (scope == CastLibraryScope.SELECTED_MOVIES || scope == CastLibraryScope.SELECTED_FOLDERS) {
            val byMovie = scope == CastLibraryScope.SELECTED_MOVIES
            val options = if (byMovie) catalogue.orEmpty().map { it.id to it.title }
                else catalogue.orEmpty().mapNotNull { item ->
                    item.folderId?.takeIf { it.isNotBlank() }?.let { it to java.io.File(it).name.ifBlank { it } }
                }
            val unique = options.distinctBy { it.first }.sortedBy { it.second.lowercase() }
            val selected = if (byMovie) movies else folders
            val valid = selected.intersect(unique.map { it.first }.toSet())
            val change: (Set<String>) -> Unit = { if (byMovie) movies = it else folders = it }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text(if (byMovie) "Search movies" else "Search folders") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${valid.size} of ${unique.size} selected", color = TextBright, modifier = Modifier.weight(1f), fontSize = 11.sp)
                TextButton(onClick = { change(unique.map { it.first }.toSet()) }, enabled = unique.isNotEmpty()) { Text("Select All") }
                TextButton(onClick = { change(emptySet()) }, enabled = valid.isNotEmpty()) { Text("Clear") }
            }
            if (catalogue == null) Text("Loading library…", color = TextMuted, fontSize = 11.sp)
            else if (failed) Text("Unable to load library", color = TextMuted, fontSize = 11.sp)
            else {
                val filtered = unique.filter { it.second.contains(query, ignoreCase = true) }
                if (filtered.isEmpty()) Text("No matching items", color = TextMuted, fontSize = 11.sp)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                    items(filtered.size, key = { filtered[it].first }) { index ->
                        val (id, title) = filtered[index]
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).connectFocusableClick {
                            change(if (id in valid) valid - id else valid + id)
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = id in valid, onCheckedChange = null)
                            Text(title, color = TextBright, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Text("Vault and Secret videos are excluded.", color = ConnectGreen, fontSize = 11.sp)
        val idle = ownerPhase in setOf(CastSessionOwner.Phase.IDLE, CastSessionOwner.Phase.FAILED, CastSessionOwner.Phase.DISCONNECTED)
        Text("Only this receiver can request eligible files over local HTTP. Access expires after four hours or when sharing ends. Browse the selection here on your phone.", color = TextMuted, fontSize = 11.sp)
        Text(if (preparing) "Preparing library…" else ownerPhase.name, color = TextMuted, fontSize = 11.sp)
        activationError?.let { Text(it, color = AmberCore, fontSize = 11.sp) }
        if (idle) {
            Button(onClick = { onStartCast(scope, movies, folders) },
                enabled = !preparing && catalogue != null && current != null) { Text("Cast current movie") }
        } else {
            OutlinedButton(onClick = onStopCast) { Text("Return to device") }
        }
    }
}


@Composable
private fun DlnaRendererPicker(onStart: ((com.sole.cinevault.network.DiscoveredDlnaRenderer) -> Unit)?, phase: com.sole.cinevault.network.DlnaSessionOwner.Phase, status: com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus, onStop: () -> Unit) {
    val busy = phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING || phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING
    if (busy) {
        ProviderStrip("DLNA televisions", "Current movie streaming", Icons.Rounded.Devices,
            AmberCore, active = phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING,
            note = if (phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING) "Preparing…" else when (status) {
                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING -> "Playing on TV"
                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PAUSED -> "Paused on TV"
                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.BUFFERING -> "TV buffering…"
                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.STOPPED -> "TV playback stopped"
                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.UNKNOWN -> "TV status unavailable"
            })
        Text("Current movie only. Seek, volume and mute depend on the TV. Select tracks on the TV if available.",
            color = TextMuted, fontSize = 11.sp)
        TextButton(onClick = onStop) { Text(if (phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING) "Cancel handover" else "Return to device") }
        return
    }
    if (phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.FAILED) Text("DLNA playback failed. Select a TV to retry.", color = AmberCore, fontSize = 11.sp)
    val discovery = remember { com.sole.cinevault.network.DlnaRendererDiscovery() }
    var scan by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf(emptyList<com.sole.cinevault.network.DiscoveredDlnaRenderer>()) }
    var selected by remember { mutableStateOf<String?>(null) }
    val visible = PlayerConnectUi.visible
    LaunchedEffect(scan, visible) {
        if (!visible) {
            scan = 0
            scanning = false
            failed = false
            devices = emptyList()
            selected = null
            return@LaunchedEffect
        }
        if (scan == 0) return@LaunchedEffect
        scanning = true
        devices = emptyList()
        selected = null
        failed = false
        try {
            val refreshed = discovery.discover().sortedWith(compareByDescending<com.sole.cinevault.network.DiscoveredDlnaRenderer> { it.transportState != null }.thenBy { it.description.friendlyName.lowercase() })
            devices = refreshed
            selected = selected?.takeIf { id -> refreshed.any { it.device.usn == id } }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            devices = emptyList()
            selected = null
            failed = true
        } finally {
            scanning = false
        }
    }
    ProviderStrip("DLNA televisions", "Compatible smart TVs", Icons.Rounded.Devices,
        AmberCore, active = false, note = if (scanning) "Scanning…" else null)
    QuickAction(if (scanning) "Finding TVs…" else if (scan > 0) "Refresh DLNA TVs" else "Find DLNA TVs", Icons.Rounded.Radar,
        AmberCore, enabled = !scanning, onClick = { scan++ })
    if (failed) Text("Unable to scan. Check the local network and retry.", color = AmberCore, fontSize = 11.sp)
    else if (scan > 0 && !scanning && devices.isEmpty()) Text("No DLNA televisions found.", color = TextMuted, fontSize = 11.sp)
    if (!scanning) devices.forEach { renderer ->
        key(renderer.device.usn) {
        val id = renderer.device.usn
        val chosen = selected == id
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(AmberCore.copy(alpha = if (chosen) 0.12f else 0.05f), LumenCardShape)
            .border(1.dp, AmberCore.copy(alpha = if (chosen) 0.7f else 0.2f), LumenCardShape)
            .connectFocusableClick { selected = id }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Devices, null, tint = AmberCore)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(renderer.description.friendlyName, color = TextBright, fontSize = 13.sp)
                val detail = listOfNotNull(renderer.description.manufacturer, renderer.description.model)
                    .filter { it.isNotBlank() }.distinct().joinToString(" • ")
                if (detail.isNotBlank()) Text(detail, color = TextMuted, fontSize = 11.sp)
                Text(if (renderer.transportState != null) "Playback status verified" else "Playback status unverified",
                    color = if (renderer.transportState != null) ConnectGreen else AmberCore, fontSize = 11.sp)
            }
            RadioButton(selected = chosen, onClick = null)
        }
    }
    }
    if (!scanning && selected != null) {
        val receiver = devices.firstOrNull { it.device.usn == selected }
        if (receiver != null) {
            Text("Selected: ${receiver.description.friendlyName}", color = AmberCore, fontSize = 12.sp)
            if (onStart != null) {
                Button(onClick = { onStart(receiver) }) { Text("Play current movie on TV") }
            } else Text("DLNA movie playback is not yet available.", color = TextMuted, fontSize = 11.sp)
            TextButton(onClick = { selected = null }) { Text("Clear selection") }
        }
    }
}

internal fun castRouteButton(context: android.content.Context): MediaRouteButton =
    MediaRouteButton(android.view.ContextThemeWrapper(context, R.style.CastRouteTheme)).apply {
        contentDescription = "Choose or disconnect Cast device"
    }

@Composable
private fun CastRouteControl() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var attempt by remember(context) { mutableIntStateOf(0) }
    val button = remember(context, attempt) {
        try {
            castRouteButton(context).also { CastButtonFactory.setUpMediaRouteButton(context, it) }
        } catch (failure: RuntimeException) {
            android.util.Log.w("CastRoute", "Selector unavailable: " + failure.javaClass.simpleName)
            null
        }
    }
    if (button == null) {
        TextButton(onClick = { attempt++ }) { Text("Cast unavailable · Retry") }
    } else key(button) {
        AndroidView(factory = { button }, modifier = Modifier.size(48.dp))
    }
}
