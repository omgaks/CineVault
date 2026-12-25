package com.sole.cinevault

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sole.cinevault.library.NativeStereoLayout
import com.sole.cinevault.ui.theme.CineChip
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.GelViolet
import com.sole.cinevault.ui.theme.SpaceMid
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted
import kotlinx.coroutines.delay

private const val POSTER_CYCLE_MS = 5_000L
private const val MAX_CYCLED_POSTERS = 6

internal fun filmCountLabel(count: Int): String = if (count == 1) "1 film" else "$count films"

/**
 * B12-02: the living 3D Cinema tile. It slowly crossfades through the collection's own posters;
 * with reduced motion it holds the first one. The count is the real number of films.
 */
@Composable
internal fun Cinema3dTile(films: List<VideoWithMetadata>, wide: Boolean, onClick: () -> Unit) {
    val art = remember(films, wide) {
        films.mapNotNull { if (wide) it.backdropUrl ?: it.posterUrl else it.posterUrl ?: it.backdropUrl }
            .filter { it.isNotBlank() }.distinct().take(MAX_CYCLED_POSTERS)
    }
    val motion = rememberMotionEnabled()
    var index by remember(art) { mutableIntStateOf(0) }
    LaunchedEffect(art, motion) {
        if (!motion || art.size < 2) return@LaunchedEffect
        while (true) {
            delay(POSTER_CYCLE_MS)
            index = (index + 1) % art.size
        }
    }
    val shape = RoundedCornerShape(10.dp)
    val label = "3D Cinema, ${filmCountLabel(films.size)}"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (wide) 120.dp else 160.dp)
            .clip(shape)
            .background(SpaceMid)
            .border(1.5.dp, Brush.linearGradient(listOf(GelViolet, Color(0xFF6FE3FF))), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
    ) {
        Crossfade(targetState = art.getOrNull(index), animationSpec = tween(if (motion) 900 else 0), label = "cinema3dArt") { url ->
            if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xE6000000)))))
        Icon(
            Icons.Rounded.ViewInAr, contentDescription = null, tint = GelViolet,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(22.dp)
        )
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text("3D Cinema", color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Black, maxLines = 1)
            Text(filmCountLabel(films.size), color = TextMuted, fontSize = CineType.Caption, maxLines = 1)
        }
    }
}

/** Only layouts that exist in the collection get a chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Cinema3dLayoutFilters(
    layouts: List<NativeStereoLayout>, selected: NativeStereoLayout?, onPick: (NativeStereoLayout?) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CineChip("All", selected == null, { onPick(null) }, gel = GelViolet)
        layouts.forEach { layout -> CineChip(layout.label, selected == layout, { onPick(layout) }, gel = GelViolet) }
    }
}
