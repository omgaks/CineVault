package com.sole.cinevault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Sizes shared by the two pill groups, worked out from the space the player really has. */
internal data class PlayerRailSizes(val playback: Dp, val studios: Dp, val iconOnly: Boolean)

/** Both closed groups always fit side by side, down to a 320 dp wide phone. */
internal fun playerRailSizes(screenWidthDp: Float): PlayerRailSizes = when {
    screenWidthDp < 360f -> PlayerRailSizes(138.dp, 148.dp, true)
    screenWidthDp < 600f -> PlayerRailSizes(148.dp, 166.dp, true)
    else -> PlayerRailSizes(178.dp, 204.dp, false)
}

/** Height left for the rolled-down pills, above the transport bar or a window along the bottom. */
internal fun railItemsMaxHeight(screenHeightDp: Float, groupTopDp: Float, bottomDp: Float): Float =
    (screenHeightDp - groupTopDp - PlayerPillMetrics.height(true).value - bottomDp).coerceAtLeast(106f)

/**
 * The top of the player, the same in every orientation:
 *  - one pill with the film's name and ratings, then the signal chips (4K, HDR, Atmos);
 *  - under it the Playback group, and the Glasses group when drawn in the glasses;
 *  - top right the Studios group with the talk button.
 * State and actions remain owned by VideoPlayerScreen.
 */
@Composable
internal fun BoxScope.PlayerTopControlCluster(
    isLandscape: Boolean,
    topRowVisible: Boolean,
    topClusterPaddingTop: Dp,
    sidePadding: Dp,
    bottomReserve: Dp,
    currentMeta: VideoWithMetadata?,
    title: String,
    fileName: String,
    diagnostics: PlaybackDiagnosticsSnapshot,
    onClusterHeightMeasured: (Float) -> Unit,
    studios: @Composable (width: Dp, itemsMaxHeight: Dp) -> Unit,
    leftPills: @Composable (sizes: PlayerRailSizes, itemsMaxHeight: Dp) -> Unit,
) {
    val density = LocalDensity.current
    var groupTopPx by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.matchParentSize()) {
        val sizes = playerRailSizes(maxWidth.value)
        val screenH = maxHeight.value
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = PlayerPillMetrics.top(isLandscape), end = PlayerPillMetrics.end)
                .onGloballyPositioned { onClusterHeightMeasured(it.size.height.toFloat()) },
        ) {
            // The talk button sits under the group, so its height is kept free as well.
            val talk = PlayerPillMetrics.voiceSize(isLandscape).value + 2 * PlayerPillMetrics.gap(isLandscape).value
            studios(sizes.studios, railItemsMaxHeight(screenH, PlayerPillMetrics.top(isLandscape).value, bottomReserve.value + talk).dp)
        }

        // The left pills stay on screen while the seek bar is dragged; only the title row steps aside.
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = sidePadding, top = topClusterPaddingTop, end = sizes.studios + PlayerPillMetrics.end + 10.dp),
        ) {
            AnimatedVisibility(
                visible = topRowVisible,
                enter = fadeIn(animationSpec = tween(200)),
                exit = fadeOut(animationSpec = tween(140)),
            ) {
                val chips = remember(diagnostics, fileName) { playerSpecChips(diagnostics, fileName) }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TitleAndScoresPill(
                        text = title,
                        meta = currentMeta,
                        fontSize = if (sizes.iconOnly) 13.sp else 15.sp,
                        modifier = Modifier.widthIn(max = 520.dp),
                    )
                    chips.forEach { PlayerSpecChipView(it, compact = isLandscape) }
                }
            }
            // On a narrow screen the two left groups stand under each other, so neither gets squeezed.
            FlowRow(
                maxItemsInEachRow = if (sizes.iconOnly) 1 else 2,
                modifier = Modifier.padding(top = if (isLandscape) 8.dp else 10.dp)
                    .onGloballyPositioned { groupTopPx = it.positionInRoot().y.toInt() },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val top = with(density) { groupTopPx.toDp() }.value
                leftPills(sizes, railItemsMaxHeight(screenH, top, bottomReserve.value).dp)
            }
        }
    }
}
