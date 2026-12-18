package com.sole.cinevault

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.sole.cinevault.profiles.*
import com.sole.cinevault.library.isRestrictedFolderItem
import com.sole.cinevault.glasses.display.*
import kotlinx.coroutines.*

@Composable
internal fun TraktPanel(item: VideoWithMetadata? = null) {
    if (BuildConfig.TRAKT_CLIENT_ID.isBlank() || ParentalPolicy.isKids ||
        LocalCineVaultRenderDestination.current != CineVaultRenderDestination.HOST_DISPLAY ||
        (item != null && (item.type != "movie" || item.tmdbId == null || isRestrictedFolderItem(item)))) return
    val app = LocalContext.current.applicationContext
    val profile = ProfileStore.activeProfileId()
    val revision = ProfileStore.receiverProfileRevision
    key(profile, revision, item?.video?.path) {
        val account = remember { TraktSync.Account(app, profile, revision) }
        var expanded by remember { mutableStateOf(false) }
        var connected by remember { mutableStateOf(false) }
        var operation by remember { mutableStateOf("status") }
        var message by remember { mutableStateOf("") }
        val busy = operation.isNotEmpty()
        TextButton(onClick = { expanded = !expanded; if (expanded) operation = "status" }) { Text("Trakt · this profile") }
        if (expanded) {
            LaunchedEffect(operation) {
                if (operation.isEmpty()) return@LaunchedEffect
                try {
                    message = account.run(operation, item) { message = it }
                    connected = account.run("status") == "Connected"
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    message = "Connection or storage unavailable. Check Trakt before retrying."
                } finally {
                    operation = ""
                }
            }
            Column {
                Text(message)
                if (item == null) {
                    Text("Link this profile only. Choose individual movie updates from Details. No automatic uploads.")
                    if (connected && !busy) {
                        TextButton(onClick = { operation = "retry" }) { Text("Retry up to five pending progress and watchlist changes") }
                        TextButton(onClick = { operation = "discard" }) { Text("Clear retry queue") }
                    }
                    if (busy) TextButton(onClick = { operation = ""; message = "Cancelled" }) { Text("Cancel") }
                    else TextButton(onClick = { operation = if (connected) "disconnect" else "connect" }) {
                        Text(if (connected) "Disconnect and clear local Trakt data" else "Authorize with Trakt")
                    }
                } else if (connected) {
                    Text("Send this movie’s TMDB ID and the update you select. Progress can replace a remote checkpoint.")
                    TextButton(enabled = !busy, onClick = { operation = "compare" }) { Text("Compare recent Trakt records") }
                    TextButton(enabled = !busy, onClick = { operation = "restore" }) { Text("Restore missing progress only") }
                    for (change in TraktChange.entries) TextButton(enabled = !busy, onClick = { operation = change.name }) {
                        Text(when (change) {
                            TraktChange.HISTORY -> "Send completed movie"
                            TraktChange.PROGRESS -> "Send resume progress"
                            TraktChange.WATCHLIST -> "Add to Trakt watchlist"
                            TraktChange.REMOVE -> "Remove from Trakt watchlist"
                        })
                    }
                }
            }
        }
    }
}
