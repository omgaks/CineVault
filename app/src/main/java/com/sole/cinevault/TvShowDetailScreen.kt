package com.sole.cinevault

import com.sole.cinevault.library.*

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sole.cinevault.ui.theme.*
import java.io.File

@Composable
fun TvShowDetailScreen(
    group: TvGroup,
    onBack: () -> Unit,
    onEpisodeClick: (VideoWithMetadata) -> Unit,
    onEpisodesChanged: (List<VideoWithMetadata>) -> Unit = {},
    onSecretChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val heroImage = group.backdropUrl ?: group.posterUrl

    // Local copy so delete/hide can update the visible list immediately;
    // onEpisodesChanged lets the caller sync its own master list too.
    var episodes by remember(group) { mutableStateOf(group.episodes) }
    var hiddenPaths by remember { mutableStateOf<Set<String>>(loadSecretVideoPaths(context)) }
    var hiddenFolders by remember { mutableStateOf<Set<String>>(loadSecretFolderPaths(context)) }
    var favoritePaths by remember { mutableStateOf(loadFavoriteVideoPaths(context)) }
    var contextSheetItem by remember { mutableStateOf<VideoWithMetadata?>(null) }

    // Persistent, retryable error banner for delete failures — reuses the
    // same ErrorBannerState/ErrorBanner defined in LocalVideoLibraryScreen.kt
    // (same package, no import needed). See that file for the reasoning on
    // why this is a banner rather than a toast.
    var activeError by remember { mutableStateOf<ErrorBannerState?>(null) }

    var expandedSeasons by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val visibleEpisodes = episodes.filter { !isSecretItem(it, hiddenPaths, hiddenFolders) }

    // Grouped by season using the same extractEpisodeInfo() parser the rest
    // of the app uses for S/E detection — falls back to season 1 for any
    // episode it can't parse (e.g. a file with no S00E00-style marker)
    // rather than dropping it. Sorted within each season by episode number,
    // not by whatever order they happened to scan in.
    data class SeasonGroup(val season: Int, val eps: List<VideoWithMetadata>)
    val seasonGroups = remember(visibleEpisodes) {
        visibleEpisodes
            .groupBy { extractEpisodeInfo(it.video.name)?.season ?: 1 }
            .toSortedMap()
            .map { (season, eps) ->
                SeasonGroup(season, eps.sortedBy { extractEpisodeInfo(it.video.name)?.episode ?: 0 })
            }
    }
    // Season 1 (or whichever is first) starts expanded so the screen isn't
    // just a wall of collapsed headers on first open; the rest start
    // collapsed. Only actually shown as grouped UI when there's more than
    // one season — a single-season show renders as a flat list exactly like
    // before, since headers would just be visual noise for it.
    LaunchedEffect(seasonGroups.map { it.season }) {
        if (expandedSeasons.isEmpty() && seasonGroups.isNotEmpty()) {
            expandedSeasons = setOf(seasonGroups.first().season)
        }
    }
    val hasMultipleSeasons = seasonGroups.size > 1

    // Episodes TMDB lists as aired that have no file here. Quiet when the catalog is unknown.
    val catalog by produceState<List<com.sole.cinevault.library.CatalogEpisode>?>(null, group.tmdbId) {
        value = group.tmdbId?.let { com.sole.cinevault.metadata.ShowCatalogRepository.load(context, it) }
    }
    val missing = remember(catalog, visibleEpisodes) {
        catalog?.let {
            com.sole.cinevault.library.missingEpisodes(
                it,
                com.sole.cinevault.library.ownedEpisodeKeys(visibleEpisodes),
                com.sole.cinevault.metadata.ShowCatalogRepository.today()
            )
        }.orEmpty()
    }
    var showMissing by remember { mutableStateOf(false) }

    fun openContextSheet(item: VideoWithMetadata) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        contextSheetItem = item
    }

    fun addFavorite(item: VideoWithMetadata) {
        val updated = favoritePaths + item.video.path; favoritePaths = updated
        saveFavoriteVideoPaths(context, updated); Toast.makeText(context, "Added to Favorites", Toast.LENGTH_SHORT).show()
    }
    fun removeFavorite(item: VideoWithMetadata) {
        val updated = favoritePaths - item.video.path; favoritePaths = updated
        saveFavoriteVideoPaths(context, updated); Toast.makeText(context, "Removed from Favorites", Toast.LENGTH_SHORT).show()
    }
    fun hideVideo(item: VideoWithMetadata) {
        val updated = hiddenPaths + item.video.path; hiddenPaths = updated
        saveSecretVideoPaths(context, updated); clearPlaybackPosition(context, item.video.path)
        onSecretChanged(); Toast.makeText(context, "Moved to Secret folder", Toast.LENGTH_SHORT).show()
    }
    fun unhideVideo(item: VideoWithMetadata) {
        val updated = hiddenPaths - item.video.path; hiddenPaths = updated
        saveSecretVideoPaths(context, updated); Toast.makeText(context, "Removed from Secret folder", Toast.LENGTH_SHORT).show()
    }
    fun hideEntireFolder(item: VideoWithMetadata) {
        val folderPath = getVideoFolderKey(item); if (folderPath.isBlank()) return
        val updatedFolders = hiddenFolders + folderPath; hiddenFolders = updatedFolders
        saveSecretFolderPaths(context, updatedFolders); clearPlaybackFolderPositions(context, folderPath)
        createNoMediaFileForFolder(folderPath); onSecretChanged()
        Toast.makeText(context, "Folder hidden in CineVault. Gallery hide is not guaranteed on all Android versions.", Toast.LENGTH_LONG).show()
    }
    fun unhideEntireFolder(item: VideoWithMetadata) {
        val folderPath = hiddenFolders.firstOrNull { item.video.path.startsWith(it) } ?: File(item.video.path).parent ?: return
        val updatedFolders = hiddenFolders - folderPath; hiddenFolders = updatedFolders
        saveSecretFolderPaths(context, updatedFolders)
        Toast.makeText(context, "Folder removed from Secret", Toast.LENGTH_SHORT).show()
    }

    // Delete — same direct MediaStore flow as the Library screen (Android 11+
    // consent request, Android 10 RecoverableSecurityException, plain delete
    // fallback). Not routed through FileManagementHelper, which turned out to
    // only ever handle the app's own subtitle files, not MediaStore-scanned videos.
    var pendingDeleteResult by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val deleteConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        pendingDeleteResult?.invoke(result.resultCode == Activity.RESULT_OK)
        pendingDeleteResult = null
    }

    fun finishDeleteSuccess(item: VideoWithMetadata) {
        clearPlaybackPosition(context, item.video.path)
        com.sole.cinevault.library.forgetDeletedVideoAsync(context, item.video.path)
        val updated = episodes.filter { it.video.path != item.video.path }
        episodes = updated
        onEpisodesChanged(updated)
        Toast.makeText(context, "File deleted", Toast.LENGTH_SHORT).show()
    }

    fun findMediaStoreUri(path: String): Uri? {
        val projection = arrayOf(MediaStore.Video.Media._ID)
        return try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection,
                "${MediaStore.Video.Media.DATA} = ?", arrayOf(path), null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID))
                    ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                } else null
            }
        } catch (_: Exception) { null }
    }

    fun deleteVideoFile(item: VideoWithMetadata) {
        if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return
        val path = item.video.path
        AlertDialog.Builder(context)
            .setTitle("Delete File")
            .setMessage("Delete \"${item.title}\"?\n\nThis cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                // FIX: same gap as LocalVideoLibraryScreen.kt's identical
                // duplicate of this function — File(item.video.path) and a
                // MediaStore DATA-column lookup only make sense for a real
                // local filesystem path, silently failing for content://
                // (restricted-folder) and smb:// (network share) items.
                if (path.startsWith("smb://", ignoreCase = true)) {
                    Toast.makeText(context, "Can't delete files on a network share from CineVault — delete it from the source device instead", Toast.LENGTH_LONG).show()
                } else if (path.startsWith("content://")) {
                    try {
                        val deleted = androidx.documentfile.provider.DocumentFile.fromSingleUri(context, Uri.parse(path))?.delete() == true
                        if (deleted) finishDeleteSuccess(item)
                        else activeError = ErrorBannerState("Could not delete \"${item.title}\"") { deleteVideoFile(item) }
                    } catch (e: Exception) {
                        activeError = ErrorBannerState("Delete failed: ${e.message}") { deleteVideoFile(item) }
                    }
                } else {
                val f = File(item.video.path)
                val mediaUri = findMediaStoreUri(item.video.path)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mediaUri != null) {
                    try {
                        pendingDeleteResult = { granted ->
                            if (granted) finishDeleteSuccess(item)
                            else Toast.makeText(context, "Delete cancelled", Toast.LENGTH_SHORT).show()
                        }
                        val pi = MediaStore.createDeleteRequest(context.contentResolver, listOf(mediaUri))
                        deleteConsentLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } catch (e: Exception) {
                        pendingDeleteResult = null
                        activeError = ErrorBannerState("Delete failed: ${e.message}") { deleteVideoFile(item) }
                    }
                } else {
                    try {
                        val deletedRows = if (mediaUri != null) context.contentResolver.delete(mediaUri, null, null) else 0
                        when {
                            deletedRows > 0 -> finishDeleteSuccess(item)
                            f.exists() && f.delete() -> finishDeleteSuccess(item)
                            else -> activeError = ErrorBannerState("Could not delete \"${item.title}\"") { deleteVideoFile(item) }
                        }
                    } catch (e: SecurityException) {
                        val recoverable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) e as? android.app.RecoverableSecurityException else null
                        if (recoverable != null) {
                            pendingDeleteResult = { granted ->
                                if (granted) finishDeleteSuccess(item)
                                else Toast.makeText(context, "Delete cancelled", Toast.LENGTH_SHORT).show()
                            }
                            deleteConsentLauncher.launch(IntentSenderRequest.Builder(recoverable.userAction.actionIntent.intentSender).build())
                        } else {
                            activeError = ErrorBannerState("Delete failed: ${e.message}") { deleteVideoFile(item) }
                        }
                    } catch (e: Exception) {
                        activeError = ErrorBannerState("Delete failed: ${e.message}") { deleteVideoFile(item) }
                    }
                }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    Box(modifier = Modifier.fillMaxSize().background(SpaceBlack)) {

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // ── Hero backdrop ─────────────────────────────────────────────
            item {
                Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
                    if (!heroImage.isNullOrBlank()) {
                        AsyncImage(
                            model = heroImage,
                            contentDescription = group.showName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF161616)))
                    }

                    // Gradient overlay
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.60f),
                                    SpaceBlack
                                )
                            )
                        )
                    )

                    // Show title + episode count at bottom
                    Column(
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 22.dp, bottom = 20.dp)
                    ) {
                        Text(text = group.showName, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (missing.isNotEmpty()) "${visibleEpisodes.size} Episodes · ${missing.size} not downloaded" else "${visibleEpisodes.size} Episodes",
                            color = Color(0xFFAAAAAA), fontSize = 14.sp
                        )
                    }
                }
            }

            // ── Episode stills horizontal row ─────────────────────────────
            item {
                Column(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
                    Text(
                        text = "Episodes",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 22.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(visibleEpisodes) { index, episode ->
                            EpisodeStillCard(
                                episode = episode,
                                episodeNumber = index + 1,
                                context = context,
                                onClick = { onEpisodeClick(episode) },
                                onLongPress = { openContextSheet(episode) }
                            )
                        }
                    }
                }
            }

            // ── Full episode list — grouped by season when there's more
            // than one, same collapsible-header pattern already used for
            // Library's Folders tab, so it's a familiar interaction rather
            // than a new UI language. Single-season shows render exactly
            // as before (flat list, no headers).
            item {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "All Episodes",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (hasMultipleSeasons) {
                seasonGroups.forEach { group ->
                    val isExpanded = expandedSeasons.contains(group.season)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .clickable {
                                    expandedSeasons = if (isExpanded) expandedSeasons - group.season else expandedSeasons + group.season
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Season ${group.season}",
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${group.eps.size} episode${if (group.eps.size != 1) "s" else ""}",
                                color = Color(0xFFAAAAAA), fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (isExpanded) {
                        itemsIndexed(group.eps) { index, episode ->
                            EpisodeListRow(
                                episode = episode,
                                episodeNumber = index + 1,
                                context = context,
                                onClick = { onEpisodeClick(episode) },
                                onLongPress = { openContextSheet(episode) }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            } else {
                itemsIndexed(visibleEpisodes) { index, episode ->
                    EpisodeListRow(
                        episode = episode,
                        episodeNumber = index + 1,
                        context = context,
                        onClick = { onEpisodeClick(episode) },
                        onLongPress = { openContextSheet(episode) }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }

            if (missing.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { showMissing = !showMissing }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Not downloaded",
                            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(text = "${missing.size} missing", color = Color(0xFFAAAAAA), fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = if (showMissing) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (showMissing) {
                    items(missing.size) { i ->
                        val ep = missing[i]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "S${ep.season.toString().padStart(2, '0')}E${ep.number.toString().padStart(2, '0')}",
                                color = Color(0xFF8A8A8A), fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = ep.name.ifBlank { "Episode ${ep.number}" },
                                color = Color(0xFF8A8A8A), fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(100.dp)) }
        }

        // ── Back button ───────────────────────────────────────────────────
        Box(
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
                .size(42.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
        }

        // ── Persistent error banner — same slide-down-from-top treatment
        // as the Library screen's banner, positioned below the back button.
        AnimatedVisibility(
            visible = activeError != null,
            enter = slideInVertically(initialOffsetY = { -it }, animationSpec = tween(280, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
            exit = slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(200)) + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 68.dp, start = 16.dp, end = 16.dp)
        ) {
            activeError?.let { err -> ErrorBanner(state = err, onDismiss = { activeError = null }) }
        }

        // ── Long-press context sheet — same pattern as the Library screen ──
        AnimatedVisibility(visible = contextSheetItem != null, enter = fadeIn(animationSpec = tween(160)), exit = fadeOut(animationSpec = tween(180))) {
            val selectedItem = contextSheetItem
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { contextSheetItem = null },
                contentAlignment = Alignment.Center
            ) {
                if (selectedItem != null) {
                    val isFavorite = favoritePaths.contains(selectedItem.video.path)
                    val isHidden = isSecretItem(selectedItem, hiddenPaths, hiddenFolders)
                    val isInSecretFolder = videoIsInsideSecretFolder(selectedItem, hiddenFolders)

                    // Sheet slides up + fades in on top of the scrim's plain
                    // fade — same "bottom sheet arriving" language used on
                    // the Library screen's context sheet.
                    AnimatedVisibility(
                        visible = contextSheetItem != null,
                        enter = slideInVertically(initialOffsetY = { it / 3 }, animationSpec = tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
                        exit = slideOutVertically(targetOffsetY = { it / 3 }, animationSpec = tween(180)) + fadeOut(tween(140))
                    ) {
                    Column(
                        modifier = Modifier
                            .width(300.dp)
                            .glassPanel(cornerRadius = 24.dp, fill = SpaceMid.copy(alpha = 0.98f))
                            .clickable(enabled = false) { }
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(82.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SpaceDeep)
                            ) {
                                val thumb = selectedItem.episodeStill ?: selectedItem.posterUrl
                                if (!thumb.isNullOrBlank()) {
                                    AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = selectedItem.title, color = TextBright, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (selectedItem.subtitle.isNotBlank()) {
                                    Text(text = selectedItem.subtitle, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = GlassBorderBottom)
                        Spacer(modifier = Modifier.height(8.dp))

                        SheetActionRow(icon = Icons.Filled.PlayArrow, label = "Play", tint = AmberCore) {
                            contextSheetItem = null; onEpisodeClick(selectedItem)
                        }
                        SheetActionRow(
                            icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                            tint = if (isFavorite) AmberCore else TextBright
                        ) {
                            if (isFavorite) removeFavorite(selectedItem) else addFavorite(selectedItem)
                            contextSheetItem = null
                        }
                        SheetActionRow(
                            icon = if (isHidden) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            label = if (isHidden) "Remove from Secret" else "Move to Secret",
                            tint = TextBright
                        ) {
                            if (isHidden) unhideVideo(selectedItem) else hideVideo(selectedItem)
                            contextSheetItem = null
                        }
                        SheetActionRow(
                            icon = Icons.Filled.Folder,
                            label = if (isInSecretFolder) "Unlock Folder" else "Hide Entire Folder",
                            tint = TextBright
                        ) {
                            if (isInSecretFolder) unhideEntireFolder(selectedItem) else hideEntireFolder(selectedItem)
                            contextSheetItem = null
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = GlassBorderBottom)
                        Spacer(modifier = Modifier.height(4.dp))

                        SheetActionRow(icon = Icons.Rounded.Delete, label = "Delete File", tint = Color(0xFFFF5252)) {
                            contextSheetItem = null
                            deleteVideoFile(selectedItem)
                        }
                    }
                    }
                }
            }
        }
    }
}
