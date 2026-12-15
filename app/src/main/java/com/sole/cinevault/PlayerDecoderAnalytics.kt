package com.sole.cinevault

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener

@OptIn(UnstableApi::class)
@Composable
internal fun PlayerDecoderAnalytics(
    player: ExoPlayer,
    capabilityReport: VideoDecoderCapabilityReport?,
    engineMode: PlaybackEngineMode,
    onDecoderStatusChanged: (ActiveVideoDecoderStatus) -> Unit,
    onAudioDecoderStatusChanged: (ActiveAudioDecoderStatus) -> Unit,
    onDroppedVideoFrames: (droppedFrames: Int, elapsedMs: Long) -> Unit,
    onFirstVideoFrameRendered: () -> Unit,
) {
    DisposableEffect(player, capabilityReport, engineMode) {
        onDecoderStatusChanged(ActiveVideoDecoderStatus())
        onAudioDecoderStatusChanged(ActiveAudioDecoderStatus())

        val listener = object : AnalyticsListener {
            override fun onRenderedFirstFrame(
                eventTime: AnalyticsListener.EventTime,
                output: Any,
                renderTimeMs: Long,
            ) {
                com.sole.cinevault.glasses.GlassesTrace.event("first frame output=${System.identityHashCode(output)} time=$renderTimeMs")
                onFirstVideoFrameRendered()
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                onDroppedVideoFrames(droppedFrames, elapsedMs)
            }

            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                com.sole.cinevault.glasses.GlassesTrace.event("video decoder=$decoderName initMs=$initializationDurationMs")
                onDecoderStatusChanged(
                    ActiveVideoDecoderStatus(
                        kind = classifyActiveVideoDecoder(
                            decoderName = decoderName,
                            capabilityReport = capabilityReport,
                            engineMode = engineMode,
                        ),
                        decoderName = decoderName,
                    )
                )
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                onAudioDecoderStatusChanged(
                    ActiveAudioDecoderStatus(
                        kind = classifyActiveAudioDecoder(decoderName),
                        decoderName = decoderName,
                    )
                )
            }
        }

        player.addAnalyticsListener(listener)

        onDispose {
            player.removeAnalyticsListener(listener)
        }
    }
}
