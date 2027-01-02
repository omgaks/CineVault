package com.sole.cinevault

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.sole.cinevault.ui.theme.*

/** One rating in the title pill: the app's own logo and its number. */
private class TitleScore(val value: String, val logo: @Composable () -> Unit)

/**
 * The film's name and its ratings in one pill. The logos take turns to hop, spin or flip while the
 * controls are on screen, so the pill feels alive without all of it moving at once.
 */
@Composable
internal fun TitleAndScoresPill(
    text: String,
    meta: VideoWithMetadata?,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    val scores = buildList {
        meta?.rottenTomatoesRating?.takeIf { it.isNotBlank() && it != "N/A" }?.let { add(TitleScore(it) { TomatoLogoMark(it) }) }
        meta?.rating?.takeIf { it > 0.0 }?.let { add(TitleScore(String.format(java.util.Locale.ROOT, "%.1f", it)) { TmdbLogoMark() }) }
        meta?.imdbRating?.takeIf { it.isNotBlank() && it != "N/A" }?.let { add(TitleScore(it) { ImdbLogoMark() }) }
    }
    val motion = rememberMotionEnabled()
    val move = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    var turn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    androidx.compose.runtime.LaunchedEffect(motion, scores.size) {
        if (!motion || scores.isEmpty()) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1400)
            turn++
            move.snapTo(0f)
            move.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
            move.snapTo(0f)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .glassPanel(cornerRadius = 50.dp, fill = GlassSurfaceStrong)
            .border(1.2.dp, AmberCore.copy(alpha = 0.6f), RoundedCornerShape(50))
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text = text, color = TextBright, fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        scores.forEachIndexed { index, score ->
            Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(20.dp).background(Color.White.copy(alpha = 0.22f)))
            val mine = turn >= 0 && turn % scores.size == index
            Box(Modifier.graphicsLayer {
                if (mine) {
                    val p = move.value
                    when ((turn / scores.size + index) % 3) {
                        0 -> translationY = -8.dp.toPx() * kotlin.math.sin(p * Math.PI.toFloat())
                        1 -> rotationZ = 360f * p
                        else -> { rotationY = 360f * p; cameraDistance = 12f * density }
                    }
                }
            }) { score.logo() }
            Spacer(Modifier.width(5.dp))
            Text(score.value, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun RatingLogoGlow(size: Dp, content: @Composable BoxScope.() -> Unit) {
    val breathe = rememberInfiniteTransition(label = "ratingGlow")
    val glowAlpha by breathe.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ratingGlowAlpha"
    )
    Box(
        modifier = Modifier
            .size(size)
            .amberGlow(radius = size * 1.4f, alpha = if (rememberMotionEnabled()) glowAlpha else 0.4f),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun ImdbLogoMark() {
    RatingLogoGlow(size = 22.dp) {
        Image(
            painter = painterResource(R.drawable.ic_imdb),
            contentDescription = "IMDb",
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun TmdbLogoMark() {
    RatingLogoGlow(size = 22.dp) {
        Image(
            painter = painterResource(R.drawable.ic_tmdb),
            contentDescription = "TMDB",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun TomatoLogoMark(value: String) {
    val percent = value.replace("%", "").trim().toIntOrNull() ?: 0
    val isFresh = percent >= 60
    RatingLogoGlow(size = 22.dp) {
        Image(
            painter = painterResource(R.drawable.ic_rotten_tomatoes),
            contentDescription = "Rotten Tomatoes",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            colorFilter = if (!isFresh) ColorFilter.tint(Color(0xFF8BC34A)) else null
        )
    }
}
