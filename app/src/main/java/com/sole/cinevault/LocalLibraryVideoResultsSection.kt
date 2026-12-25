package com.sole.cinevault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.tvmode.TvFocusableSlot
import com.sole.cinevault.ui.theme.*

internal fun LazyGridScope.LocalLibraryEmptyStateSection(
    selectedCategory: String,
    isScanning: Boolean,
    filteredVideos: List<VideoWithMetadata>,
    tvGroupsEmpty: Boolean,
    secretUnlocked: Boolean,
    allVideosEmpty: Boolean,
    onScan: () -> Unit,
    isTelevision: Boolean = false
) {
    val shouldShowEmptyState =
        selectedCategory != "Folders" &&
            !isScanning &&
            filteredVideos.isEmpty() &&
            tvGroupsEmpty &&
            !(selectedCategory == "Secret" && !secretUnlocked)

    if (shouldShowEmptyState) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            if (allVideosEmpty) {
                EmptyStateBlock(
                    icon = Icons.Filled.LocalMovies,
                    title = "Your library is empty",
                    subtitle = "Scan your device or add a network share to get started."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = onScan) {
                            Text(
                                text = "Scan Device Videos",
                                color = Color.Black,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(AmberGlow.copy(alpha = 0.90f))
                                    .clickable(onClick = onScan)
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            } else {
                EmptyStateBlock(
                    icon = Icons.Filled.LocalMovies,
                    title = "Nothing here yet",
                    subtitle = when (selectedCategory) {
                        "Continue Watching" -> "Videos you've started watching will show up here."
                        "Favorites" -> "Tap the heart on anything to add it here."
                        CATEGORY_3D -> "Films marked Side-by-Side or Top/Bottom appear here by themselves. For a 3D film that isn't recognised, play it and choose its layout once in the 3D Cinema panel."
                        "Search" -> "No matches. Try fewer words or clear a filter."
                        else -> "Try a different category, or rescan your library."
                    }
                )
            }
        }
    }
}

internal fun LazyGridScope.LocalLibraryVideoItemsSection(
    selectedCategory: String,
    filteredVideos: List<VideoWithMetadata>,
    viewMode: LibraryViewMode,
    onItemClick: (VideoWithMetadata) -> Unit,
    onPlayClick: (VideoWithMetadata) -> Unit,
    onItemLongPress: (VideoWithMetadata) -> Unit,
    isTelevision: Boolean = false,
    // B12-02: the 3D Cinema tile, drawn as the first tile. Null when there is nothing to open.
    leadingTile: (@androidx.compose.runtime.Composable () -> Unit)? = null,
    copyCounts: Map<String, Int> = emptyMap(),
    onManageCopies: (VideoWithMetadata) -> Unit = {},
    matchTags: Map<String, String> = emptyMap()
) {
    if ((filteredVideos.isEmpty() && leadingTile == null) || selectedCategory == "Folders") return

    item(span = { GridItemSpan(maxLineSpan) }) {
        Text(
            text = when (selectedCategory) {
                "Movies" -> "Movies"
                CATEGORY_3D -> "3D Cinema"
                "Search" -> "Results"
                "Favorites" -> "Favorites"
                "Secret" -> "Secret Folder"
                "Continue Watching" -> "Continue Watching"
                else -> "Movies & Videos"
            },
            color = TextBright,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }

    if (leadingTile != null) {
        item(
            key = "cinema3d-tile",
            span = { GridItemSpan(if (viewMode == LibraryViewMode.Grid) 1 else maxLineSpan) }
        ) { leadingTile() }
    }

    // LibraryGridCard/LibraryCard (Screens.kt) are used in several other
    // screens (Home, Media Intelligence) and aren't touched here — wrapped
    // from outside, same pattern as every widely-shared component in this
    // project. Their onActivate is the card's main onClick (open Detail);
    // the nested QuickPlayButton shortcut and long-press context menu are
    // real, acknowledged gaps — not reachable via D-pad in this phase, since
    // both are laid out inside these shared composables, not as call-site
    // siblings, and restructuring components used in four other files was
    // judged too risky for this pass.
    when (viewMode) {
        LibraryViewMode.Grid -> {
            items(
                items = filteredVideos,
                key = { it.video.path }
            ) { item ->
                ItemWithBadges(item, copyCounts, onManageCopies, matchTags) {
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(10.dp), onActivate = { onItemClick(item) }) {
                    LibraryGridCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onPlayClick = onPlayClick,
                        onLongPress = { onItemLongPress(it) }
                    )
                }

                }
            }
        }
        LibraryViewMode.Details -> {
            items(
                items = filteredVideos,
                key = { it.video.path },
                span = { GridItemSpan(maxLineSpan) }
            ) { item ->
                ItemWithBadges(item, copyCounts, onManageCopies, matchTags) {
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(22.dp), onActivate = { onItemClick(item) }) {
                    LibraryDetailsRow(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = { onItemLongPress(it) }
                    )
                }

                }
            }
        }
        LibraryViewMode.Compact -> {
            items(
                items = filteredVideos,
                key = { it.video.path },
                span = { GridItemSpan(maxLineSpan) }
            ) { item ->
                ItemWithBadges(item, copyCounts, onManageCopies, matchTags) {
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(14.dp), onActivate = { onItemClick(item) }) {
                    LibraryCompactRow(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = { onItemLongPress(it) }
                    )
                }

                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun ItemWithBadges(
    item: VideoWithMetadata,
    copyCounts: Map<String, Int>,
    onManageCopies: (VideoWithMetadata) -> Unit,
    matchTags: Map<String, String>,
    content: @androidx.compose.runtime.Composable () -> Unit
) {
    androidx.compose.foundation.layout.Box {
        content()
        val tag = matchTags[item.video.path]
        if (tag != null) {
            CineBadge(
                text = tag,
                gel = GelGold,
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(6.dp)
            )
        }
        val copies = copyCounts[item.video.path]
        if (copies != null && copies > 1) {
            CineBadge(
                text = "$copies copies",
                gel = GelSky,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopEnd)
                    .padding(6.dp)
                    .clickable { onManageCopies(item) }
            )
        }
    }
}
