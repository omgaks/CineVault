package com.sole.cinevault

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun PlayerEventListener(
    audioFxController: com.sole.cinevault.audiofx.AudioFxController,
    context: Context,
    scope: CoroutineScope,
    player: ExoPlayer,
    trackSelector: DefaultTrackSelector,
    currentVideoPath: String,
    currentMediaType: String,
    isStreamMedia: Boolean,
    episodeList: List<VideoWithMetadata>,
    autoPlayEnabled: Boolean,
    errorRetryCount: Int,
    playbackEngineMode: PlaybackEngineMode,
    softwareFallbackAvailable: Boolean,
    coreUi: SubtitleCoreUiState,
    trackUi: SubtitleTrackSelectionState,
    audioLanguageCheckedForPath: String?,
    onAudioLanguageCheckedForPathChanged: (String?) -> Unit,
    onVideoDecoderCapabilityReportChanged: (VideoDecoderCapabilityReport?) -> Unit,
    onStreamInventoryChanged: (PlaybackStreamInventory) -> Unit,
    onFailureDiagnostic: (PlaybackFailureDiagnostic) -> Unit = {},
    onAudioFailure: (
        attribution: PlaybackFailureAttribution,
        errorCode: Int,
        resumePosition: Long,
        subtitleUri: android.net.Uri?,
    ) -> Boolean = { _, _, _, _ -> false },
    onBufferingChanged: (Boolean) -> Unit,
    onErrorRetryCountChanged: (Int) -> Unit,
    onPlayerErrorMessageChanged: (String?) -> Unit,
    onVideoEndedChanged: (Boolean) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onQueueNextEpisode: (VideoWithMetadata) -> Unit,
    onAdvanceImmediately: (VideoWithMetadata) -> Unit,
    onShowControls: () -> Unit,
    onRetryPlayback: (subtitleUri: android.net.Uri?, resumePosition: Long) -> Unit,
    onSoftwareFallbackRequested: (
        errorCode: Int,
        resumePosition: Long,
        subtitleUri: android.net.Uri?,
    ) -> Unit,
) {
    val sinkRepair = androidx.compose.runtime.remember(player, currentVideoPath) { SinkRepair() }
    val completion = androidx.compose.runtime.remember(player, currentVideoPath) { CompletionLatch() }
    DisposableEffect(
        player, currentVideoPath, currentMediaType, isStreamMedia, episodeList,
        autoPlayEnabled, errorRetryCount, playbackEngineMode,
        softwareFallbackAvailable, audioLanguageCheckedForPath,
    ) {
        // Damaged-container recovery is bounded per spot in the file.
        var containerSkips = 0
        var containerSkipFrom = Long.MIN_VALUE
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                onBufferingChanged(state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) {
                    onErrorRetryCountChanged(0)
                    onPlayerErrorMessageChanged(null)
                    val realDuration = player.duration
                    if (realDuration > 0L && !isStreamMedia) {
                        savePlayerDuration(context, currentVideoPath, realDuration)
                    }
                    if (coreUi.behaviorPrefs.disableWhenAudioMatchesPreferred &&
                        audioLanguageCheckedForPath != currentVideoPath) {
                        onAudioLanguageCheckedForPathChanged(currentVideoPath)
                        val audioLanguage = player.currentTracks.groups
                            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                            ?.let { group ->
                                (0 until group.length)
                                    .firstOrNull { group.isTrackSelected(it) }
                                    ?.let { index -> group.getTrackFormat(index).language }
                            }
                        val preferred = coreUi.behaviorPrefs.preferredLanguages.firstOrNull()
                        if (audioLanguage != null && preferred != null &&
                            audioLanguage.take(2).equals(preferred.take(2), ignoreCase = true)) {
                            coreUi.subtitlesEnabled = false
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                        }
                    }
                }
                if (state == Player.STATE_ENDED && completion.accept(
                        local = player.receiverTransport()?.remote != true,
                        validItem = player.currentMediaItem != null && player.duration > 0L,
                        error = player.playerError != null,
                    )) {
                    com.sole.cinevault.glasses.GlassesTrace.event("completed at=${player.currentPosition}")
                    if (!isStreamMedia) {
                        recordCompletion(context, currentVideoPath)
                    }
                    onVideoEndedChanged(true)
                    val index = episodeList.indexOfFirst { it.video.path == currentVideoPath }
                    val nextIndex = completedNextIndex(autoPlayEnabled, index, episodeList.size)
                    if (nextIndex == null) {
                        player.pause()
                        player.seekTo(0L)
                    } else {
                        val next = episodeList.getOrNull(nextIndex)
                        if (next != null) {
                            // A collection-page marathon gets the same "Up next" countdown TV episodes
                            // do (Cancel / Play now), instead of jumping straight to the next film.
                            if (currentMediaType.equals("tv", ignoreCase = true) ||
                                com.sole.cinevault.collections.MarathonSession.matches(episodeList.map { it.video.path })
                            ) onQueueNextEpisode(next)
                            else onAdvanceImmediately(next)
                        }
                    }
                    onShowControls()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val inventory = inspectPlaybackStreamInventory(tracks)
                onStreamInventoryChanged(inventory)
                val selectedVideoFormat = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
                    ?.let { group ->
                        (0 until group.length).firstOrNull { group.isTrackSelected(it) }
                            ?.let { group.getTrackFormat(it) }
                    }
                onVideoDecoderCapabilityReportChanged(
                    selectedVideoFormat?.let { inspectVideoDecoderCapability(it) }
                )
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && player.receiverTransport()?.remote == true) {
                    player.pause()
                    return
                }
                if (isPlaying) {
                    completion.playing()
                    onVideoEndedChanged(false)
                }
                onPlayingChanged(isPlaying)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player.receiverTransport()?.remote == true) return
                com.sole.cinevault.glasses.GlassesTrace.event("error code=${error.errorCode} at=${player.currentPosition} causes=" + generateSequence<Throwable>(error) { it.cause }.take(5).joinToString { it.javaClass.simpleName })
                // Continuity: which component failed (Media3's fixed names) and how many display
                // reconnects this process has seen; no messages or frames (AGENTS trace rules).
                (error as? androidx.media3.exoplayer.ExoPlaybackException)?.let { exo ->
                    com.sole.cinevault.glasses.GlassesTrace.event("error owner type=${exoErrorType(exo.type)} renderer=${exo.rendererName ?: "-"} " +
                        "index=${exo.rendererIndex} reconnects=${com.sole.cinevault.glasses.continuity.DisplayContinuityCounters.reconnects}")
                }
                val writeFailed = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
                if (writeFailed && audioFxController.enabled) {
                    val format = player.audioFormat
                    com.sole.cinevault.glasses.GlassesTrace.log(context,
                        "write failed FX on channels=${format?.channelCount} rate=${format?.sampleRate} route=${audioFxController.currentOutputProfile?.name}")
                    audioFxController.bypass("sink_write")
                }
                // Picture enhancement runs on its own GPU pipeline. If that pipeline is what
                // failed, the Picture controller removes it and resumes playback here, so the
                // normal retry / software-fallback / error-screen logic must not run.
                if (!writeFailed && com.sole.cinevault.picture.PictureEnhanceRegistry.current
                        ?.consumeEffectFailure(error) == true
                ) {
                    return
                }
                val positionAtError = player.currentPosition.coerceAtLeast(0L)
                val attribution = attributePlaybackFailure(error)
                // A supported decoder can still lose AudioTrack during a route change.
                // Reprepare the same item once, without replacing tracks or the player.
                if (sinkRepair.claim(error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
                        player.currentMediaItem != null, player.receiverTransport()?.remote == true)) {
                    com.sole.cinevault.glasses.GlassesTrace.log(context,
                        "audio sink write failed session=${player.audioSessionId} position=$positionAtError retry=1")
                    if (player.isCurrentMediaItemSeekable) player.seekTo(positionAtError)
                    player.prepare() // preserves playWhenReady and selector overrides
                    return
                }

                // D15-R1: a bad/unsupported subtitle must not take the movie down
                // with it. Media3 reports subtitle decoder failures as renderer
                // errors too; recover only the TEXT renderer, keep video/audio,
                // and return the Tracks UI to an honest OFF state.
                if (shouldRecoverByDisablingSubtitles(attribution)) {
                    val resumePlayback = player.playWhenReady || player.isPlaying

                    coreUi.subtitlesEnabled = false
                    trackUi.selectedKey = "off"
                    trackUi.selectedLabel = ""
                    trackUi.selectedSource = ""

                    trackSelector.parameters = trackSelector
                        .buildUponParameters()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()

                    onFailureDiagnostic(
                        buildPlaybackFailureDiagnostic(
                            attribution = attribution,
                            recovery = PlaybackRecoveryDecision(
                                action = PlaybackRecoveryAction.RETRY_CURRENT,
                                nextRetryCount = errorRetryCount,
                            ),
                        )
                    )

                    onPlayerErrorMessageChanged(
                        "This subtitle track couldn't be played. Subtitles were turned off."
                    )

                    // ExoPlayer is in STATE_IDLE after a playback error. prepare()
                    // recovers the existing media item; no media-item rebuild and
                    // therefore no deliberate video-surface replacement.
                    player.prepare()
                    player.seekTo(positionAtError)
                    player.playWhenReady = resumePlayback
                    if (resumePlayback) player.play()
                    onShowControls()
                    return
                }

                if (
                    attribution.isAudioRendererFailure &&
                    onAudioFailure(
                        attribution,
                        error.errorCode,
                        positionAtError,
                        trackUi.originalUri,
                    )
                ) {
                    return
                }

                val baseRecovery = decidePlaybackRecovery(
                    errorCode = error.errorCode,
                    currentRetryCount = errorRetryCount,
                    engineMode = playbackEngineMode,
                    softwareFallbackAvailable = softwareFallbackAvailable,
                )
                if (invalidVarint(error)) {
                    if (positionAtError > containerSkipFrom + 120_000L || positionAtError < containerSkipFrom) containerSkips = 0
                    val duration = player.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET } ?: -1L
                    val target = containerSkipTarget(positionAtError, duration, containerSkips)
                    val format = player.videoFormat
                    com.sole.cinevault.glasses.GlassesTrace.event(
                        "extractor damaged element type=${error.errorCodeName} " +
                            "cause=\"${sanitizedCause(playbackFailureRootCause(error))?.take(160)}\" " +
                            "container=${format?.containerMimeType} video=${format?.sampleMimeType} " +
                            "positionMs=$positionAtError durationMs=$duration attempt=$containerSkips " +
                            "action=${if (target != null) "resume at $target" else "stop"}"
                    )
                    if (target != null) {
                        containerSkips++
                        containerSkipFrom = positionAtError
                        val resume = player.playWhenReady
                        player.prepare()
                        player.seekTo(target)
                        player.playWhenReady = resume
                        return
                    }
                }
                val recovery = if (invalidVarint(error)) {
                    PlaybackRecoveryDecision(PlaybackRecoveryAction.FAIL, errorRetryCount)
                } else routeRecoveryForFailure(
                    attribution = attribution,
                    recovery = baseRecovery,
                )

                onFailureDiagnostic(
                    buildPlaybackFailureDiagnostic(
                        attribution = attribution,
                        recovery = recovery,
                        detail = playbackFailureRootCause(error),
                    )
                )

                when (recovery.action) {
                    PlaybackRecoveryAction.RETRY_CURRENT -> {
                        onErrorRetryCountChanged(recovery.nextRetryCount)
                        scope.launch {
                            delay(1000L * recovery.nextRetryCount)
                            if (player.playerError === error) onRetryPlayback(trackUi.originalUri, positionAtError)
                        }
                    }
                    PlaybackRecoveryAction.SWITCH_TO_SOFTWARE -> {
                        onSoftwareFallbackRequested(
                            error.errorCode, positionAtError, trackUi.originalUri,
                        )
                    }
                    PlaybackRecoveryAction.FAIL -> {
                        val streamPrefix = if (attribution.rendererFailure) {
                            "${playbackFailureStreamLabel(attribution)}: "
                        } else ""
                        onPlayerErrorMessageChanged(if (invalidVarint(error))
                            "This file is damaged here and CineVault couldn't read past it. Progress retained; " +
                                "the film is not marked as watched."
                            else streamPrefix + friendlyPlaybackError(error))
                        onPlayingChanged(false)
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
}

internal fun exoErrorType(type: Int): String = when (type) {
    androidx.media3.exoplayer.ExoPlaybackException.TYPE_SOURCE -> "source"
    androidx.media3.exoplayer.ExoPlaybackException.TYPE_RENDERER -> "renderer"
    androidx.media3.exoplayer.ExoPlaybackException.TYPE_UNEXPECTED -> "unexpected"
    androidx.media3.exoplayer.ExoPlaybackException.TYPE_REMOTE -> "remote"
    else -> "other"
}
