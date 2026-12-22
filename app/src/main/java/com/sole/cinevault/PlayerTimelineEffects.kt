package com.sole.cinevault

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.library.VideoThumbnailHelper
import com.sole.cinevault.library.savePlaybackPosition
import kotlinx.coroutines.delay

/**
 * 1B.2R — timeline/runtime housekeeping.
 *
 * The former dropped-frame listener called seekTo(currentPosition) whenever
 * a decoder reported a burst of dropped frames. On healthy local HEVC playback
 * that can itself flush/rebuffer the decoder, producing the exact
 * pause/buffer/resume loop and play/pause icon flicker seen on-device.
 *
 * Playback Resilience already owns decoder health/recovery. Timeline code must
 * observe playback, not mutate it in response to a performance statistic.
 */
@Composable
internal fun PlayerTimelineEffects(
    context: Context,
    player: ExoPlayer,
    videoPath: String,
    isStreamMedia: Boolean,
    isDraggingSeekbar: Boolean,
    isBuffering: Boolean,
    showSeekPreview: Boolean,
    previewPosition: Long,
    duration: Long,
    previewReloadKey: Int,
    droppedFrameNudgeCount: Int,
    lastNudgeAtMs: Long,
    onPositionChanged: (Long) -> Unit,
    onDurationChanged: (Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onBufferingSpinnerChanged: (Boolean) -> Unit,
    onStuckBufferingChanged: (Boolean) -> Unit,
    onDroppedFrameNudgeCountChanged: (Int) -> Unit,
    onLastNudgeAtMsChanged: (Long) -> Unit,
    onPreviewFramesChanged: (List<VideoThumbnailHelper.PreviewFrame>) -> Unit,
    onPreviewBitmapChanged: (Bitmap?) -> Unit,
    onSeekPreviewLargeChanged: (Boolean) -> Unit,
) {
    // droppedFrameNudgeCount / lastNudgeAtMs and their callbacks remain in
    // the signature for source compatibility with the existing host. They
    // are intentionally no longer used to seek/restart playback.

    LaunchedEffect(isBuffering) {
        if (isBuffering) {
            delay(400)
            if (isBuffering) onBufferingSpinnerChanged(true)
        } else {
            onBufferingSpinnerChanged(false)
            onStuckBufferingChanged(false)
        }
    }

    // B10-07: every stall leaves facts in the trace (b9 Promare 02:07 left none): where, how
    // much was buffered, whether playback was wanted, the source kind (scheme only, no path),
    // and how long it lasted. No retry or buffer change: the cause is not known yet.
    LaunchedEffect(isBuffering, videoPath) {
        if (isBuffering) {
            val startedAt = android.os.SystemClock.elapsedRealtime()
            com.sole.cinevault.glasses.GlassesTrace.event("buffering start " + bufferingFacts(player, videoPath))
            try {
                delay(15_000)
                if (isBuffering) {
                    com.sole.cinevault.glasses.GlassesTrace.event("buffering stuck 15s " + bufferingFacts(player, videoPath))
                    onStuckBufferingChanged(true)
                }
                kotlinx.coroutines.awaitCancellation()
            } finally {
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "buffering end afterMs=${android.os.SystemClock.elapsedRealtime() - startedAt} positionMs=${player.currentPosition}")
            }
        }
    }

    LaunchedEffect(player, isDraggingSeekbar) {
        while (true) {
            if (!isDraggingSeekbar) {
                onPositionChanged(player.currentPosition.coerceAtLeast(0L))
            }
            onDurationChanged(player.duration.coerceAtLeast(1L))
            onPlayingChanged(player.isPlaying)
            delay(350)
        }
    }

    LaunchedEffect(videoPath, duration, previewReloadKey) {
        if (!isStreamMedia && duration > 1000L) {
            onPreviewFramesChanged(emptyList())

            val quick = VideoThumbnailHelper.generatePreviewCache(
                context,
                videoPath,
                duration,
                18,
            )
            if (quick.isNotEmpty()) {
                onPreviewFramesChanged(quick)
                quick.firstOrNull()?.bitmap?.let(onPreviewBitmapChanged)
            }

            val dense = VideoThumbnailHelper.generatePreviewCache(
                context,
                videoPath,
                duration,
                72,
            )
            if (dense.isNotEmpty()) {
                onPreviewFramesChanged(dense)
            }
        } else {
            onPreviewFramesChanged(emptyList())
            onPreviewBitmapChanged(null)
        }
    }

    LaunchedEffect(showSeekPreview, previewPosition) {
        if (showSeekPreview) {
            onSeekPreviewLargeChanged(false)
            delay(650)
            if (showSeekPreview) {
                onSeekPreviewLargeChanged(true)
            }
        } else {
            onSeekPreviewLargeChanged(false)
        }
    }

    LaunchedEffect(player, videoPath, isStreamMedia) {
        while (true) {
            delay(5000)
            val current = player.currentPosition.coerceAtLeast(0L)
            val total = player.duration.coerceAtLeast(1L)

            if (
                !isStreamMedia && player.receiverTransport()?.remote != true &&
                player.playbackState == androidx.media3.common.Player.STATE_READY &&
                current > 5000L &&
                current < total - 5000L
            ) {
                savePlaybackPosition(context, videoPath, current)
                recordWatchHistory(
                    context,
                    videoPath,
                    cleanVideoTitle(videoPath)
                )
            }
        }
    }
}

/** Stall facts for the trace: positions, buffer, intent, state and the source's scheme only. */
internal fun bufferingFacts(player: androidx.media3.common.Player, path: String): String =
    "positionMs=${player.currentPosition} bufferedMs=${player.bufferedPosition} aheadMs=${player.totalBufferedDuration} " +
        "intent=${player.playWhenReady} state=${player.playbackState} source=${sourceKind(path)}"

internal fun sourceKind(path: String): String = when {
    path.startsWith("/") -> "file"
    else -> path.substringBefore("://", "unknown").lowercase().take(8)
}
