package com.sole.cinevault

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.sole.cinevault.glasses.display.CineVaultRenderDestination
import com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination
import com.sole.cinevault.library.*
import com.sole.cinevault.profiles.*
import java.io.IOException
import kotlinx.coroutines.*

@Composable
internal fun MovieIdentityExport(item: VideoWithMetadata) {
    if (LocalCineVaultRenderDestination.current != CineVaultRenderDestination.HOST_DISPLAY ||
        item.type != "movie" || isRestrictedFolderItem(item) || ParentalPolicy.isKids) return
    val id = item.tmdbId?.takeIf { it in 1..999999999 } ?: return
    val context = LocalContext.current
    val revision = ProfileStore.receiverProfileRevision
    val path = item.video.path
    key(path, id, revision) {
        val scope = rememberCoroutineScope()
        var armed by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val requested = armed
            armed = false
            if (uri != null && requested) scope.launch {
                val success = withContext(Dispatchers.IO) {
                    try {
                        val current = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
                            ?: return@withContext false
                        if (current.tmdbId != id || isRestrictedFolderItem(current) ||
                            isSecretItem(current, loadSecretVideoPaths(context), loadSecretFolderPaths(context)) ||
                            ParentalPolicy.isKids || revision != ProfileStore.receiverProfileRevision ||
                            uri.scheme != "content") return@withContext false
                        context.contentResolver.openOutputStream(uri, "wt")?.use {
                            it.write(identityNfo(id).toByteArray(Charsets.UTF_8))
                        } != null
                    } catch (_: IOException) { false }
                    catch (_: SecurityException) { false }
                    catch (_: IllegalArgumentException) { false }
                }
                message = if (success) "Movie ID exported" else "Cannot export this title or destination"
            }
        }
        TextButton(enabled = !armed, onClick = {
            armed = true
            try { save.launch("movie.nfo") } catch (_: android.content.ActivityNotFoundException) {
                armed = false
                message = "No document picker available"
            }
        }) { Text("Export movie ID (.nfo)") }
        if (message.isNotEmpty()) Text(message)
    }
}
