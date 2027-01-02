package com.sole.cinevault

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
    onStallRecoveryOffered: (Boolean) -> Unit = {},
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

    // B10-07/B11-02: every stall leaves facts in the trace, and a stall that makes no progress
    // gets one automatic same-position retry, then an explicit Retry / Back choice. Bytes read,
    // the loading flag and the longest waiting read tell a blocked read from an idle reader.
    val stallPolicy = remember(videoPath) { StallRecoveryPolicy() }
    LaunchedEffect(isBuffering, videoPath) {
        // The offer itself stays until the film is asked to play again (Retry, Play, a new film);
        // data arriving late must not leave a paused film with no explanation.
        if (!isBuffering) return@LaunchedEffect
        val clock = { android.os.SystemClock.elapsedRealtime() }
        val startedAt = clock()
        val startIo = com.sole.cinevault.playback.PlaybackIo.snapshot(startedAt)
        stallPolicy.begin(startedAt, player.currentPosition, player.bufferedPosition)
        var retried = false
        var outcome = "ended"
        var restarted: String? = null
        com.sole.cinevault.glasses.GlassesTrace.event("buffering start " + bufferingFacts(player, videoPath))
        try {
            var nextSample = 5_000L
            while (true) {
                delay(1_000)
                val stuckFor = clock() - startedAt
                if (stuckFor >= nextSample && nextSample <= 60_000) {
                    nextSample += 5_000
                    com.sole.cinevault.glasses.GlassesTrace.event(
                        "buffering sample afterMs=$stuckFor loading=${player.isLoading} " + bufferingFacts(player, videoPath) +
                            " " + com.sole.cinevault.playback.PlaybackIo.snapshot(clock()).since(startIo))
                }
                if (stuckFor >= 15_000) onStuckBufferingChanged(true)
                when (stallPolicy.tick(clock(), player.currentPosition, player.bufferedPosition,
                    playIntent = player.playWhenReady,
                    // The transport object exists for local playback too: testing it for null marked every
                    // stall as remote and ended the watch after one second (B13-01, b11 and b12).
                    remote = player.receiverTransport()?.remote == true,
                    currentOwner = ownsPlayerSlot(CineVaultPlayerHolder.currentPlayer, player))) {
                    StallAction.WAIT -> Unit
                    StallAction.CANCEL -> { outcome = "cancelled reason=owner"; break }
                    StallAction.RESTART -> if (restarted != stallPolicy.restartReason) {
                        restarted = stallPolicy.restartReason
                        com.sole.cinevault.glasses.GlassesTrace.event("buffering watch restarted reason=$restarted afterMs=$stuckFor positionMs=${player.currentPosition}")
                    }
                    StallAction.AUTO_RETRY -> {
                        retried = true
                        stallPolicy.recordAutoRetry(clock(), player.currentPosition)
                        com.sole.cinevault.glasses.GlassesTrace.event(
                            "buffering recovery attempt=1 action=same-position positionMs=${player.currentPosition}")
                        // A seek inside the buffered range doesn't restart Media3's loader, so the
                        // same player re-prepares at the same spot (the pattern Picture uses to
                        // reinstall effects): same media item, tracks, effects and play intent.
                        val at = player.currentPosition
                        player.stop()
                        player.prepare()
                        player.seekTo(at)
                    }
                    StallAction.OFFER_RECOVERY -> {
                        outcome = "recovery offered"
                        com.sole.cinevault.glasses.GlassesTrace.event(
                            "buffering recovery offered afterMs=$stuckFor retried=${retried || stallPolicy.autoRetryPositionMs != null} positionMs=${player.currentPosition}")
                        player.pause()
                        onStallRecoveryOffered(true)
                        break
                    }
                }
            }
        } finally {
            com.sole.cinevault.glasses.GlassesTrace.event(
                "buffering end afterMs=${clock() - startedAt} outcome=$outcome retried=$retried positionMs=${player.currentPosition}")
        }
    }

    LaunchedEffect(player, isDraggingSeekbar) {
        while (true) {
            if (!isDraggingSeekbar) {
                onPositionChanged(player.currentPosition.coerceAtLeast(0L))
            }
            onDurationChanged(player.duration.coerceAtLeast(1L))
            onPlayingChanged(player.isPlaying)
            if (player.playWhenReady) onStallRecoveryOffered(false)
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
