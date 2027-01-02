package com.sole.cinevault

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.TextBright

internal const val PORTRAIT = 2f / 3f
internal const val LANDSCAPE = 16f / 9f

/** One row of the mosaic: which films, and how tall, so the pictures fill the width exactly. */
internal data class MosaicRow(val start: Int, val count: Int, val heightDp: Float)

/**
 * Lays pictures out like a wall: each row is as tall as it must be for its own pictures, at their real
 * shape, to fill the whole width. Nothing is cut off and there are no gaps. The last row keeps a
 * normal height instead of blowing one picture up.
 */
internal fun mosaicRows(aspects: List<Float>, widthDp: Float, targetDp: Float): List<MosaicRow> {
    if (aspects.isEmpty() || widthDp <= 0f || targetDp <= 0f) return emptyList()
    val rows = mutableListOf<MosaicRow>()
    var start = 0
    var sum = 0f
    aspects.forEachIndexed { index, aspect ->
        sum += aspect
        val height = widthDp / sum
        if (height <= targetDp) {
            rows += MosaicRow(start, index - start + 1, height)
            start = index + 1
            sum = 0f
        }
    }
    if (start < aspects.size) rows += MosaicRow(start, aspects.size - start, minOf(targetDp, widthDp / sum))
    return rows
}

/** Wide pictures come in an uneven rhythm, only for films that have one, and stay the same each time. */
internal fun mosaicAspect(index: Int, hasBackdrop: Boolean): Float =
    if (hasBackdrop && index % 7 in intArrayOf(1, 4)) LANDSCAPE else PORTRAIT

internal fun mosaicTargetHeight(widthDp: Float): Float = when {
    widthDp < 600f -> 168f
    widthDp < 1000f -> 210f
    else -> 236f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MosaicRowView(
    items: List<VideoWithMetadata?>, aspects: List<Float>, heightDp: Float,
    onItemClick: (VideoWithMetadata) -> Unit, onItemLongPress: (VideoWithMetadata) -> Unit,
    leading: (@Composable (Modifier?) -> Unit)? = null,
    badges: @Composable (VideoWithMetadata, @Composable () -> Unit) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(heightDp.dp)) {
        items.forEachIndexed { index, item ->
            val wide = aspects[index] == LANDSCAPE
            Box(Modifier.width((heightDp * aspects[index]).dp).height(heightDp.dp)) {
                if (item == null) leading?.invoke(Modifier.fillMaxSize())
                else badges(item) {
                    Box(Modifier.fillMaxSize().combinedClickable(onClick = { onItemClick(item) }, onLongClick = { onItemLongPress(item) })
                        .semantics { contentDescription = item.title }) {
                        PosterBox(
                            posterUrl = if (wide) item.backdropUrl else item.posterUrl,
                            modifier = Modifier.fillMaxSize(), progress = getWatchedPercent(androidx.compose.ui.platform.LocalContext.current, item),
                            videoPath = item.video.path, episodeStill = item.episodeStill, backdropUrl = item.backdropUrl, type = item.type,
                            corner = 0.dp,
                        )
                        // A poster carries its own title; a wide picture doesn't.
                        if (wide || item.posterUrl.isNullOrBlank()) {
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                                .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 6.dp)) {
                                Text(item.title, color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.Bold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
