package com.sole.cinevault

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.sole.cinevault.smb.cineVaultMediaSourceFactory

internal data class PlayerRuntime(
    val player: ExoPlayer,
    val trackSelector: DefaultTrackSelector,
    val decoderSelector: RecoveryAwareMediaCodecSelector,
)

@Composable
@OptIn(UnstableApi::class)
internal fun rememberPlayerRuntime(
    context: Context,
    preferredLanguage: String,
    autoEnableEmbeddedSubtitles: Boolean,
    currentVideoPath: String,
    audioRendererPreference: CineAudioRendererPreference =
        AudioRuntimeRescueController.rendererPreference,
): PlayerRuntime {
    // G7A-1: subtitle-behaviour toggles must NOT recreate ExoPlayer.
    // Recreating the runtime while the player screen is active leaves the
    // surrounding subtitle/player effects briefly holding different player
    // instances, which can pause/crash the session. Runtime identity remains
    // tied only to things that genuinely require a new player.
    // Audio has its own remembered language; it only falls back to the subtitle language
    // until the person picks an audio track for the first time.
    val preferredAudioLanguage = AudioLanguagePreference.current(context) ?: preferredLanguage
    val runtime = remember(
        context,
        currentVideoPath,
        audioRendererPreference,
    ) {
        createPlayerRuntime(
            context = context,
            preferredLanguage = preferredLanguage,
            autoEnableEmbeddedSubtitles = autoEnableEmbeddedSubtitles,
            audioRendererPreference = audioRendererPreference,
            preferredAudioLanguage = preferredAudioLanguage,
        ).also { created ->
            AudioRuntimeRescueController.consumePendingPlan(currentVideoPath)
                ?.toHandover()
                ?.let { handover ->
                    applyAudioRuntimeRescueHandover(
                        player = created.player,
                        trackSelector = created.trackSelector,
                        handover = handover,
                    )
                }
        }
    }

    // Preferred subtitle language is selection policy, not player identity.
    // Apply it live so choosing/promoting an embedded subtitle can never
    // dispose and recreate ExoPlayer mid-playback.
    LaunchedEffect(runtime.trackSelector, preferredLanguage, preferredAudioLanguage, autoEnableEmbeddedSubtitles) {
        val builder = runtime.trackSelector.buildUponParameters()
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)

        if (autoEnableEmbeddedSubtitles) {
            builder
                .setPreferredTextLanguage(preferredLanguage)
                .setSelectUndeterminedTextLanguage(true)
                .setIgnoredTextSelectionFlags(0)
        } else {
            // Keep the text renderer available for a manually selected
            // embedded/downloaded/generated subtitle, but remove the signals
            // that cause Media3 to auto-pick an embedded text track.
            builder
                .setPreferredTextLanguage(null)
                .setSelectUndeterminedTextLanguage(false)
                .setIgnoredTextSelectionFlags(
                    C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED
                )
        }

        runtime.trackSelector.parameters = builder.build()
    }

    return runtime
}

@OptIn(UnstableApi::class)
internal fun createPlayerRuntime(
    context: Context,
    preferredLanguage: String,
    autoEnableEmbeddedSubtitles: Boolean,
    audioRendererPreference: CineAudioRendererPreference =
        CineAudioRendererPreference.PLATFORM_FIRST,
    preferredAudioLanguage: String = preferredLanguage,
): PlayerRuntime {
    val trackSelector = DefaultTrackSelector(context).apply {
        parameters = buildUponParameters()
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .setPreferredTextLanguage(preferredLanguage)
            .setSelectUndeterminedTextLanguage(true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
    }

    val budget = DeviceCapabilities.budget(context)
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            15_000,
            budget.maxBufferMs,
            1_500,
            3_000
        )
        .setBackBuffer(budget.backBufferMs, true)
        .apply {
            if (budget.compact) {
                setTargetBufferBytes(32 * 1024 * 1024)
                setPrioritizeTimeOverSizeThresholds(false)
            }
        }
        .build()

    val decoderSelector = RecoveryAwareMediaCodecSelector()

    val renderersFactory = CineRenderersFactory(context)
        .setExtensionRendererMode(
            extensionRendererModeForAudioPreference(audioRendererPreference)
        )
        .setMediaCodecSelector(decoderSelector)
        .setEnableDecoderFallback(true)

    val player = ExoPlayer.Builder(context)
        .setRenderersFactory(renderersFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setMediaSourceFactory(cineVaultMediaSourceFactory(context))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .build()

    return PlayerRuntime(
        player = player,
        trackSelector = trackSelector,
        decoderSelector = decoderSelector,
    )
}
