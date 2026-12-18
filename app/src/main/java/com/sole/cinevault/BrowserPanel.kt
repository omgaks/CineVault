package com.sole.cinevault

import android.security.KeyChain
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.media3.common.Player
import com.sole.cinevault.casting.*
import com.sole.cinevault.network.*
import com.sole.cinevault.profiles.*
import kotlinx.coroutines.*

@Composable
internal fun BrowserPanel(player: Player, path: String, runtime: CineVaultNearbyRuntime) {
    val activity = LocalActivity.current as? androidx.activity.ComponentActivity ?: return
    if (ParentalPolicy.isKids) return
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Browser receiver · HTTPS") }
    if (!open) return
    val revision = remember { ProfileStore.receiverProfileRevision }
    val original = remember { player.currentMediaItem }
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Use a dedicated local DNS name and Android-installed server certificate trusted by both devices. Never bypass a certificate warning.") }
    var busy by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf<BrowserReceiver?>(null) }
    var request by remember { mutableStateOf<String?>(null) }
    fun owned() = revision == ProfileStore.receiverProfileRevision && !ParentalPolicy.isKids &&
        original != null && original == player.currentMediaItem && CineVaultPlayerHolder.transport?.remote != true
    fun finish() {
        val current = server
        current?.revokeFromUi()
        val last = current?.progress
        if (last != null && last.state in setOf("paused", "playing", "returned") && owned() &&
            !player.playWhenReady && last.position in 0 until player.duration) player.seekTo(last.position)
        server = null
        open = false
    }
    DisposableEffect(player) {
        val guard = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady && server != null && owned()) {
                    // A media key cannot start a second soundtrack behind the active receiver.
                    player.pause()
                    message = "Return to this device before resuming local playback."
                }
            }
        }
        player.addListener(guard)
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && server != null) finish()
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            player.removeListener(guard)
            activity.lifecycle.removeObserver(observer)
            server?.revokeFromUi()
        }
    }
    LaunchedEffect(server) {
        val session = server ?: return@LaunchedEffect
        while (owned() && session.alive && !player.playWhenReady) {
            request = session.pending
            val report = session.progress
            if (report.state == "returned") break
            if (session.active) message = "Browser · ${report.state} · ${report.position / 1000}s"
            delay(350)
        }
        finish()
    }
    Dialog(onDismissRequest = { finish() }, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        Surface {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Browser receiver", style = MaterialTheme.typography.titleLarge)
                Text(message)
                val current = server
                if (current == null) {
                    OutlinedTextField(host, { host = it.trim().lowercase().take(253) }, enabled = !busy,
                        label = { Text("Local server hostname") }, singleLine = true)
                    Button(enabled = !busy && host.isNotBlank(), onClick = {
                        busy = true
                        player.pause()
                        KeyChain.choosePrivateKeyAlias(activity, { alias ->
                            scope.launch {
                                var created: BrowserReceiver? = null
                                try {
                                    if (alias == null || !owned()) return@launch
                                    val position = player.currentPosition.coerceAtLeast(0)
                                    withContext(Dispatchers.IO) {
                                        val media = runtime.availableCastMedia().single { it.file.absolutePath == path }
                                        val live = runtime.castPrivacyPredicate(revision)
                                        check(live(media))
                                        val item = ShareableLibraryItem(media.id, path, media.folderId, media.isVaultOrSecret)
                                        val clock = { android.os.SystemClock.elapsedRealtime() }
                                        val grant = BrowserApproval(CastLibrarySelection(CastLibraryScope.CURRENT_MOVIE, media.id),
                                            { ProfileStore.receiverProfileRevision }, clock) { live(media) }
                                        val socket = openBrowserTls(activity, alias, host)
                                        try {
                                            fun asset(name: String) = activity.assets.open("receiver/$name").use { it.readBytes() }
                                            created = BrowserReceiver(socket, host, grant, item, media.file,
                                                asset("index.html"), asset("app.js"), position, clock)
                                        } finally { if (created == null) socket.close() }
                                    }
                                    if (!owned() || player.playWhenReady || !activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return@launch
                                    created?.start()
                                    server = created
                                    message = "Scan on the receiving device within 90 seconds. Keep this panel open. Closing it revokes access."
                                } catch (cancel: CancellationException) { throw cancel }
                                catch (_: Exception) {
                                    message = "Cannot open secure receiver. Check local DNS, server certificate, private key access and movie eligibility."
                                } finally {
                                    if (server !== created) created?.revokeFromUi()
                                    busy = false
                                }
                            }
                        }, arrayOf("RSA", "EC"), null, host, -1, null)
                    }) { Text("Choose server certificate") }
                } else if (!current.active) {
                    val code = request
                    if (code == null) CineVaultInviteQr(current.invitation)
                    else Button(onClick = {
                        if (owned() && !player.playWhenReady && current.approve(code)) message = "Approved · waiting for browser"
                    }) { Text("Approve matching code $code") }
                }
                TextButton(onClick = { finish() }) { Text("Revoke and return paused") }
            }
        }
    }
}
