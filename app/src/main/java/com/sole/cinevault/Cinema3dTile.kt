package com.sole.cinevault

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.currentStateAsState
import coil.compose.AsyncImage
import com.sole.cinevault.library.NativeStereoLayout
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.CineChip
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.GelViolet
import com.sole.cinevault.ui.theme.SpaceMid
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted
import kotlinx.coroutines.delay

private const val POSTER_CYCLE_MS = 4_000L
private const val MAX_CYCLED_POSTERS = 6

internal fun filmCountLabel(count: Int): String = if (count == 1) "1 film" else "$count films"

/** "12 films", "12 films · 2 to confirm" or "2 to confirm": candidates never inflate the film count. */
internal fun cinemaCountLabel(films: Int, candidates: Int): String = listOfNotNull(
    filmCountLabel(films).takeIf { films > 0 || candidates == 0 }, "$candidates to confirm".takeIf { candidates > 0 }
).joinToString(" · ")

/**
 * B12-02: the living 3D Cinema tile. A slowly turning 3D emblem over the collection's own cached
 * covers, changing every four seconds. It stands still with reduced motion, while a film is open
 * and when the app isn't in front.
 */
@Composable
internal fun Cinema3dTile(films: List<VideoWithMetadata>, candidates: List<VideoWithMetadata>, wide: Boolean, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp? = if (wide) 120.dp else 160.dp, onClick: () -> Unit) {
    val art = remember(films, candidates, wide) {
        films.ifEmpty { candidates }.mapNotNull { if (wide) it.backdropUrl ?: it.posterUrl else it.posterUrl ?: it.backdropUrl }
            .filter { it.isNotBlank() }.distinct().take(MAX_CYCLED_POSTERS)
    }
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val motion = rememberMotionEnabled() && VoicePlayerRegistry.current == null &&
        lifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    var index by remember(art) { mutableIntStateOf(0) }
    LaunchedEffect(art, motion) {
        if (!motion || art.size < 2) return@LaunchedEffect
        while (true) {
            delay(POSTER_CYCLE_MS)
            index = (index + 1) % art.size
        }
    }
    val shape = RoundedCornerShape(10.dp)
    val count = cinemaCountLabel(films.size, candidates.size)
    val label = "3D Cinema, $count"
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (height != null) Modifier.height(height) else Modifier.fillMaxSize())
            .clip(shape)
            .background(SpaceMid)
            .border(1.5.dp, Brush.linearGradient(listOf(GelViolet, Color(0xFF6FE3FF))), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
    ) {
        // Every change of poster arrives in a different way.
        androidx.compose.animation.AnimatedContent(
            targetState = index,
            transitionSpec = { cinemaPosterChange(targetState, motion) },
            label = "cinema3dArt",
        ) { shown ->
            val url = art.getOrNull(shown)
            if (url != null) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val request = remember(context, url) {
                    coil.request.ImageRequest.Builder(context).data(url)
                        .networkCachePolicy(coil.request.CachePolicy.DISABLED).build()
                }
                AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xE6000000)))))
        Turning3dEmblem(motion, Modifier.align(Alignment.TopEnd).padding(6.dp))
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text("3D Cinema", color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Black, maxLines = 1)
            Text(count, color = TextMuted, fontSize = CineType.Caption, maxLines = 1)
        }
    }
}

/** One of five entrances, picked by the poster's turn so it looks random but never repeats twice in a row. */
private fun cinemaPosterChange(turn: Int, motion: Boolean): androidx.compose.animation.ContentTransform {
    val ms = if (motion) 700 else 0
    val fade = androidx.compose.animation.fadeIn(tween(ms))
    val out = androidx.compose.animation.fadeOut(tween(ms))
    val enter = if (!motion) fade else when ((turn * 3 + 1) % 5) {
        0 -> androidx.compose.animation.slideInHorizontally(tween(ms)) { it }
        1 -> androidx.compose.animation.scaleIn(tween(ms), initialScale = 1.5f) + fade
        2 -> androidx.compose.animation.slideInVertically(tween(ms)) { -it }
        3 -> androidx.compose.animation.scaleIn(tween(ms), initialScale = 0.4f) + fade
        else -> androidx.compose.animation.slideInVertically(tween(ms)) { it } + fade
    }
    return androidx.compose.animation.ContentTransform(enter, out)
}

/** The metallic "3D" turning like a globe inside its ring. The face is never shown mirrored. */
@Composable
private fun Turning3dEmblem(motion: Boolean, modifier: Modifier) {
    val turn = if (motion) {
        val value by rememberInfiniteTransition(label = "cinema3dGlobe").animateFloat(
            0f, 360f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "cinema3dTurn")
        value
    } else 0f
    val violet = Color(0xFFB79CFF); val cyan = Color(0xFF6FE3FF)
    Box(modifier.size(56.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationX = 62f; rotationZ = turn; cameraDistance = 12f * density }
            .border(2.dp, Brush.sweepGradient(listOf(violet, cyan, Color.Transparent, violet)), CircleShape))
        Text("3D", fontSize = CineType.Section, fontWeight = FontWeight.Black,
            style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, violet, cyan))),
            modifier = Modifier.graphicsLayer {
                rotationY = if (turn in 90f..270f) turn - 180f else turn
                cameraDistance = 12f * density
            })
    }
}

/** Only layouts that exist in the collection get a chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Cinema3dLayoutFilters(
    layouts: List<NativeStereoLayout>, selected: NativeStereoLayout?, candidates: Int, showingCandidates: Boolean,
    onPick: (NativeStereoLayout?) -> Unit, onCandidates: () -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (layouts.isNotEmpty()) CineChip("All", selected == null && !showingCandidates, { onPick(null) }, gel = GelViolet)
        layouts.forEach { layout -> CineChip(layout.label, selected == layout && !showingCandidates, { onPick(layout) }, gel = GelViolet) }
        if (candidates > 0) CineChip("Layout unknown", showingCandidates, onCandidates, gel = AmberCore, count = "$candidates")
    }
}
