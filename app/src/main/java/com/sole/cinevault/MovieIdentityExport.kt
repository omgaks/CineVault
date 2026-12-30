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
        item.type !in setOf("movie", "tv") || isRestrictedFolderItem(item) || ParentalPolicy.isKids) return
    val id = item.tmdbId?.takeIf { it in 1..999999999 } ?: return
    val tv = item.type == "tv"
    val info = if (tv) extractEpisodeInfo(item.video.name) else null
    val title = item.subtitle.substringAfter("•", "").trim()
    val context = LocalContext.current
    val revision = ProfileStore.receiverProfileRevision
    val path = item.video.path
    key(path, id, revision, tv, title) {
        val scope = rememberCoroutineScope()
        var armed by remember { mutableStateOf(false) }
        var episode by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val requested = armed
            armed = false
            if (uri != null && requested) scope.launch {
                val success = withContext(Dispatchers.IO) {
                    try {
                        val current = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
                            ?: return@withContext false
                        if (current.type != item.type || current.tmdbId != id || current.subtitle != item.subtitle || isRestrictedFolderItem(current) ||
                            isSecretItem(current, loadSecretVideoPaths(context), loadSecretFolderPaths(context)) ||
                            ParentalPolicy.isKids || revision != ProfileStore.receiverProfileRevision ||
                            uri.scheme != "content") return@withContext false
                        val xml = when {
                            episode && info != null -> episodeNfo(info, title)
                            tv -> identityNfo(id).replace("movie", "tvshow")
                            else -> identityNfo(id)
                        }
                        context.contentResolver.openOutputStream(uri, "wt")?.use {
                            it.write(xml.toByteArray(Charsets.UTF_8))
                        } != null
                    } catch (_: IOException) { false }
                    catch (_: SecurityException) { false }
                    catch (_: IllegalArgumentException) { false }
                }
                message = if (success) "NFO exported" else "Cannot export this title or destination"
            }
        }
        fun export(asEpisode: Boolean) {
            episode = asEpisode
            armed = true
            try { save.launch(if (episode) "episode.nfo" else if (tv) "tvshow.nfo" else "movie.nfo") } catch (_: android.content.ActivityNotFoundException) {
                armed = false
                message = "No document picker available"
            }
        }
        TextButton(enabled = !armed, onClick = { export(false) }) {
            Text(if (tv) "Export series ID (.nfo)" else "Export movie ID (.nfo)")
        }
        if (info != null && title.length in 1..256 && title.none(Char::isISOControl)) {
            TextButton(enabled = !armed, onClick = { export(true) }) { Text("Export episode title and number (.nfo)") }
        }
        if (message.isNotEmpty()) Text(message)
    }
}
