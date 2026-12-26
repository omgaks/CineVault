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

        val sync = AvSyncProbe()
        val listener = object : AnalyticsListener {
            // B10-02: measure, don't guess. These are the player's own timing reports; the trace
            // gets one summary per report so a lip-sync complaint can be matched to mode,
            // route, effects and audio format.
            override fun onVideoFrameProcessingOffset(
                eventTime: AnalyticsListener.EventTime,
                totalProcessingOffsetUs: Long,
                frameCount: Int,
            ) {
                sync.offset(totalProcessingOffsetUs, frameCount)?.let {
                    com.sole.cinevault.glasses.GlassesTrace.event("av sync $it positionMs=${eventTime.currentPlaybackPositionMs}")
                }
            }

            // B11-02: Media3 retries a failed read with back-off and raises no player error
            // until it gives up, so a stall could hide repeated load errors. Type only, no text.
            private var loadErrors = 0

            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                error: java.io.IOException,
                wasCanceled: Boolean,
            ) {
                loadErrors++
                if (loadErrors <= 20) com.sole.cinevault.glasses.GlassesTrace.event(
                    "load error type=${error.javaClass.simpleName} data=${mediaLoadData.dataType} canceled=$wasCanceled " +
                        "count=$loadErrors bytes=${loadEventInfo.bytesLoaded} positionMs=${eventTime.currentPlaybackPositionMs}")
            }

            override fun onIsLoadingChanged(eventTime: AnalyticsListener.EventTime, isLoading: Boolean) {
                if (!isLoading) com.sole.cinevault.glasses.GlassesTrace.event(
                    "loading stopped bufferedMs=${eventTime.totalBufferedDurationMs} positionMs=${eventTime.currentPlaybackPositionMs} bufferKb=${com.sole.cinevault.playback.PlaybackIo.bufferBytes / 1024}")
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) {
                sync.underrun()
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "av sync audio underrun bufferMs=$bufferSizeMs sinceFeedMs=$elapsedSinceLastFeedMs positionMs=${eventTime.currentPlaybackPositionMs}")
            }

            override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: androidx.media3.exoplayer.audio.AudioSink.AudioTrackConfig,
            ) {
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "av sync audio track encoding=${audioTrackConfig.encoding} rate=${audioTrackConfig.sampleRate} " +
                        "tunneling=${audioTrackConfig.tunneling} offload=${audioTrackConfig.offload} bufferBytes=${audioTrackConfig.bufferSize}")
            }

            // Media3 gives playout start as a wall-clock (System.currentTimeMillis) estimate.
            override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "av sync audio playing startLagMs=${System.currentTimeMillis() - playoutStartSystemTimeMs} positionMs=${eventTime.currentPlaybackPositionMs}")
            }

            override fun onPlaybackParametersChanged(
                eventTime: AnalyticsListener.EventTime,
                playbackParameters: androidx.media3.common.PlaybackParameters,
            ) {
                com.sole.cinevault.glasses.GlassesTrace.event("av sync speed=${playbackParameters.speed} pitch=${playbackParameters.pitch}")
            }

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
                sync.dropped(droppedFrames)
                com.sole.cinevault.glasses.GlassesTrace.event("av sync dropped=$droppedFrames overMs=$elapsedMs positionMs=${eventTime.currentPlaybackPositionMs}")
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

/**
 * Accumulates the player's video scheduling reports. Media3 releases each video frame against
 * the audio clock; the processing offset is how early (positive) or late (negative) frames were
 * ready relative to their release time. Late frames with sound ahead of lips would show as a
 * negative average or rising drops; a steady positive average with lips still behind points
 * past the player (output latency of the route), which needs the owner's listening check.
 */
internal class AvSyncProbe {
    private var underruns = 0
    private var drops = 0

    fun underrun() { underruns++ }
    fun dropped(count: Int) { drops += count }

    /** One summary line for a report, or null for an empty one. */
    fun offset(totalOffsetUs: Long, frames: Int): String? {
        if (frames <= 0) return null
        val averageMs = totalOffsetUs / frames / 1000.0
        val verdict = when {
            averageMs < 0 -> "video late"
            averageMs < 5 -> "video barely on time"
            else -> "video on time"
        }
        return "frames=$frames avgOffsetMs=${"%.1f".format(java.util.Locale.ROOT, averageMs)} ($verdict) " +
            "dropsSoFar=$drops underrunsSoFar=$underruns"
    }
}
