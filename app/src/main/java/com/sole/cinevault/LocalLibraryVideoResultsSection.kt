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
import androidx.compose.ui.layout.layout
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
                        CATEGORY_3D -> "Films marked Side-by-Side or Top/Bottom appear here by themselves. For a film marked only 3D, play it and choose its layout once in 3D Layout."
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
    leadingTile: (@androidx.compose.runtime.Composable (Modifier?) -> Unit)? = null,
    copyCounts: Map<String, Int> = emptyMap(),
    onManageCopies: (VideoWithMetadata) -> Unit = {},
    matchTags: Map<String, String> = emptyMap(),
    widthDp: Float = 360f,
    rowGap: androidx.compose.ui.unit.Dp = 14.dp
) {
    if ((filteredVideos.isEmpty() && leadingTile == null) || selectedCategory == "Folders") return

    item(span = { GridItemSpan(maxLineSpan) }) {
        Text(
            text = when (selectedCategory) {
                "Movies" -> "Movies"
                CATEGORY_ANIME, CATEGORY_ANIMATION -> selectedCategory
                CATEGORY_3D -> "3D Cinema"
                "Search" -> "Results"
                "Favorites" -> "Favourites"
                "Secret" -> "Secret Folder"
                "Continue Watching" -> "Continue Watching"
                else -> "Movies & Videos"
            },
            color = TextBright,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }

    if (leadingTile != null && viewMode != LibraryViewMode.Mosaic) {
        item(
            key = "cinema3d-tile",
            span = { GridItemSpan(if (viewMode == LibraryViewMode.Classic) 1 else maxLineSpan) }
        ) { leadingTile(null) }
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
        LibraryViewMode.Classic -> {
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
        LibraryViewMode.List -> {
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
        LibraryViewMode.Mosaic -> {
            val cells: List<VideoWithMetadata?> = (if (leadingTile != null) listOf(null) else emptyList()) + filteredVideos
            val aspects = cells.mapIndexed { i, film -> mosaicAspect(i, film != null && !film.backdropUrl.isNullOrBlank()) }
            val rows = mosaicRows(aspects, widthDp, mosaicTargetHeight(widthDp))
            items(
                items = rows,
                key = { "mosaic-${cells[it.start]?.video?.path ?: "3d"}" },
                span = { GridItemSpan(maxLineSpan) }
            ) { row ->
                // The grid keeps its usual spacing for everything else; the wall itself has no gaps.
                androidx.compose.foundation.layout.Box(Modifier.layout { measurable, constraints ->
                    val placed = measurable.measure(constraints)
                    layout(placed.width, (placed.height - rowGap.roundToPx()).coerceAtLeast(0)) { placed.place(0, 0) }
                }) {
                    MosaicRowView(
                        items = cells.subList(row.start, row.start + row.count),
                        aspects = aspects.subList(row.start, row.start + row.count),
                        heightDp = row.heightDp,
                        onItemClick = onItemClick, onItemLongPress = onItemLongPress,
                        leading = leadingTile,
                    ) { item, content -> ItemWithBadges(item, copyCounts, onManageCopies, matchTags, content) }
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
