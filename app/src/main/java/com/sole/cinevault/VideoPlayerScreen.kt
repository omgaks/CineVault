package com.sole.cinevault

import kotlinx.coroutines.flow.first

import com.sole.cinevault.glasses.gestures.HeadGesture
import com.sole.cinevault.glasses.display.ExternalPlayerCommands
import com.sole.cinevault.glasses.display.ExternalPlayerHudState
import com.sole.cinevault.glasses.display.ExternalViewportSessionState
import com.sole.cinevault.glasses.gestures.rememberHeadGestureDetector

import com.sole.cinevault.audiofx.AudioFxController
import com.sole.cinevault.picture.PictureEnhanceController
import com.sole.cinevault.picture.PictureEnhanceRegistry
import com.sole.cinevault.picture.PicturePanelHost
import com.sole.cinevault.picture.StereoVisionWindow
import com.sole.cinevault.audiofx.AudioFxDashboard
import com.sole.cinevault.library.*
import com.sole.cinevault.smb.*

// All subtitle-system files (search, import, sync, appearance, dual-merge,
// providers) moved to their own package on this pass. Single wildcard
// import used deliberately instead of ~45 explicit ones, since the
// cross-reference check confirmed this file is the ONLY outside caller
// into that package.
import com.sole.cinevault.subtitles.*
import com.sole.cinevault.segments.*

import androidx.compose.ui.graphics.Brush
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.sole.cinevault.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VideoPlayerScreen(
    video: VideoFile,
    episodeList: List<VideoWithMetadata>,
    mediaType: String = "local",
    onBack: () -> Unit,
    onReceiverChanged: (Boolean) -> Unit = {},
    onPlayNext: (VideoWithMetadata) -> Unit
) {
    val context = LocalContext.current
    val castOwner = remember(context) { com.sole.cinevault.casting.CastSessionOwner(context) }
    val castPhase by castOwner.state.collectAsState()
    val castReceiver by castOwner.receiverState.collectAsState()
    val castMovie by castOwner.activeMovie.collectAsState()
    val castOwnsPlayback = castMovie != null || castPhase in setOf(
        com.sole.cinevault.casting.CastSessionOwner.Phase.PLAYING,
        com.sole.cinevault.casting.CastSessionOwner.Phase.PAUSED,
    )
    DisposableEffect(castOwner) { onDispose { castOwner.close() } }
    val dlnaOwner = remember(context) { com.sole.cinevault.network.DlnaForegroundOwner(context) }
    val dlnaPhase by dlnaOwner.phase.collectAsState()
    val dlnaReceiverStatus by dlnaOwner.receiverStatus.collectAsState()
    val dlnaReceiverPosition by dlnaOwner.receiverPosition.collectAsState()
    val dlnaReceiverAudio by dlnaOwner.receiverAudio.collectAsState()
    var dlnaActivation by remember(dlnaOwner) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var dlnaPreparing by remember(dlnaOwner) { mutableStateOf(false) }
    val dlnaOwnsControls = dlnaPreparing || dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING || dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING
    DisposableEffect(dlnaOwner) { onDispose { dlnaActivation?.cancel(); dlnaOwner.close() } }
    val castBusy = castPhase !in setOf(
        com.sole.cinevault.casting.CastSessionOwner.Phase.IDLE,
        com.sole.cinevault.casting.CastSessionOwner.Phase.DISCONNECTED,
        com.sole.cinevault.casting.CastSessionOwner.Phase.FAILED,
    )
    val activity = context.findCineActivity()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var audioSyncMs by remember { mutableIntStateOf(0) }
    LaunchedEffect(audioSyncMs) { AudioSyncHolder.offsetUs = playerAudioSyncOffsetUs(audioSyncMs) }

    var audioIconX by remember { mutableFloatStateOf(0f) }
    var subIconX by remember { mutableFloatStateOf(0f) }
    var clusterHeightPx by remember { mutableFloatStateOf(0f) }

    // A new movie opened from the library can reuse this composable instance.
    // Key the initial selection to the incoming path, while retaining in-player
    // previous/next navigation until the parent supplies a different title.
    var currentVideo by remember(video.path, mediaType) { mutableStateOf(video) }
    var currentMediaType by remember(video.path, mediaType) { mutableStateOf(mediaType) }
    var castReturnPausedPath by remember { mutableStateOf<String?>(null) }

    // FIX: preserve the device's real starting music volume instead of
    // forcing an arbitrary value when CineVault opens.
    val initialMusicVolumePercent = remember {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        playerInitialMusicVolumePercent(am)
    }

    // Slice 70: core player chrome, HUD and transient menu visibility now
    // share one stable UI-state holder.
    val chromeUi = remember { PlayerChromeUiState(initialMusicVolumePercent) }
    val trackUi = remember { SubtitleTrackSelectionState() }
    val searchUi = remember { SubtitleAcquisitionUiState() }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepTimerRemainingMs by remember { mutableLongStateOf(0L) }
    var sleepTimerActive by remember { mutableStateOf(false) }

    val appearanceUi = remember { SubtitleAppearanceUiState() }
    val coreUi = remember { SubtitleCoreUiState(context) }

    val driftUi = remember { DriftCorrectionState() }
    val studioUi = remember { SubtitleStudioUiState() }
    var showSubtitleDock by remember { mutableStateOf(false) }
    var showSubtitleBloom by remember { mutableStateOf(false) }
    var studioCategory by remember { mutableStateOf<com.sole.cinevault.subtitles.StudioCategory?>(null) }
    var showDualSubsWindow by remember { mutableStateOf(false) }
    var showSubtitleBehaviourWindow by remember { mutableStateOf(false) }
    var pendingDualAiLanguage by remember(currentVideo.path) { mutableStateOf<String?>(null) }
    var movieSubtitleMemoryReady by remember(currentVideo.path) { mutableStateOf(false) }
    var restoredDualNeedsApply by remember(currentVideo.path) { mutableStateOf(false) }
    var trackSelectorManageMode by remember { mutableStateOf(false) }
    var activeDockItem by remember { mutableStateOf<com.sole.cinevault.subtitles.SubtitleDockItem?>(null) }

    // Slice 22: Sub Studio navigation is now routed through one small
    // coordinator. The composable still owns the actual visibility state;
    // the coordinator only decides which standalone destination each dock
    // or category tap should open.
    val subtitleStudioNavigation = SubtitleStudioNavigationCoordinator(
        setActiveDockItem = { activeDockItem = it },
        setShowSubtitleDock = { showSubtitleDock = it },
        setTrackSelectorManageMode = { trackSelectorManageMode = it },
        setShowTrackSelector = { trackUi.showSelector = it },
        setShowSubtitleBloom = { if (it) showSubtitleDock = true else showSubtitleBloom = false },
        setStudioCategory = { studioCategory = it },
        setShowAppearanceStudio = { coreUi.showAppearanceStudio = it },
        setShowSubtitleSearch = { searchUi.showSearch = it },
        setShowSubtitleBehaviourWindow = { showSubtitleBehaviourWindow = it },
    )

    var autoSyncStatus by remember { mutableStateOf<AutoSyncStatus>(AutoSyncStatus.Idle) }
    var autoSyncSpeechTimeline by remember { mutableStateOf<FloatArray?>(null) }
    val autoSubtitleFetch = remember { AutoSubtitleFetchState() }
    var menuTouchKey by remember { mutableIntStateOf(0) }

    // The "true" primary subtitle source — distinct from trackUi.originalUri
    // (which sync/drift build FROM, and which becomes the DUAL-MERGED file
    // whenever dual mode is on). Kept separately so turning dual mode back
    // off can revert to the actual primary instead of getting stuck on a
    // merged file with nothing to un-merge from.
    var audioLanguageCheckedForPath by remember { mutableStateOf<String?>(null) }
    val dualUi = remember { DualSubtitleState().apply { secondaryLanguage = coreUi.behaviorPrefs.dualSecondaryLanguage } }
    // Secondary line color for dual subtitles. Injected as an HTML
    // <font color> tag directly into the merged SRT text (see
    // mergeDualSubtitles) rather than sourced from SubtitleAppearance,
    // since that governs the PRIMARY line's native CaptionStyleCompat
    // styling — a fundamentally different rendering path that can't
    // apply per-line. Chosen for reliable contrast against every built-in
    // appearance preset's foreground color (CineVault/Netflix/Cinema/
    // Minimal are white or near-white; HighContrast/ClassicYellow are
    // pure yellow) — a saturated cyan reads clearly against both without
    // being mistaken for either. Not genuinely content-aware (true
    // auto-contrast against arbitrary video would need real-time color
    // sampling, a much bigger feature) — this is a safer general-purpose
    // default, not a guarantee for every possible background.
    var dualSecondaryColorHex by remember(currentVideo.path) {
        mutableStateOf("#00E5FF")
    }

    // Which subtitle source/track is actually active right now — the single
    // source of truth for both the checkmark in SubtitleTrackSelectorSheet
    // AND the status line under the quick menu's header. Built with the
    // exact same key format SubtitleTrackChoice uses (see
    // SubtitleTrackSelector.kt) so the two files can never silently
    // disagree about what "selected" means.

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(1L) }
    var isPlaying by remember { mutableStateOf(true) }
    var isVideoEnded by remember(currentVideo.path) { mutableStateOf(false) }
    var pendingNextEpisode by remember { mutableStateOf<VideoWithMetadata?>(null) }
    var nextEpisodeCountdown by remember { mutableIntStateOf(0) }
    var showNextEpisodeOverlay by remember { mutableStateOf(false) }
    var nextEpisodeDismissed by remember(currentVideo.path) { mutableStateOf(false) }
    val behavior = remember { com.sole.cinevault.profiles.ProfileStore.prefsFor(context, "receiver_playback") }
    var autoPlayEnabled by remember { mutableStateOf(behavior.getBoolean("autoplay", false)) }
    val castFinishedMovie by castOwner.finishedMovie.collectAsState()
    var castAutoplayHandled by remember(castOwner) {
        mutableStateOf<com.sole.cinevault.casting.CastSessionOwner.MovieIdentity?>(null)
    }
    LaunchedEffect(castFinishedMovie, castMovie) {
        val completed = castFinishedMovie ?: return@LaunchedEffect
        if (completed == castMovie && completed == castOwner.activeMovie.value) {
            recordCompletion(context, completed.path)
            chromeUi.showControls = true
        }
    }
    LaunchedEffect(castFinishedMovie, autoPlayEnabled, castMovie, episodeList) {
        val finished = castFinishedMovie
        if (finished == null) {
            castAutoplayHandled = null
        } else if (autoPlayEnabled && finished == castMovie && castAutoplayHandled != finished &&
            nextPlaylistIndex(episodeList.indexOfFirst { java.io.File(it.video.path).absolutePath == finished.path }, episodeList.size) != null) {
            castAutoplayHandled = finished
            castOwner.advanceFinishedEpisode(episodeList.map { it.video.path }, finished) { success ->
                if (!success && castOwner.finishedMovie.value == finished) {
                    android.widget.Toast.makeText(context, "Next episode unavailable in this sharing scope.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    var hwInfoOpen by remember { mutableStateOf(false) }
    val smartSegmentRepository = remember { SmartSegmentRepository(context.applicationContext) }
    var smartSegmentResult by remember { mutableStateOf(SmartSegmentResult()) }
    val sceneDetectionRunner = remember { SceneDetectionRunner(context.applicationContext) }
    val filmLoudnessScanner = remember { FilmLoudnessScanner(context.applicationContext) }

    // Slice 66: zoom/pan, seek-preview and edge-swipe gesture state now
    // live in one stable holder shared by the gesture and controls layers.
    val gestureUi = remember { PlayerGestureUiState() }

    // Slice 67: buffering/error recovery and dropped-frame recovery counters
    // now live in one stable playback-health state holder.
    val playbackHealth = remember { PlayerPlaybackHealthState() }

    // Playback Resilience Slice 73: recovery-engine state is per-video.
    // A software fallback decision for one file must never carry into another.
    val playbackRecovery = remember(currentVideo.path) {
        PlayerPlaybackRecoveryState()
    }

    // Playback Resilience Slice 146: an FFmpeg-first audio rescue belongs only
    // to the movie/episode that requested it. When navigation changes the
    // active path, clear any rescue preference left by the previous title so
    // the new title starts from CineVault's normal platform-first audio path.
    AudioRuntimeRescueVideoScopeEffect(
        videoPath = currentVideo.path,
    )

    // Player slicing S2: compatibility persistence/recording ownership now
    // lives in one small runtime while the screen keeps only the recorder
    // handle needed by the diagnostics overlay.
    val playbackCompatibilityRecorder = rememberPlayerPlaybackCompatibilityRuntime(
        currentVideo = currentVideo,
        recoveryState = playbackRecovery,
    )

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val playerRuntime = rememberPlayerRuntime(
        context = context,
        preferredLanguage = coreUi.behaviorPrefs.preferredLanguages.firstOrNull() ?: "en",
        autoEnableEmbeddedSubtitles = coreUi.behaviorPrefs.autoEnableEmbeddedSubtitles,
        currentVideoPath = currentVideo.path
    )
    val trackSelector = playerRuntime.trackSelector
    val exoPlayer = playerRuntime.player
    BindRefreshPreference(exoPlayer)
    val latestEpisodes by rememberUpdatedState(episodeList)
    val transport = remember(exoPlayer, castOwner, dlnaOwner) {
        ReceiverTransport({ exoPlayer }, castOwner, dlnaOwner) { latestEpisodes.map { it.video.path } }
    }
    DisposableEffect(transport) {
        CineVaultPlayerHolder.transport = transport
        onDispose {
            if (CineVaultPlayerHolder.transport === transport) CineVaultPlayerHolder.transport = null
        }
    }
    val lease = remember(transport) { DestinationLease() }
    val owner = destination(castOwnsPlayback, dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING)
    // Save only a pause fence. A recreated Activity has no proof the old receiver stopped.
    var receiverAtSave by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var restoredReceiver by remember { mutableStateOf(receiverAtSave) }
    SideEffect {
        receiverAtSave = owner != PlaybackDestination.LOCAL || restoredReceiver
        onReceiverChanged(owner != PlaybackDestination.LOCAL)
    }
    val remotePath = castMovie?.path ?: currentVideo.path
    val ticket = lease.bind(owner, remotePath)
    var lastDlnaPosition by remember(currentVideo.path) { mutableStateOf<Long?>(null) }
    LaunchedEffect(dlnaReceiverPosition, dlnaPhase) {
        when (dlnaPhase) {
            com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING -> lastDlnaPosition = null
            com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING ->
                dlnaReceiverPosition?.let { lastDlnaPosition = it.positionMs }
            com.sole.cinevault.network.DlnaSessionOwner.Phase.FAILED ->
                if (!transport.remote) lastDlnaPosition?.let {
                    exoPlayer.pause()
                    exoPlayer.seekTo(it)
                    com.sole.cinevault.library.savePlaybackPosition(context, currentVideo.path, it)
                    lastDlnaPosition = null
                }
            else -> Unit
        }
    }
    val recovery by castOwner.recoveryCheckpoint.collectAsState()
    LaunchedEffect(recovery) {
        val lost = recovery ?: return@LaunchedEffect
        if (transport.remote || castOwner.recoveryCheckpoint.value != lost) return@LaunchedEffect
        com.sole.cinevault.library.savePlaybackPosition(context, lost.movie.path, lost.positionMs)
        if (java.io.File(currentVideo.path).absolutePath == lost.movie.path) {
            exoPlayer.pause()
            exoPlayer.seekTo(lost.positionMs)
        }
        chromeUi.showControls = true
    }
    LaunchedEffect(ticket, castFinishedMovie) {
        if (owner == PlaybackDestination.LOCAL) return@LaunchedEffect
        exoPlayer.pause()
        pendingNextEpisode = null
        showNextEpisodeOverlay = false
        if (castFinishedMovie != null) return@LaunchedEffect
        while (lease.accepts(ticket, remotePath) && transport.destination == owner) {
            val position = when (owner) {
                PlaybackDestination.CAST -> castOwner.receiverState.value?.takeIf {
                    castOwner.activeMovie.value?.path == remotePath && castOwner.finishedMovie.value == null &&
                        it.status in setOf(com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PLAYING,
                            com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PAUSED)
                }?.positionMs
                PlaybackDestination.DLNA -> dlnaOwner.receiverPosition.value?.positionMs
                else -> null
            }
            if (position != null && position > 0) {
                com.sole.cinevault.library.savePlaybackPosition(context, remotePath, position)
            }
            kotlinx.coroutines.delay(5000)
        }
    }
    PlayerSeekSupportEffect(context = context, player = exoPlayer, currentVideoPath = currentVideo.path)

    // Picture enhancement (GPU filters). Installs its Media3 effect pipeline lazily, only
    // after the user first turns it on, so normal playback is untouched until then.
    DisposableEffect(currentVideo.path) {
        val prefs = com.sole.cinevault.glasses.stereo.StereoModePrefs
        val path = currentVideo.path
        val epoch = prefs.bindTitle(context, path, null)
        val lookup = scope.launch { prefs.resolveRevision(context, path, epoch) }
        com.sole.cinevault.glasses.display.ExternalViewportSessionState.beginMovie()
        onDispose {
            com.sole.cinevault.glasses.display.ExternalViewportSessionState.endMovie()
            lookup.cancel()
            prefs.unbind(context, epoch)
        }
    }
    val pictureController = remember(exoPlayer) { PictureEnhanceController(context, exoPlayer, currentVideo.path) }
    DisposableEffect(pictureController) {
        PictureEnhanceRegistry.current = pictureController
        onDispose {
            if (PictureEnhanceRegistry.current === pictureController) {
                PictureEnhanceRegistry.current = null
            }
            pictureController.release()
        }
    }
    val audioFxController = remember { AudioFxController(context) }
    com.sole.cinevault.glasses.PlaybackTrace(exoPlayer, currentVideo.path, pictureController, audioFxController)
    var showAudioFxDashboard by remember { mutableStateOf(false) }

    var localPlayerView by remember { mutableStateOf<PlayerView?>(null) }
    val glasses = rememberPlayerGlassesMode(
        remoteOutput = when {
            castOwnsPlayback && dlnaOwnsControls -> "Receiver handover"
            castOwnsPlayback -> "Google Cast"
            dlnaOwnsControls -> "DLNA session"
            castBusy -> "Receiver handover"
            else -> null
        },
        syncMs = audioSyncMs,
        adjust = { audioSyncMs = it },
        canonicalPlayer = exoPlayer,
        localPlayerView = localPlayerView,
        onBoundPlayerViewChanged = { studioUi.playerView = it },
    )
    val externalDisplay = glasses.display
    var projectedId by remember(exoPlayer) { mutableStateOf<Int?>(null) }
    val resumeAfterReconnect = remember(exoPlayer, currentVideo.path) { com.sole.cinevault.glasses.continuity.ResumeAfterReconnect() }
    DisposableEffect(exoPlayer, resumeAfterReconnect) {
        CineVaultPlayerHolder.pendingReconnect = resumeAfterReconnect
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Even a short play/pause between display callbacks cancels restoration.
                if (playWhenReady) resumeAfterReconnect.forget()
            }
            override fun onPositionDiscontinuity(
                oldPosition: androidx.media3.common.Player.PositionInfo,
                newPosition: androidx.media3.common.Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == androidx.media3.common.Player.DISCONTINUITY_REASON_SEEK) resumeAfterReconnect.forget()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            if (CineVaultPlayerHolder.pendingReconnect === resumeAfterReconnect) CineVaultPlayerHolder.pendingReconnect = null
        }
    }
    val waitingFor3d = com.sole.cinevault.glasses.display.GlassesDisplay3d.let { it.wanted3dOnReconnect && !it.active }
    LaunchedEffect(glasses.isActive, externalDisplay.displayId, waitingFor3d, resumeAfterReconnect,
        transport.remote, castBusy, dlnaOwnsControls) {
        if (transport.remote || castBusy || dlnaOwnsControls) resumeAfterReconnect.forget()
        val now = android.os.SystemClock.elapsedRealtime()
        if (externalDisplay.displayId == null) resumeAfterReconnect.lostAgain(now)
        else if (glasses.isActive && !transport.remote && !castBusy && !dlnaOwnsControls &&
            resumeAfterReconnect.shouldPlay(currentVideo.path, exoPlayer.playWhenReady, waitingFor3d, now)) {
            exoPlayer.play()
            com.sole.cinevault.glasses.GlassesTrace.event("glasses back · resumed playback positionMs=${exoPlayer.currentPosition}")
        }
        if (com.sole.cinevault.glasses.lostLocalDisplay(projectedId, externalDisplay.displayId,
                transport.remote || castBusy || dlnaOwnsControls, exoPlayer.playWhenReady)) {
            exoPlayer.pause()
            resumeAfterReconnect.paused(currentVideo.path, now)
            com.sole.cinevault.glasses.GlassesTrace.event("display lost · paused local playback")
        }
        projectedId = externalDisplay.displayId?.takeIf { glasses.isActive }
    }
    val showGlassesConnectedHint = glasses.showConnectedHint

    val canDownloadExternalSubtitles = currentMediaType.equals("movie", ignoreCase = true) || currentMediaType.equals("tv", ignoreCase = true) || currentMediaType.equals("restricted", ignoreCase = true)
    val isCurrentTvShow = currentMediaType.equals("tv", ignoreCase = true)
    val isStreamMedia = currentMediaType.equals("stream", ignoreCase = true)
    val isRestrictedFolderMedia = folderIdFromRestrictedMarker(currentVideo.folderPath) != null

    // Player slicing S3: transient-menu close wiring now lives in one small
    // runtime. The existing PlayerMenuCloseCoordinator remains the single
    // behavioural close contract; this screen only supplies state setters.
    val subtitleAiUi = remember(currentVideo.path) { PlayerSubtitleAiUiState() }
    val panelHost = com.sole.cinevault.glasses.LocalAppGlassesSession.current
    val playerMenuCloseCoordinator = rememberPlayerMenuCloseRuntime(
        closeCompanions = {
            if (pictureController.panelOpen) pictureController.closePanel()
            pictureController.stereoOpen = false
            GlassesPanelState.open = null
            subtitleAiUi.showSpeechSubtitlePanel = false
            subtitleAiUi.showSubtitleTranslationPanel = false
            hwInfoOpen = false
            panelHost?.audioOpen = false
            com.sole.cinevault.glasses.capture.GlassesCapture.open = false
        },
        chromeUi = chromeUi,
        coreUi = coreUi,
        driftUi = driftUi,
        searchUi = searchUi,
        subtitleStudioNavigation = subtitleStudioNavigation,
        onShowAudioFxDashboardChanged = { showAudioFxDashboard = it },
        onShowSubtitleDockChanged = { showSubtitleDock = it },
        onShowSubtitleBloomChanged = { if (it) showSubtitleDock = true else showSubtitleBloom = false },
        onStudioCategoryCleared = { studioCategory = null },
        onShowDualSubsWindowChanged = { showDualSubsWindow = it },
        onShowSubtitleBehaviourWindowChanged = { showSubtitleBehaviourWindow = it },
    )

    DisposableEffect(panelHost, playerMenuCloseCoordinator) {
        val close = playerMenuCloseCoordinator::closeAll
        panelHost?.closePlayerPanels = close
        onDispose {
            if (panelHost?.closePlayerPanels === close) panelHost?.closePlayerPanels = null
        }
    }
    var pendingSrtUri by remember { mutableStateOf<Uri?>(null) }

    // Slice 62: playback session actions, sleep ticking, navigation, and
    // subtitle search coordination now share one session-coordinator host.
    val sessionCoordinators = rememberPlayerSessionCoordinators(
        context = context,
        scope = scope,
        player = exoPlayer,
        trackSelector = trackSelector,
        haptics = haptics,
        episodeList = episodeList,
        currentVideo = currentVideo,
        isStreamMedia = isStreamMedia,
        playbackSpeed = playbackSpeed,
        sleepTimerActive = sleepTimerActive,
        sleepTimerRemainingMs = sleepTimerRemainingMs,
        trackUi = trackUi,
        coreUi = coreUi,
        searchUi = searchUi,
        studioUi = studioUi,
        onPlaybackSpeedChanged = { playbackSpeed = it },
        onSleepTimerMinutesChanged = { sleepTimerMinutes = it },
        onSleepTimerActiveChanged = { sleepTimerActive = it },
        onSleepTimerRemainingMsChanged = { sleepTimerRemainingMs = it },
        onShowSpeedMenuChanged = { chromeUi.showSpeedMenu = it },
        onShowSleepMenuChanged = { chromeUi.showSleepMenu = it },
        onShowControlsChanged = { chromeUi.showControls = it },
        onCurrentVideoChanged = {
            playerRuntime.decoderSelector.engineMode = PlaybackEngineMode.HARDWARE
            playbackRecovery.resetForNewVideo()
            currentVideo = it
        },
        onCurrentMediaTypeChanged = { currentMediaType = it },
        onEdgeSwipeHintChanged = { gestureUi.edgeSwipeHint = it },
        onPlayerErrorMessageChanged = { playbackHealth.playerErrorMessage = it },
        onVideoEndedChanged = { isVideoEnded = it },
        onPendingSrtUriChanged = { pendingSrtUri = it },
        onPlayNext = onPlayNext,
        onExternalSubtitleReplaced = {
            // Dual subtitles are built from an external primary file; with an embedded
            // track as the subtitle there is nothing to merge, so Dual goes off cleanly.
            if (dualUi.enabled) {
                dualUi.enabled = false
                dualUi.statusText = ""
                dualUi.lastSecondaryUri = null
            }
        },
    )
    val playerSessionActionsCoordinator = sessionCoordinators.sessionActions
    val playbackNavigationCoordinator = sessionCoordinators.navigation
    val subtitleSearchCoordinator = sessionCoordinators.subtitleSearch

    // Voice (beta): lets spoken commands drive this player. See VoicePlayerLogic.
    var voiceMuted by remember { mutableStateOf(false) }
    val latestOnBack by rememberUpdatedState(onBack)
    val voiceController = remember(exoPlayer) {
        VoicePlayerController(
            apply = { command ->
                when (command) {
                    VoiceCommand.Play -> { if (!transport.play()) exoPlayer.play(); "Playing" }
                    VoiceCommand.Pause -> { if (!transport.pause()) exoPlayer.pause(); "Paused" }
                    VoiceCommand.Mute -> { if (!transport.mute(true)) { voiceMuted = true; exoPlayer.volume = 0f }; "Muted" }
                    VoiceCommand.Unmute -> { if (!transport.mute(false)) { voiceMuted = false; exoPlayer.volume = 1f }; "Sound on" }
                    VoiceCommand.NextEpisode -> { if (!transport.episode(1)) playbackNavigationCoordinator.playNext(); "Next" }
                    VoiceCommand.PreviousEpisode -> { if (!transport.episode(-1)) playbackNavigationCoordinator.playPrevious(); "Previous" }
                    VoiceCommand.SubtitlesOn -> { coreUi.subtitlesEnabled = true; "Subtitles on" }
                    VoiceCommand.SubtitlesOff -> { coreUi.subtitlesEnabled = false; "Subtitles off" }
                    VoiceCommand.FitScreen -> { gestureUi.isZoomMode = false; "Fit to screen" }
                    VoiceCommand.FillScreen -> { gestureUi.isZoomMode = true; "Fill the screen" }
                    VoiceCommand.ExitPlayer -> { latestOnBack(); "Closed" }
                    is VoiceCommand.SkipSeconds -> {
                        if (!transport.skip(command.seconds * 1000L)) exoPlayer.seekTo(seekTargetMs(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L), command.seconds * 1000L))
                        val at = formatListened(exoPlayer.currentPosition)
                        if (command.seconds >= 0) "Skipped forward ${command.seconds} seconds (now $at)" else "Skipped back ${-command.seconds} seconds (now $at)"
                    }
                    is VoiceCommand.JumpToMs -> {
                        exoPlayer.seekTo(jumpTargetMs(command.positionMs, exoPlayer.duration.coerceAtLeast(0L)))
                        "Jumped to ${formatListened(command.positionMs)}"
                    }
                    is VoiceCommand.VolumeBy, is VoiceCommand.VolumeTo -> {
                        val target = volumeTargetPercent(chromeUi.volumePercent, command)!!
                        chromeUi.volumePercent = target
                        // Same on-screen circle the swipe gesture shows.
                        chromeUi.showVolumeCircle = true
                        chromeUi.volumeGestureKey++
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val wanted = playerSystemVolumeIndex(target, maxVol)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, wanted, 0)
                        // Report what the phone really did, so a failure is visible on the card.
                        val actual = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        if (actual == wanted) "Volume $target%" else "Phone kept volume at $actual of $maxVol"
                    }
                    is VoiceCommand.BrightnessBy, is VoiceCommand.BrightnessTo -> {
                        val target = brightnessTargetPercent(chromeUi.brightnessPercent, command)!!
                        chromeUi.brightnessPercent = target
                        // Same on-screen slider the swipe gesture shows.
                        chromeUi.showBrightnessCircle = true
                        chromeUi.brightnessGestureKey++
                        activity?.window?.attributes = activity?.window?.attributes?.apply {
                            screenBrightness = playerWindowBrightness(target)
                        }
                        "Brightness $target%"
                    }
                    is VoiceCommand.SpeedTo, is VoiceCommand.SpeedBy -> {
                        val target = speedTarget(exoPlayer.playbackParameters.speed, command)!!
                        playerSessionActionsCoordinator.setPlaybackSpeed(target)
                        "Speed ${target}x"
                    }
                    is VoiceCommand.PlayTitle, is VoiceCommand.OpenTitle -> null
                }
            },
            duck = { on -> exoPlayer.volume = if (on) DUCK_VOLUME else if (voiceMuted) 0f else 1f },
            controlsVisible = { chromeUi.showControls }
        )
    }
    DisposableEffect(voiceController) {
        VoicePlayerRegistry.current = voiceController
        onDispose { if (VoicePlayerRegistry.current === voiceController) VoicePlayerRegistry.current = null }
    }

    fun playCurrentVideoWithSubtitle(
        subtitleUri: Uri? = null,
        resumePosition: Long = 0L,
        isOriginalSubtitle: Boolean = true,
        resetSubtitleTiming: Boolean = isOriginalSubtitle,
        forceRebuild: Boolean = false,
        autoplay: Boolean = true,
    ) = playbackNavigationCoordinator.playCurrentVideoWithSubtitle(
        subtitleUri,
        resumePosition,
        isOriginalSubtitle,
        resetSubtitleTiming,
        forceRebuild,
        autoplay,
    )

    fun replaySubtitlePreservingTiming(resumePosition: Long) {
        val baseUri = trackUi.renderBaseUri ?: trackUi.originalUri
        if (baseUri == null || !coreUi.subtitlesEnabled) {
            playCurrentVideoWithSubtitle(null, resumePosition, false)
            return
        }
        val offsetMs = playerSubtitleSyncOffsetMs(coreUi.syncOffset)
        val scale = driftUi.scale
        if (offsetMs == 0L && scale == 1.0f) {
            playCurrentVideoWithSubtitle(baseUri, resumePosition, false)
            return
        }
        scope.launch {
            val shifted = withContext(Dispatchers.IO) {
                buildShiftedSubtitleFile(context, baseUri, offsetMs, scale)
            }
            playCurrentVideoWithSubtitle(shifted ?: baseUri, resumePosition, false)
            if (shifted != null) {
                trackUi.appliedOffsetMs = offsetMs
                driftUi.appliedScale = scale
            }
        }
    }

    // Slice 86: all decoder analytics and recovery effects now live in one
    // responsibility-owned host instead of accumulating in this screen.
    PlayerPlaybackRecoveryEffects(
        player = exoPlayer,
        decoderSelector = playerRuntime.decoderSelector,
        recoveryState = playbackRecovery,
        playbackHealth = playbackHealth,
        currentVideoPath = currentVideo.path,
        isPlaying = isPlaying,
        subtitleUri = trackUi.originalUri,
        onPlayCurrentVideoWithSubtitle = { subtitleUri, resumePosition, isOriginalSubtitle ->
            // Decoder fallback / startup-stall recovery must really rebuild the video.
            playCurrentVideoWithSubtitle(
                subtitleUri = subtitleUri,
                resumePosition = resumePosition,
                isOriginalSubtitle = isOriginalSubtitle,
                forceRebuild = true,
            )
        },
    )

    // Slice 63: subtitle file deletion/undo/OS consent and local subtitle
    // import/picker handling now live in one responsibility-owned runtime.
    val subtitleFileRuntime = rememberPlayerSubtitleFileRuntime(
        context = context,
        scope = scope,
        player = exoPlayer,
        playbackNavigationCoordinator = playbackNavigationCoordinator,
        subtitleSearchCoordinator = subtitleSearchCoordinator,
        trackUi = trackUi,
        coreUi = coreUi,
        searchUi = searchUi,
        currentVideoPath = currentVideo.path,
    )
    val pendingDeletePaths = subtitleFileRuntime.pendingDeletePaths
    val pendingDeleteConfirmFile = subtitleFileRuntime.pendingDeleteFileState.value
    val snackbarHostState = subtitleFileRuntime.snackbarHostState
    val subtitleDeletionCoordinator = subtitleFileRuntime.deletionCoordinator

    // FIX: findHttpStatusDetail/friendlyPlaybackError/isTransientPlaybackError
    // used to be defined right here — now plain top-level functions in
    // PlaybackErrorFormatting.kt (see that file for the full reasoning).
    // Same package (com.sole.cinevault), so every call site below still
    // resolves with no changes at all — not even a wrapper function was
    // needed here, unlike the earlier slices, since these never touched
    // any state to begin with.

    // Slice 47: the complete per-video startup/reset + subtitle restore/fallback
    // pipeline now lives outside VideoPlayerScreen.
    PlayerVideoSessionInitializationEffect(
        context = context,
        scope = scope,
        video = currentVideo,
        isStreamMedia = isStreamMedia,
        isRestrictedFolderMedia = isRestrictedFolderMedia,
        canDownloadExternalSubtitles = canDownloadExternalSubtitles,
        coreUi = coreUi,
        trackUi = trackUi,
        searchUi = searchUi,
        driftUi = driftUi,
        dualUi = dualUi,
        appearanceUi = appearanceUi,
        studioUi = studioUi,
        autoSubtitleFetch = autoSubtitleFetch,
        setTextTracksDisabled = { disabled ->
            trackSelector.parameters = trackSelector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
                .build()
        },
        playVideoWithSubtitle = { subtitleUri, resumePosition, isOriginalSubtitle, resetSubtitleTiming ->
            val pauseOnReturn = castReturnPausedPath == currentVideo.path
            playCurrentVideoWithSubtitle(
                subtitleUri = subtitleUri,
                resumePosition = resumePosition,
                isOriginalSubtitle = isOriginalSubtitle,
                resetSubtitleTiming = resetSubtitleTiming,
                autoplay = allowHostStart(pauseOnReturn, restoredReceiver, transport.remote),
            )
            restoredReceiver = false
            if (pauseOnReturn) castReturnPausedPath = null
        },
        getCurrentSafeResumePosition = {
            playerSafeResumePosition(exoPlayer.currentPosition)
        },
        setters = PlayerVideoSessionSetters(
            setMovieSubtitleMemoryReady = { movieSubtitleMemoryReady = it },
            setRestoredDualNeedsApply = { restoredDualNeedsApply = it },
            setPosition = { position = it },
            setDuration = { duration = it },
            setShowControls = { chromeUi.showControls = it },
            setShowTopBar = { chromeUi.showTopBar = it },
            setShowAudioSelector = { chromeUi.showAudioSelector = it },
            setShowSpeedMenu = { chromeUi.showSpeedMenu = it },
            setShowSleepMenu = { chromeUi.showSleepMenu = it },
            setShowSrtBrowser = { chromeUi.showSrtBrowser = it },
            setPendingNextEpisode = { pendingNextEpisode = it },
            setNextEpisodeCountdown = { nextEpisodeCountdown = it },
            setShowNextEpisodeOverlay = { showNextEpisodeOverlay = it },
            setNextEpisodeDismissed = { nextEpisodeDismissed = it },
            setSmartSegmentResult = { smartSegmentResult = it },
            setPreviewBitmap = { gestureUi.previewBitmap = it },
            clearPreviewFrames = { gestureUi.previewFrames = emptyList() },
            setIsVideoEnded = { isVideoEnded = it },
            setPlayerErrorMessage = { playbackHealth.playerErrorMessage = it },
            setErrorRetryCount = { playbackHealth.errorRetryCount = it },
            setStuckBufferingHint = { playbackHealth.stuckBufferingHint = it },
            setAudioLanguageCheckedForPath = { audioLanguageCheckedForPath = it },
            setDualSecondaryColorHex = { dualSecondaryColorHex = it },
            setAutoSyncStatus = { autoSyncStatus = it },
            setAutoSyncSpeechTimeline = { autoSyncSpeechTimeline = it },
            setDroppedFrameNudgeCount = { playbackHealth.droppedFrameNudgeCount = it },
            setLastNudgeAtMs = { playbackHealth.lastNudgeAtMs = it },
        ),
    )

    // Slice 54: playback lifecycle/listener/timeline/PiP/auto-hide wiring now
    // lives in one runtime-effects host. VideoPlayerScreen still owns the UI
    // state; this helper owns the Compose side-effect cluster around the player.
    PlayerRuntimeEffects(
        receiverOwnsPlayback = owner != PlaybackDestination.LOCAL,
        context = context,
        activity = activity,
        scope = scope,
        player = exoPlayer,
        trackSelector = trackSelector,
        audioFxController = audioFxController,
        currentVideoPath = currentVideo.path,
        currentMediaType = currentMediaType,
        isStreamMedia = isStreamMedia,
        episodeList = episodeList,
        autoPlayEnabled = autoPlayEnabled && !nextEpisodeDismissed,
        errorRetryCount = playbackHealth.errorRetryCount,
        playbackEngineMode = playbackRecovery.engineMode,
        softwareFallbackAvailable = playbackRecovery.softwareFallbackAvailable,
        coreUi = coreUi,
        trackUi = trackUi,
        searchUi = searchUi,
        driftUi = driftUi,
        studioUi = studioUi,
        audioLanguageCheckedForPath = audioLanguageCheckedForPath,
        isDraggingSeekbar = chromeUi.isDraggingSeekbar,
        isBuffering = playbackHealth.isBuffering,
        showSeekPreview = gestureUi.showSeekPreview,
        previewPosition = gestureUi.previewPosition,
        duration = duration,
        previewReloadKey = gestureUi.previewReloadKey,
        droppedFrameNudgeCount = playbackHealth.droppedFrameNudgeCount,
        lastNudgeAtMs = playbackHealth.lastNudgeAtMs,
        isPlaying = isPlaying,
        showControls = chromeUi.showControls,
        showTopBar = chromeUi.showTopBar,
        controlsLocked = chromeUi.controlsLocked,
        lockButtonVisibleWhileLocked = chromeUi.lockButtonVisibleWhileLocked,
        showAudioSelector = chromeUi.showAudioSelector,
        showSpeedMenu = chromeUi.showSpeedMenu,
        showSleepMenu = chromeUi.showSleepMenu,
        showSrtBrowser = chromeUi.showSrtBrowser,
        menuTouchKey = menuTouchKey,
        brightnessGestureKey = chromeUi.brightnessGestureKey,
        volumeGestureKey = chromeUi.volumeGestureKey,
        showSubtitleDock = showSubtitleDock,
        showSubtitleBloom = showSubtitleBloom,
        showDualSubsWindow = showDualSubsWindow,
        onNextRequested = { playbackNavigationCoordinator.playNext() },
        onPreviousRequested = { playbackNavigationCoordinator.playPrevious() },
        onInitialBrightnessChanged = { chromeUi.brightnessPercent = it },
        onAudioLanguageCheckedForPathChanged = { audioLanguageCheckedForPath = it },
        onVideoDecoderCapabilityReportChanged = {
            playbackRecovery.updateVideoDecoderCapability(it)
        },
        onStreamInventoryChanged = {
            playbackRecovery.updateStreamInventory(it)
        },
        onFailureDiagnostic = {
            playbackRecovery.recordFailureDiagnostic(it)
        },
        onBufferingChanged = { playbackHealth.isBuffering = it },
        onErrorRetryCountChanged = { playbackHealth.errorRetryCount = it },
        onPlayerErrorMessageChanged = { playbackHealth.playerErrorMessage = it },
        onVideoEndedChanged = { ended ->
            if (!ended && isVideoEnded) {
                pendingNextEpisode = null
                showNextEpisodeOverlay = false
            }
            isVideoEnded = ended
        },
        onPlayingChanged = {
            isPlaying = it
            if (it) {
                playbackRecovery.confirmPlaybackStarted()
            }
        },
        onQueueNextEpisode = { next ->
            pendingNextEpisode = next
            nextEpisodeCountdown = 15
            showNextEpisodeOverlay = true
            chromeUi.showControls = true
            chromeUi.showTopBar = true
        },
        onAdvanceImmediately = { next ->
            playerRuntime.decoderSelector.engineMode = PlaybackEngineMode.HARDWARE
            playbackRecovery.resetForNewVideo()
            currentMediaType = next.type
            currentVideo = next.video
            onPlayNext(next)
        },
        onShowControlsAndTopBar = {
            chromeUi.showControls = true
            chromeUi.showTopBar = true
        },
        onRetryPlayback = { _, resumePosition ->
            replaySubtitlePreservingTiming(resumePosition)
        },
        onSoftwareFallbackRequested = { errorCode, resumePosition, subtitleUri ->
            playbackRecovery.requestSoftwareFallback(
                errorCode = errorCode,
                resumePositionMs = resumePosition,
                subtitleUri = subtitleUri,
            )
        },
        onPositionChanged = { position = it },
        onDurationChanged = { duration = it },
        onBufferingSpinnerChanged = { playbackHealth.showBufferingSpinner = it },
        onStuckBufferingChanged = { playbackHealth.stuckBufferingHint = it },
        onStallRecoveryOffered = { playbackHealth.stallRecoveryOffered = it },
        onDroppedFrameNudgeCountChanged = { playbackHealth.droppedFrameNudgeCount = it },
        onLastNudgeAtMsChanged = { playbackHealth.lastNudgeAtMs = it },
        onPreviewFramesChanged = { gestureUi.previewFrames = it },
        onPreviewBitmapChanged = { gestureUi.previewBitmap = it },
        onSeekPreviewLargeChanged = { gestureUi.isSeekPreviewLarge = it },
        onEnteredPip = { playerMenuCloseCoordinator.closeAll() },
        onHideControls = { chromeUi.showControls = false },
        onHideTopBar = { chromeUi.showTopBar = false },
        onHideLockedButton = { chromeUi.lockButtonVisibleWhileLocked = false },
        onHideAudioSelector = { chromeUi.showAudioSelector = false },
        onHideSpeedMenu = { chromeUi.showSpeedMenu = false },
        onHideSleepMenu = { chromeUi.showSleepMenu = false },
        onHideSrtBrowser = { chromeUi.showSrtBrowser = false },
        onHideBrightnessHud = { chromeUi.showBrightnessCircle = false },
        onHideVolumeHud = { chromeUi.showVolumeCircle = false },
        onHideSubtitleDock = { showSubtitleDock = false },
        onHideSubtitleBloom = {
            showSubtitleBloom = false
            studioCategory = null
        },
        onHideDualSubsWindow = { showDualSubsWindow = false },
    )

    // Slice 51: the subtitle runtime effect cluster now owns pending local
    // subtitle application, live appearance updates, sync/drift re-rendering,
    // restored Dual Subs re-apply, and the shared subtitle sync-tools
    // coordinator. The player keeps only the returned UI-facing handles.
    // Adaptive subtitle rendering must use the actual current window rather than
    // BoxWithConstraints values, because this runtime is created before the
    // player surface BoxWithConstraints below. LocalWindowInfo also follows
    // split-screen/freeform resizing.
    val subtitleWindowInfo = com.sole.cinevault.ui.responsive.rememberCineWindowSizeInfo()

    val subtitleRuntimeEffects = rememberPlayerSubtitleRuntimeEffects(
        context = context,
        scope = scope,
        exoPlayer = exoPlayer,
        trackSelector = trackSelector,
        currentVideoPath = currentVideo.path,
        availableWidthDp = subtitleWindowInfo.widthDp.value,
        availableHeightDp = subtitleWindowInfo.heightDp.value,
        pendingSrtUri = pendingSrtUri,
        dualSecondaryColorHex = dualSecondaryColorHex,
        movieSubtitleMemoryReady = movieSubtitleMemoryReady,
        restoredDualNeedsApply = restoredDualNeedsApply,
        coreUi = coreUi,
        trackUi = trackUi,
        autoSubtitleFetch = autoSubtitleFetch,
        appearanceUi = appearanceUi,
        studioUi = studioUi,
        dualUi = dualUi,
        driftUi = driftUi,
        onShowControls = { chromeUi.showControls = true },
        onClearPendingSrtUri = { pendingSrtUri = null },
        onRestoredDualApplied = { restoredDualNeedsApply = false },
        onPendingDualAiLanguageChanged = { pendingDualAiLanguage = it },
        playCurrentVideoWithSubtitle = { subtitleUri, resumePosition, isOriginalSubtitle ->
            playCurrentVideoWithSubtitle(
                subtitleUri = subtitleUri,
                resumePosition = resumePosition,
                isOriginalSubtitle = isOriginalSubtitle,
            )
        },
    )
    val subtitleSyncTools = subtitleRuntimeEffects.syncTools
    val isAssOrSsaFormat = subtitleRuntimeEffects.isAssOrSsaFormat

    // D9-1: Auto-Sync availability + coordinator wiring now live in a
    // responsibility-owned runtime instead of growing this screen further.
    val autoSyncRuntime = rememberPlayerAutoSyncRuntime(
        context = context,
        scope = scope,
        exoPlayer = exoPlayer,
        currentVideoPath = currentVideo.path,
        isStreamMedia = isStreamMedia,
        trackUi = trackUi,
        coreUi = coreUi,
        studioUi = studioUi,
        driftUi = driftUi,
        gestureUi = gestureUi,
        autoSyncStatus = autoSyncStatus,
        onAutoSyncStatusChanged = { autoSyncStatus = it },
        onAutoSyncSpeechTimelineChanged = { autoSyncSpeechTimeline = it },
    )
    val autoSyncAvailable = autoSyncRuntime.available
    val autoSyncCoordinator = autoSyncRuntime.coordinator

    // Slice 68: Speech-to-Subs / translation presentation state and generated
    // subtitle refresh state now live together in one per-video AI state holder.

    // Slice 52: generated subtitle / Speech-to-Subs / AI Translation runtime
    // orchestration now lives outside the giant player composable. The player
    // still owns the visible state values; the helper owns loading, coordinators,
    // pending Dual AI processing, job presentation, and AI-panel Back handling.
    val subtitleAiRuntime = rememberPlayerSubtitleAiRuntime(
        context = context,
        scope = scope,
        exoPlayer = exoPlayer,
        trackSelector = trackSelector,
        currentVideoPath = currentVideo.path,
        trackUi = trackUi,
        coreUi = coreUi,
        dualUi = dualUi,
        subtitleSyncTools = subtitleSyncTools,
        speechSubtitleStatus = subtitleAiUi.speechSubtitleStatus,
        onSpeechSubtitleStatusChanged = { subtitleAiUi.speechSubtitleStatus = it },
        subtitleTranslationStatus = subtitleAiUi.subtitleTranslationStatus,
        onSubtitleTranslationStatusChanged = { subtitleAiUi.subtitleTranslationStatus = it },
        pendingDualAiLanguage = pendingDualAiLanguage,
        onPendingDualAiLanguageChanged = { pendingDualAiLanguage = it },
        generatedSubtitleRefreshKey = subtitleAiUi.generatedSubtitleRefreshKey,
        onGeneratedSubtitleRefreshRequested = { subtitleAiUi.generatedSubtitleRefreshKey++ },
        onGeneratedSubtitleFilesLoaded = { subtitleAiUi.generatedSubtitleFiles = it },
        showSpeechSubtitlePanel = subtitleAiUi.showSpeechSubtitlePanel,
        showSubtitleTranslationPanel = subtitleAiUi.showSubtitleTranslationPanel,
        onShowSpeechSubtitlePanelChanged = { subtitleAiUi.showSpeechSubtitlePanel = it },
        onShowSubtitleTranslationPanelChanged = { subtitleAiUi.showSubtitleTranslationPanel = it },
        onTranslationSuccessLanguageChanged = { subtitleAiUi.translationSuccessLanguage = it },
        playCurrentVideoWithSubtitle = { uri, resumeAt ->
            playCurrentVideoWithSubtitle(
                uri,
                resumePosition = resumeAt,
                isOriginalSubtitle = true,
            )
        },
    )
    val generatedSubtitleOrchestrator = subtitleAiRuntime.generatedSubtitleOrchestrator
    val speechSubtitleCoordinator = subtitleAiRuntime.speechSubtitleCoordinator
    val subtitleTranslationCoordinator = subtitleAiRuntime.subtitleTranslationCoordinator
    val speechJobLabel = subtitleAiRuntime.speechJobLabel
    val speechJobProgress = subtitleAiRuntime.speechJobProgress
    val translationJobLabel = subtitleAiRuntime.translationJobLabel
    val translationJobProgress = subtitleAiRuntime.translationJobProgress

    val remoteKeyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var remoteKeysMenuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(remoteKeysMenuOpen, chromeUi.showControls) {
        // Take focus back for the remote once menus close or the controls hide,
        // but never while the controls are showing: then focus belongs to them.
        if (!remoteKeysMenuOpen && !chromeUi.showControls) runCatching { remoteKeyFocus.requestFocus() }
    }

    // Slice 69: downstream surfaces now consume the immutable
    // PlayerSurfaceLayout snapshot directly instead of unpacking 20+ aliases.

    // Slice 61: playlist navigation, Smart Segment runtime, credits-driven
    // next-episode triggering, and countdown completion now live together.
    val episodeRuntime = rememberPlayerEpisodeRuntime(
        allowAutoplay = autoPlayEnabled && !nextEpisodeDismissed && !castBusy && !dlnaOwnsControls,
        canAdvance = { !transport.remote && autoPlayEnabled && !nextEpisodeDismissed && showNextEpisodeOverlay &&
            pendingNextEpisode != null && exoPlayer.playerError == null },
        smartSegmentRepository = smartSegmentRepository,
        currentVideo = currentVideo,
        episodeList = episodeList,
        isCurrentTvShow = isCurrentTvShow,
        isRestrictedFolderMedia = isRestrictedFolderMedia,
        smartSegmentResult = smartSegmentResult,
        duration = duration,
        position = position,
        showNextEpisodeOverlay = showNextEpisodeOverlay,
        nextEpisodeDismissed = nextEpisodeDismissed,
        pendingNextEpisode = pendingNextEpisode,
        isPlaying = isPlaying,
        isVideoEnded = isVideoEnded,
        onSmartSegmentResultChanged = { smartSegmentResult = it },
        onPendingNextEpisodeChanged = { pendingNextEpisode = it },
        onNextEpisodeCountdownChanged = { nextEpisodeCountdown = it },
        onShowNextEpisodeOverlayChanged = { showNextEpisodeOverlay = it },
        onCurrentMediaTypeChanged = { currentMediaType = it },
        onCurrentVideoChanged = {
        playerRuntime.decoderSelector.engineMode = PlaybackEngineMode.HARDWARE
        playbackRecovery.resetForNewVideo()
        currentVideo = it
    },
        onPlayNext = onPlayNext,
    )
    val currentMeta = episodeRuntime.currentMeta
    val libraryRows = panelHost?.library?.value
    val livePictureMeta = remember(currentVideo.path, libraryRows, currentMeta) {
        val row = libraryRows?.firstOrNull { it.video.path == currentVideo.path }
        val episode = currentMeta?.takeIf { it.video.path == currentVideo.path }
        if (row?.genres.isNullOrEmpty() && !episode?.genres.isNullOrEmpty() &&
            (row?.tmdbId == null || row.tmdbId == episode?.tmdbId)) episode else row ?: episode
    }
    val picturePath = currentVideo.path
    val cachedPicture by produceState<VideoWithMetadata?>(null, picturePath, livePictureMeta, isStreamMedia) {
        value = null
        if (!isStreamMedia && (livePictureMeta?.genres.isNullOrEmpty() ||
                livePictureMeta?.originalLanguage.isNullOrBlank() || livePictureMeta?.metadataKeywords.isNullOrEmpty())) {
            value = withContext(Dispatchers.IO) {
                try {
                    val app = context.applicationContext
                    val row = LibraryCacheDatabase.getInstance(app).libraryCacheDao()
                        .videoForPlayback(picturePath)?.let {
                            com.google.gson.Gson().fromJson(it, VideoWithMetadata::class.java)
                        }?.takeIf { it.video?.path == picturePath }
                    val base = livePictureMeta ?: row ?: return@withContext null
                    val metadata = com.sole.cinevault.metadata.CachedVideoMetadataDatabase.getInstance(app)
                    val match = metadata.cachedVideoMetadataDao().getByPath(picturePath)
                    val id = base.tmdbId ?: row?.tmdbId ?: match?.tmdbId
                    val same = row?.takeIf { it.tmdbId == id && it.type == base.type }
                    val saved = match?.takeIf { it.tmdbId == id && it.type == base.type }
                    val extra = id?.let { metadata.animationMetadataDao().getByPath(picturePath) }
                        ?.takeIf { it.tmdbId == id && it.source == base.type }
                    base.copy(
                        tmdbId = id.takeIf { base.tmdbId != null || same != null || saved != null },
                        genres = base.genres.orEmpty().ifEmpty { same?.genres.orEmpty() }.ifEmpty { saved?.genres.orEmpty() },
                        originalLanguage = base.originalLanguage ?: same?.originalLanguage ?: extra?.originalLanguage,
                        metadataKeywords = base.metadataKeywords.orEmpty().ifEmpty { same?.metadataKeywords.orEmpty() }
                            .ifEmpty { extra?.keywords.orEmpty() },
                    )
                } catch (_: com.google.gson.JsonParseException) {
                    null
                } catch (_: android.database.sqlite.SQLiteException) {
                    null
                }
            }
        }
    }
    val pictureMeta = cachedPicture?.takeIf { it.video.path == picturePath &&
        (livePictureMeta?.tmdbId == null || livePictureMeta.tmdbId == it.tmdbId) } ?: livePictureMeta
    val mediaRecord = com.sole.cinevault.mediainfo.MediaInfoStore.records[picturePath]
    LaunchedEffect(pictureController, currentVideo.path, currentVideo.name, pictureMeta, mediaRecord, com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedRevision) {
        val verifiedRecord = mediaRecord?.takeIf { row ->
            !isStreamMedia && row.localRevision != null && withContext(Dispatchers.IO) {
                row.localRevision == com.sole.cinevault.mediainfo.MediaInspector.revision(picturePath)
            }
        }
        val evidence = com.sole.cinevault.picture.contentSnapshot(
            currentVideo.path, currentVideo.name, pictureMeta,
            verifiedRecord,
            com.sole.cinevault.glasses.stereo.StereoModePrefs.packingFor(picturePath),
        )
        val classification = evidence.editorial
        // Privacy-safe: counts and decision only, no file names, titles or paths.
        com.sole.cinevault.glasses.GlassesTrace.event(
            "picture snapshot=${evidence.version} inspected=${evidence.inspectedAt != null} packing=${evidence.layout?.kind} auto=${classification.content} confidence=${classification.confidence} source=${classification.source} " +
                "reason=\"${classification.reason}\" conflict=${classification.conflict != null} " +
                "metadata=${if (pictureMeta == null) "none" else if (pictureMeta === cachedPicture) "cache" else "library"} " +
                "matched=${pictureMeta?.tmdbId != null} stream=$isStreamMedia " +
                "genres=${pictureMeta?.genres.orEmpty().size} keywords=${pictureMeta?.metadataKeywords.orEmpty().size} " +
                "language=${!pictureMeta?.originalLanguage.isNullOrBlank()}")
        val episode = pictureMeta?.type.equals("tv", ignoreCase = true)
        val reference = com.sole.cinevault.picture.PictureReference(
            path = currentVideo.path,
            title = pictureMeta?.title?.takeIf { it.isNotBlank() } ?: currentVideo.name.substringBeforeLast('.'),
            detail = pictureMeta?.subtitle?.takeIf { it.isNotBlank() },
            // Cached library artwork only: episode still, else poster, else backdrop.
            artwork = (if (episode) pictureMeta?.episodeStill else null)
                ?: pictureMeta?.posterUrl ?: pictureMeta?.backdropUrl,
            seriesKey = pictureMeta?.tmdbId?.takeIf { episode && it > 0 }?.let { "tv$it" },
            filmKey = if (episode) null else com.sole.cinevault.picture.pictureFilmKey(pictureMeta?.tmdbId, currentVideo.name),
        )
        com.sole.cinevault.glasses.GlassesTrace.event(
            "picture reference artwork=${reference.artwork != null} episode=$episode series=${reference.seriesKey != null}")
        pictureController.bindVideo(currentVideo.path, classification, reference)
        // File size for the bitrate band, read off the UI thread (local files and SAF documents).
        val bytes = withContext(Dispatchers.IO) {
            com.sole.cinevault.picture.visual.VisualIdentity.read(
                context, currentVideo.path, com.sole.cinevault.picture.visual.PictureFrameLayout.FLAT, 0L).size
        }
        pictureController.setSourceFileBytes(currentVideo.path, bytes)
    }
    // Experimental (Settings › Quick switches): background visual check, local files only.
    com.sole.cinevault.picture.visual.PictureVisualAnalysisEffect(
        pictureController, exoPlayer, currentVideo.path, currentVideo.name, isStreamMedia)
    val activeSmartSegment = episodeRuntime.activeSmartSegment
    val exactSceneSegment = episodeRuntime.exactSceneSegment
    val creditsSegment = episodeRuntime.creditsSegment
    val showPrevNextButtons = episodeRuntime.showPrevNextButtons
    val hasNextVideo = episodeRuntime.hasNextVideo

    // Ended playback stays actionable until replay, navigation or autoplay.
    LaunchedEffect(isVideoEnded, chromeUi.showControls) {
        if (isVideoEnded) chromeUi.showControls = true
    }

    // A film flagged as having a scene after the credits but with no exact time: work out
    // a likely start from audio + subtitles and show it with a confidence percentage.
    PlayerFilmLoudnessEffect(
        scanner = filmLoudnessScanner,
        filePath = currentVideo.path,
        duration = duration,
        seed = currentVideo.path.hashCode()
    )

    PlayerSceneDetectionEffect(
        runner = sceneDetectionRunner,
        filePath = currentVideo.path,
        isTvEpisode = isCurrentTvShow,
        result = smartSegmentResult,
        position = position,
        duration = duration,
        subtitleUri = trackUi.originalUri,
        onResult = { smartSegmentResult = it }
    )

    com.sole.cinevault.glasses.PlayerOutput.Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onKeyEvent { event ->
                if (event.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onKeyEvent false
                val code = event.nativeKeyEvent.keyCode
                if (dlnaOwnsControls && (code == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
                    code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN ||
                    code == android.view.KeyEvent.KEYCODE_VOLUME_MUTE)) {
                    if (code == android.view.KeyEvent.KEYCODE_VOLUME_MUTE) {
                        dlnaReceiverAudio?.muted?.let { muted -> dlnaOwner.setMute(!muted) { } }
                    } else {
                        dlnaReceiverAudio?.volume?.let { volume ->
                            val target = (volume + if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP) 5 else -5).coerceIn(0, 100)
                            dlnaOwner.setVolume(target) { accepted ->
                                if (accepted) chromeUi.showVolumeCircle = true
                            }
                        }
                    }
                    return@onKeyEvent true
                }
                when (remoteKeyAction(code, chromeUi.showControls, remoteKeysMenuOpen)) {
                    RemoteKeyAction.TOGGLE_PLAY -> {
                        if (dlnaOwnsControls) {
                            when (dlnaReceiverStatus) {
                                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING -> dlnaOwner.pause { }
                                com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PAUSED -> dlnaOwner.play { }
                                else -> Unit
                            }
                        } else if (castOwnsPlayback) {
                            when (castReceiver?.status) {
                                com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PLAYING -> castOwner.remotePause()
                                com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PAUSED -> castOwner.remotePlay()
                                else -> Unit
                            }
                        } else if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        true
                    }
                    RemoteKeyAction.PLAY -> { if (dlnaOwnsControls) dlnaOwner.play { } else if (castOwnsPlayback) castOwner.remotePlay() else exoPlayer.play(); true }
                    RemoteKeyAction.PAUSE -> { if (dlnaOwnsControls) dlnaOwner.pause { } else if (castOwnsPlayback) castOwner.remotePause() else exoPlayer.pause(); true }
                    RemoteKeyAction.SEEK_BACK, RemoteKeyAction.SEEK_FORWARD -> {
                        val sign = if (remoteKeyAction(code, chromeUi.showControls, remoteKeysMenuOpen) ==
                            RemoteKeyAction.SEEK_BACK) -1L else 1L
                        if (dlnaOwnsControls) {
                            dlnaReceiverPosition?.let { remote ->
                                remote.durationMs?.takeIf { it > 0L }?.let { total ->
                                    dlnaOwner.seek(seekTargetMs(remote.positionMs, total, sign * remoteSeekStepMs(code))) { }
                                }
                            }
                        } else if (castOwnsPlayback) {
                            castReceiver?.let { remote ->
                                castOwner.remoteSeek(seekTargetMs(remote.positionMs, remote.durationMs ?: 0L, sign * remoteSeekStepMs(code)))
                            }
                        } else exoPlayer.seekTo(
                            seekTargetMs(
                                exoPlayer.currentPosition,
                                exoPlayer.duration.coerceAtLeast(0L),
                                sign * remoteSeekStepMs(code),
                            )
                        )
                        true
                    }
                    RemoteKeyAction.SHOW_CONTROLS -> { chromeUi.showControls = true; true }
                    RemoteKeyAction.NONE -> false
                }
            }
            .focusRequester(remoteKeyFocus)
            .focusable()
    ) {
        // Captured as plain local vals (not referenced as the implicit
        // BoxWithConstraintsScope receiver) specifically so they can be
        // used unambiguously from inside further-nested Box {} scopes
        // later in this composable (e.g. AutoSyncFloatingIndicator's
        // wrapping Box) — Kotlin's implicit-receiver resolution can
        // become ambiguous once there's more than one Box-like receiver
        // in scope at a given point, even though maxWidth/maxHeight are
        // only actually defined on this outer one.
        val playerMaxWidth = maxWidth
        val playerMaxHeight = maxHeight
        val playerLayout = calculatePlayerSurfaceLayout(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            videoWidth = exoPlayer.videoSize.width,
            videoHeight = exoPlayer.videoSize.height,
            pixelWidthHeightRatio = exoPlayer.videoSize.pixelWidthHeightRatio,
            density = LocalDensity.current,
        )
        // Slice 65: display-profile selection, per-movie subtitle memory
        // effects and subtitle-reset wiring now live in one display runtime.
        val subtitleResetCoordinator = rememberPlayerSubtitleDisplayRuntime(
            context = context,
            externalDisplayConnected = externalDisplay.isConnected,
            isSmallPhone = playerLayout.isSmallPhone,
            isLandscape = playerLayout.isLandscape,
            videoPath = currentVideo.path,
            movieSubtitleMemoryReady = movieSubtitleMemoryReady,
            coreUi = coreUi,
            trackUi = trackUi,
            dualUi = dualUi,
            appearanceUi = appearanceUi,
            driftUi = driftUi,
            dualSecondaryColorHex = dualSecondaryColorHex,
            setAudioSyncMs = { audioSyncMs = it },
            setShowControls = { chromeUi.showControls = it },
            incrementMenuTouchKey = { studioUi.menuTouchKey++ },
        )

        // On a phone an open window takes the place of the transport bar (upright) or of all pills (sideways).
        val windowTakeover = if (chromeUi.showAudioSelector || showAudioFxDashboard || PlayerConnectUi.visible ||
            chromeUi.showSpeedMenu || chromeUi.showSleepMenu || pictureController.stereoOpen || pictureController.panelOpen || GlassesPanelState.open != null)
            LumenPlacer.takeover(playerMaxWidth.value, playerMaxHeight.value,
                com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
                    com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY)
            else LumenTakeover.NONE
        // With a window along the bottom of an upright phone, the film moves up into the free space.
        val filmLift by androidx.compose.animation.core.animateFloatAsState(
            if (windowTakeover == LumenTakeover.TRANSPORT && gestureUi.screenFit in setOf(
                    com.sole.cinevault.glasses.display.ScreenFit.AUTO, com.sole.cinevault.glasses.display.ScreenFit.ORIGINAL))
                playerLayout.screenHeightPx * 0.23f else 0f, label = "filmLift")

        PlayerVideoSurface(
            player = exoPlayer,
            externalDisplayActive = glasses.isActive,
            screenFit = gestureUi.screenFit,
            videoScale = gestureUi.videoScale,
            videoOffsetX = gestureUi.videoOffsetX,
            videoOffsetY = gestureUi.videoOffsetY - filmLift,
            onPlayerViewChanged = { pv ->
                localPlayerView = pv
                studioUi.playerView = pv
            },
            onResizeModeChanged = { _ -> },
            onOutputSurfaceSizeChanged = { width, height ->
                pictureController.updateOutputSurfaceSize(width, height)
            },
        )

        com.sole.cinevault.glasses.capture.BindCapture(localPlayerView, exoPlayer, currentVideo.path,
            activity?.window, localScreen = !glasses.isActive)
        if (!glasses.isActive) {
            val capture = com.sole.cinevault.glasses.capture.GlassesCapture
            if (!capture.open && (capture.active != null || capture.tracing)) {
                androidx.compose.material3.TextButton(onClick = { capture.open = true }) {
                    androidx.compose.material3.Text(capture.indicator, color = Color.Red)
                }
            }
        }
        if (glasses.isActive) {
            // Nested menu BackHandlers registered later get first refusal.
            BackHandler { latestOnBack() }

            com.sole.cinevault.glasses.BindFilmPad(audioManager, chromeUi.showControls) {
                chromeUi.isDraggingSeekbar = false
                gestureUi.showSeekPreview = false
            }
            val light = com.sole.cinevault.glasses.PlayerOutput.light
            if (light < 1f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - light)))
        }

        val transientUiSnapshot = playerTransientUiSnapshot(
            audioSelector = chromeUi.showAudioSelector,
            audioFxDashboard = showAudioFxDashboard,
            connectWindow = PlayerConnectUi.visible,
            subtitleSettings = coreUi.showSettings,
            trackSelector = trackUi.showSelector,
            subtitleSearch = searchUi.showSearch,
            driftDialog = driftUi.showDialog,
            appearanceStudio = coreUi.showAppearanceStudio,
            dialogueSyncArmed = coreUi.dialogueSyncArmed,
            subtitleDock = showSubtitleDock,
            subtitleBloom = showSubtitleBloom,
            dualSubsWindow = showDualSubsWindow,
            subtitleBehaviourWindow = showSubtitleBehaviourWindow,
            speechSubtitlePanel = subtitleAiUi.showSpeechSubtitlePanel,
            subtitleTranslationPanel = subtitleAiUi.showSubtitleTranslationPanel,
            speedMenu = chromeUi.showSpeedMenu,
            sleepMenu = chromeUi.showSleepMenu,
            srtBrowser = chromeUi.showSrtBrowser,
        ).copy(stereoWindow = pictureController.stereoOpen, glassesPanel = GlassesPanelState.open != null)
        LaunchedEffect(chromeUi.showControls) { if (!chromeUi.showControls) PlayerRailState.close() }
        DisposableEffect(Unit) {
            onDispose {
                PlayerRailState.close()
                GlassesPanelState.open = null
                LumenRailState.onClose = null
            }
        }
        BackHandler(enabled = PlayerRailState.anyOpen && chromeUi.showControls) { PlayerRailState.close() }
        val panelVisible = transientUiSnapshot.needsDismissLayer || hwInfoOpen || pictureController.panelOpen
        BackHandler(enabled = panelVisible && !subtitleAiUi.showSpeechSubtitlePanel &&
            !subtitleAiUi.showSubtitleTranslationPanel) { playerMenuCloseCoordinator.closeAll() }
        SideEffect { remoteKeysMenuOpen = panelVisible }
        if (glasses.isActive) SideEffect {
            com.sole.cinevault.glasses.PlayerOutput.panelOpen = panelVisible ||
                (panelHost?.audioOpen == true && panelHost.outputProjected)
        }
        LaunchedEffect(panelVisible, pictureController.panelOpen, showAudioFxDashboard) {
            com.sole.cinevault.glasses.GlassesTrace.event(
                "studio panel=$panelVisible picture=${pictureController.panelOpen} audio=$showAudioFxDashboard glasses=${glasses.isActive}")
        }

        val nodEnabled = com.sole.cinevault.glasses.LocalAppGlassesSession.current?.nodEnabled == true &&
            glasses.isActive && !castBusy && !dlnaOwnsControls
        val nod = remember(nodEnabled, currentVideo.path) { com.sole.cinevault.glasses.DoubleNod() }
        rememberHeadGestureDetector(enabled = nodEnabled) { gesture ->
            if (gesture == HeadGesture.NOD && !transport.remote && nod.accept(android.os.SystemClock.elapsedRealtime())) {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            }
        }

        // Tell the rest of the app which screen (tablet or glasses) is showing this player.
        val playerRenderDestination = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current
        DisposableEffect(playerRenderDestination) {
            val onGlasses = playerRenderDestination ==
                com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY
            if (onGlasses) {
                // Zoom belongs to one film. An old saved zoom (for example 90%) would shrink
                // every new film and push the controls out beside the picture.
                // The viewport belongs to the display profile, not to a transient surface.
                com.sole.cinevault.glasses.GlassesFilmOwner.externalShowsPlayer = true
            } else {
                com.sole.cinevault.glasses.GlassesFilmOwner.hostShowsPlayer = true
            }
            onDispose {
                if (onGlasses) {
                    com.sole.cinevault.glasses.GlassesFilmOwner.externalShowsPlayer = false
                    ExternalPlayerHudState.reset()
                } else {
                    com.sole.cinevault.glasses.GlassesFilmOwner.hostShowsPlayer = false
                }
            }
        }

        // Let the glasses controls drive this player screen (back, next/previous, subtitles).
        val latestPlayNext by rememberUpdatedState { if (!transport.episode(1)) playbackNavigationCoordinator.playNext() }
        val latestPlayPrevious by rememberUpdatedState { if (!transport.episode(-1)) playbackNavigationCoordinator.playPrevious() }
        DisposableEffect(Unit) {
            ExternalPlayerCommands.back = { latestOnBack() }
            ExternalPlayerCommands.next = { latestPlayNext() }
            ExternalPlayerCommands.previous = { latestPlayPrevious() }
            ExternalPlayerCommands.setSubtitles = { coreUi.subtitlesEnabled = it }
            onDispose { ExternalPlayerCommands.clear() }
        }
        SideEffect {
            ExternalPlayerCommands.hasEpisodes = showPrevNextButtons
            ExternalPlayerCommands.subtitlesOn = coreUi.subtitlesEnabled
        }
        LaunchedEffect(ExternalPlayerHudState.hideRequested) {
            if (glasses.isActive && ExternalPlayerHudState.hideRequested != 0L) {
                ExternalPlayerHudState.hideRequested = 0L
                chromeUi.showControls = false
                chromeUi.showTopBar = false
            }
        }

        // Keep the glasses status bar in step with the tablet's controls and the film title.
        SideEffect {
            ExternalPlayerHudState.controlsVisible = glasses.isActive && chromeUi.showControls
            ExternalPlayerHudState.title = currentVideo.name.substringBeforeLast('.')
        }

        PlayerPlaybackGestureLayer(
            dlnaActive = dlnaOwnsControls,
            dlnaVolume = dlnaReceiverAudio?.volume,
            onDlnaVolume = { target ->
                if (!dlnaOwner.setVolume(target) { accepted ->
                    if (accepted) chromeUi.showVolumeCircle = true
                    else Toast.makeText(context, "TV volume command failed", Toast.LENGTH_SHORT).show()
                }) Toast.makeText(context, "TV volume unavailable or busy", Toast.LENGTH_SHORT).show()
            },
            onDlnaSeekBy = { delta ->
                val remote = dlnaReceiverPosition
                val total = remote?.durationMs
                if (remote == null || total == null || total <= 0L ||
                    !dlnaOwner.seek(seekTargetMs(remote.positionMs, total, delta)) { success ->
                        if (!success) Toast.makeText(context, "TV seek not confirmed", Toast.LENGTH_SHORT).show()
                    }) Toast.makeText(context, "TV seek unavailable or busy", Toast.LENGTH_SHORT).show()
            },
            onDlnaToggle = {
                when (dlnaReceiverStatus) {
                    com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING -> dlnaOwner.pause { }
                    com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PAUSED -> dlnaOwner.play { }
                    else -> Unit
                }
            },
            castOwner = castOwner,
            castActive = castOwnsPlayback,
            castReceiver = castReceiver,
            context = context,
            activity = activity,
            player = exoPlayer,
            audioManager = audioManager,
            externalDisplayActive = false,
            currentVideoPath = currentVideo.path,
            episodeList = episodeList,
            isLandscape = playerLayout.isLandscape,
            canChangeEpisode = showPrevNextButtons,
            previewFrames = gestureUi.previewFrames,
            previewPosition = gestureUi.previewPosition,
            previewBitmap = gestureUi.previewBitmap,
            brightnessPercent = chromeUi.brightnessPercent,
            volumePercent = chromeUi.volumePercent,
            videoScale = gestureUi.videoScale,
            videoOffsetX = gestureUi.videoOffsetX,
            videoOffsetY = gestureUi.videoOffsetY,
            screenWidthPx = playerLayout.screenWidthPx,
            screenHeightPx = playerLayout.screenHeightPx,
            showControls = chromeUi.showControls,
            transientUi = transientUiSnapshot,
            onDismissTransientUi = { playerMenuCloseCoordinator.closeAll() },
            playbackNavigationCoordinator = playbackNavigationCoordinator,
            onDraggingSeekbarChanged = { chromeUi.isDraggingSeekbar = it },
            onPreviewPositionChanged = { gestureUi.previewPosition = it },
            onPreviewBitmapChanged = { gestureUi.previewBitmap = it },
            onPositionChanged = { position = it },
            onBrightnessPercentChanged = { chromeUi.brightnessPercent = it },
            onVolumePercentChanged = { chromeUi.volumePercent = it },
            onShowBrightnessCircleChanged = { chromeUi.showBrightnessCircle = it },
            onShowVolumeCircleChanged = { chromeUi.showVolumeCircle = it },
            onVideoTransformChanged = { scaleValue, offsetX, offsetY ->
                gestureUi.videoScale = scaleValue
                gestureUi.videoOffsetX = offsetX
                gestureUi.videoOffsetY = offsetY
            },
            onZoomModeToggle = { gestureUi.isZoomMode = !gestureUi.isZoomMode },
            onShowControlsChanged = { chromeUi.showControls = it },
            onShowTopBarChanged = { chromeUi.showTopBar = it },
            onGestureEnd = {
                chromeUi.brightnessGestureKey++
                chromeUi.volumeGestureKey++
            },
            // Halo dispatches directly into the projected controls.
            externalControlsVisible = { chromeUi.showControls },
            externalShowTouchPulse = {},
            externalClickPointer = { false },
            externalShowControls = {
                chromeUi.showControls = true
                chromeUi.showTopBar = true
            },
            externalHideControls = {
                chromeUi.showControls = false
                chromeUi.showTopBar = false
            },
            externalShowGestureHud = { label, value, progress ->
                ExternalPlayerHudState.showGesture(label, value, progress)
            },
            externalUpdateSeekPreview = { bitmap, positionMs, visible ->
                ExternalPlayerHudState.seekPreviewBitmap = bitmap
                ExternalPlayerHudState.seekPreviewMs = positionMs
                ExternalPlayerHudState.seekPreviewVisible = visible
            },
            externalMovePointer = { _, _ -> },
            externalApplyViewportTransform = { zoom, panX, panY ->
                ExternalViewportSessionState.applyGesture(
                    zoom = zoom,
                    panX = panX,
                    panY = panY,
                )
            },
            externalEnterTabletStandby = {},
            disableGlassesSession = {
                glasses.disableSession()
            },
        )

        // Slice 64: auxiliary playback surfaces are now hosted together:
        // subtitle gestures, transient playback/status overlays and speed/sleep menus.
        PlayerAuxiliarySurfaces(
            player = exoPlayer,
            haptics = haptics,
            isStreamMedia = isStreamMedia,
            bottomDockPadding = playerLayout.bottomDockPadding,
            playButtonSize = playerLayout.playButton,
            coreUi = coreUi,
            appearanceUi = appearanceUi,
            studioUi = studioUi,
            isLandscape = playerLayout.isLandscape,
            hudSize = playerLayout.hudSize,
            showBrightnessCircle = chromeUi.showBrightnessCircle,
            brightnessPercent = chromeUi.brightnessPercent,
            showVolumeCircle = chromeUi.showVolumeCircle && (!dlnaOwnsControls || dlnaReceiverAudio?.volume != null),
            volumePercent = if (dlnaOwnsControls) dlnaReceiverAudio?.volume ?: 0 else if (castOwnsPlayback) castReceiver?.volume?.let { (it * 100).toInt() } ?: 0 else chromeUi.volumePercent,
            edgeSwipeHint = gestureUi.edgeSwipeHint,
            showGlassesConnectedHint = showGlassesConnectedHint,
            showBufferingSpinner = playbackHealth.showBufferingSpinner,
            stuckBufferingHint = playbackHealth.stuckBufferingHint,
            stallRecoveryOffered = playbackHealth.stallRecoveryOffered,
            onStallRetry = {
                // Explicit Retry: same player, same spot, the user's request to play.
                playbackHealth.stallRecoveryOffered = false
                val at = exoPlayer.currentPosition
                com.sole.cinevault.glasses.GlassesTrace.event("buffering recovery retry=user positionMs=$at")
                exoPlayer.stop()
                exoPlayer.prepare()
                exoPlayer.seekTo(at)
                exoPlayer.play()
            },
            playerErrorMessage = playbackHealth.playerErrorMessage,
            sleepTimerActive = sleepTimerActive,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            translationSuccessLanguage = subtitleAiUi.translationSuccessLanguage,
            translationSuccessBottomPadding = playerLayout.bottomDockPadding + playerLayout.playButton + 26.dp,
            showSpeedMenu = chromeUi.showSpeedMenu,
            showSleepMenu = chromeUi.showSleepMenu,
            playbackSpeed = playbackSpeed,
            sleepTimerMinutes = sleepTimerMinutes,
            topClusterPaddingTop = playerLayout.topClusterPaddingTop,
            clusterHeightPx = clusterHeightPx,
            sidePadding = playerLayout.sidePadding,
            smallMenuWidth = playerLayout.smallMenuWidth,
            smallMenuMaxHeight = playerLayout.smallMenuMaxHeight,
            onShowControls = { chromeUi.showControls = true },
            onBack = onBack,
            retryWithoutFx = (audioFxController.bypassed || audioFxController.enabled) &&
                exoPlayer.playerError?.let { it.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                    attributePlaybackFailure(it).isAudioRendererFailure } == true,
            onRetry = {
                playbackHealth.errorRetryCount = 0
                val error = exoPlayer.playerError
                if (exoPlayer.receiverTransport()?.remote == true) return@PlayerAuxiliarySurfaces
                if (error != null &&
                    (audioFxController.bypassed || audioFxController.enabled) &&
                    (error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                        attributePlaybackFailure(error).isAudioRendererFailure)) {
                    audioFxController.bypass("manual_retry")
                    playbackHealth.playerErrorMessage = null
                    exoPlayer.prepare()
                } else replaySubtitlePreservingTiming(retryCheckpoint(position, error))
            },
            onSpeedSelected = { playerSessionActionsCoordinator.setPlaybackSpeed(it) },
            onDismissSpeedMenu = { chromeUi.showSpeedMenu = false },
            onSleepSelected = { playerSessionActionsCoordinator.setSleepTimer(it) },
            onDismissSleepMenu = { chromeUi.showSleepMenu = false },
        )

        // Slice 57: local/audio track popups, quick subtitle controls, track
        // selector, acquisition flow, drift sync and appearance studio now live
        // in one subtitle selection/acquisition presentation host.
        PlayerTransientDismissLayer(
            visible = transientUiSnapshot.needsDismissLayer,
            onDismiss = {
                playerMenuCloseCoordinator.closeAll()
                chromeUi.showControls = true
                chromeUi.showTopBar = true
            },
        )

        // Speed / Sleep menus: above the dismiss layer so they can be tapped and scrolled.
        val stereoSecondaryMenus =
            com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
                com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY &&
                com.sole.cinevault.glasses.display.GlassesDisplay3d.active &&
                ExternalPlayerHudState.perEyeHud
        LaunchedEffect(stereoSecondaryMenus, chromeUi.showControls, showSubtitleDock) {
            if (stereoSecondaryMenus) com.sole.cinevault.glasses.GlassesTrace.event(
                "HUD bounds=0..${playerMaxWidth / 2} rightOrigin=${playerMaxWidth / 2} controls=${chromeUi.showControls} subtitles=$showSubtitleDock")
        }
        val secondaryMenus: @Composable () -> Unit = {
            PlayerSpeedAndSleepMenus(
                showSpeedMenu = chromeUi.showSpeedMenu,
                showSleepMenu = chromeUi.showSleepMenu,
                playbackSpeed = playbackSpeed,
                sleepTimerMinutes = sleepTimerMinutes,
                isLandscape = playerLayout.isLandscape,
                railBottomInset = playerLayout.bottomDockPadding + playerLayout.playButton + 64.dp,
                onSpeedSelected = { playerSessionActionsCoordinator.setPlaybackSpeed(it) },
                onDismissSpeedMenu = { chromeUi.showSpeedMenu = false },
                onSleepSelected = { playerSessionActionsCoordinator.setSleepTimer(it) },
                onDismissSleepMenu = { chromeUi.showSleepMenu = false },
            )

            PlayerSubtitleSelectionAndAcquisitionSurfaces(
                context = context,
                player = exoPlayer,
                trackSelector = trackSelector,
                videoPath = currentVideo.path,
                canDownloadExternalSubtitles = canDownloadExternalSubtitles,
                pendingDeletePaths = pendingDeletePaths,
                generatedSubtitleFiles = subtitleAiUi.generatedSubtitleFiles,
                showSrtBrowser = chromeUi.showSrtBrowser,
                showAudioSelector = chromeUi.showAudioSelector,
                audioSyncMs = audioSyncMs,
                popupBottomPadding = playerLayout.popupBottomPadding,
                srtPopupWidth = playerLayout.srtPopupWidth,
                srtPopupMaxHeight = playerLayout.srtPopupMaxHeight,
                audioPopupWidth = playerLayout.audioPopupWidth,
                subtitlePopupWidth = playerLayout.subtitlePopupWidth,
                trackStudioWidth = playerLayout.trackStudioWidth,
                trackSelectorWidth = playerLayout.trackSelectorWidth,
                trackStudioMaxHeight = playerLayout.trackStudioMaxHeight,
                styleStudioWidth = playerLayout.styleStudioWidth,
                styleStudioMaxHeight = playerLayout.styleStudioMaxHeight,
                studioFrameInset = playerLayout.studioFrameInset,
                visibleMovieWidth = playerLayout.visibleMovieWidth,
                containerWidth = maxWidth,
                containerHeight = maxHeight,
                isLandscape = playerLayout.isLandscape,
                isCompactLandscape = playerLayout.isCompactLandscape,
                screenWidthPx = playerLayout.screenWidthPx,
                density = LocalDensity.current,
                subtitleIconCenterX = subIconX,
                audioIconCenterX = audioIconX,
                duration = duration,
                position = position,
                isAssOrSsaFormat = isAssOrSsaFormat,
                coreUi = coreUi,
                trackUi = trackUi,
                searchUi = searchUi,
                driftUi = driftUi,
                studioUi = studioUi,
                appearanceUi = appearanceUi,
                trackSelectorManageMode = trackSelectorManageMode,
                subtitleSearchCoordinator = subtitleSearchCoordinator,
                subtitleDeletionCoordinator = subtitleDeletionCoordinator,
                subtitleResetCoordinator = subtitleResetCoordinator,
                subtitleSyncTools = subtitleSyncTools,
                onPendingSrtUriChanged = { pendingSrtUri = it },
                onShowSrtBrowserChanged = { chromeUi.showSrtBrowser = it },
                onShowAudioSelectorChanged = {
                    if (it && transport.remote) PlayerConnectUi.visible = true else chromeUi.showAudioSelector = it
                },
                onAudioSyncMsChanged = { audioSyncMs = it },
                onAudioMenuInteraction = { menuTouchKey++ },
                onShowControlsChanged = { chromeUi.showControls = it },
                onShowTopBarChanged = { chromeUi.showTopBar = it },
                onShowSubtitleBloomChanged = { if (it) showSubtitleDock = true else showSubtitleBloom = false },
                onStudioCategoryChanged = { studioCategory = it },
                onLaunchSrtPicker = subtitleFileRuntime.launchSrtPicker,
            )
        }
        if (stereoSecondaryMenus) {
            com.sole.cinevault.glasses.display.ExternalFlatControlsLayer(duplicateEyes = true, content = secondaryMenus)
        } else {
            secondaryMenus()
        }

        // Slice 59: visibility policy, top chrome, transient status pills,
        // and the transport/seek host are now one cohesive player-chrome surface.
        PlayerMainControlsChrome(
            cueView = transportCueView(if (com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
                com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY)
                com.sole.cinevault.glasses.display.ExternalPlayerViewRegistry.playerView
            else studioUi.playerView),
            onDlnaSeek = if (dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) {
                { target ->
                    val accepted = dlnaOwner.seek(target) { success ->
                        if (!success) android.widget.Toast.makeText(context, "TV seek rejected", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    if (!accepted) android.widget.Toast.makeText(context, "TV seek unavailable", android.widget.Toast.LENGTH_SHORT).show()
                }
            } else null,
            onDlnaPlayPause = if (dlnaPreparing || dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING ||
                dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) {
                {
                    if (dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) {
                        when (dlnaReceiverStatus) {
                            com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING -> dlnaOwner.pause { }
                            com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PAUSED -> dlnaOwner.play { }
                            else -> Unit
                        }
                    }
                    Unit
                }
            } else null,
            dlnaPhase = if (dlnaPreparing && dlnaPhase != com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING)
                com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING else dlnaPhase,
            dlnaStatus = dlnaReceiverStatus,
            castOwner = castOwner,
            castActive = castOwnsPlayback,
            context = context,
            activity = activity,
            player = exoPlayer,
            haptics = haptics,
            currentMeta = if (castOwnsPlayback && castMovie?.path != currentVideo.path) null else currentMeta,
            currentTitle = if (castOwnsPlayback) castMovie?.title ?: currentVideo.name else if (isStreamMedia) currentVideo.name else cleanVideoTitle(currentVideo.path),
            currentVideoPath = currentVideo.path,
            isStreamMedia = isStreamMedia,
            isCurrentTvShow = isCurrentTvShow,
            isLandscape = playerLayout.isLandscape,
            isZoomMode = gestureUi.isZoomMode,
            screenFit = gestureUi.screenFit,
            onScreenFit = { gestureUi.screenFit = it },
            takeover = windowTakeover,
            audioFxActive = showAudioFxDashboard,
            onLockClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                chromeUi.controlsLocked = true
                chromeUi.lockButtonVisibleWhileLocked = true
                chromeUi.showControls = false
                chromeUi.showTopBar = false
            },
            showControls = chromeUi.showControls,
            isDraggingSeekbar = chromeUi.isDraggingSeekbar,
            isDraggingSeekbarNow = { chromeUi.isDraggingSeekbar },
            showAudioSelector = chromeUi.showAudioSelector,
            showSpeedMenu = chromeUi.showSpeedMenu,
            showSleepMenu = chromeUi.showSleepMenu,
            showSrtBrowser = chromeUi.showSrtBrowser,
            showSeekPreview = gestureUi.showSeekPreview,
            subtitleSettingsVisible = coreUi.showSettings,
            trackSelectorVisible = trackUi.showSelector,
            subtitleSearchVisible = searchUi.showSearch,
            driftDialogVisible = driftUi.showDialog,
            appearanceStudioVisible = coreUi.showAppearanceStudio,
            dialogueSyncArmed = coreUi.dialogueSyncArmed,
            showSubtitleDock = showSubtitleDock,
            showSubtitleBloom = showSubtitleBloom,
            showDualSubsWindow = showDualSubsWindow,
            showSubtitleBehaviourWindow = showSubtitleBehaviourWindow,
            showSpeechSubtitlePanel = subtitleAiUi.showSpeechSubtitlePanel,
            showSubtitleTranslationPanel = subtitleAiUi.showSubtitleTranslationPanel,
            externalDisplayActive = false,
            autoSubtitleStatus = autoSubtitleFetch.status,
            playbackSpeed = playbackSpeed,
            sleepTimerActive = sleepTimerActive,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepTimerMinutes = sleepTimerMinutes,
            topClusterPaddingTop = playerLayout.topClusterPaddingTop,
            sidePadding = playerLayout.sidePadding,
            topIconSize = playerLayout.topIconSize,
            showNextEpisodeOverlay = showNextEpisodeOverlay,
            pendingNextEpisode = pendingNextEpisode,
            nextEpisodeCountdown = nextEpisodeCountdown,
            activeSmartSegment = activeSmartSegment,
            exactSceneSegment = exactSceneSegment,
            creditsSegment = creditsSegment,
            smartSegmentResult = smartSegmentResult,
            position = if (dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) dlnaReceiverPosition?.positionMs ?: -1L else if (castOwnsPlayback) castReceiver?.positionMs ?: 0L else position,
            duration = if (dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) dlnaReceiverPosition?.durationMs ?: 0L else if (castOwnsPlayback) castReceiver?.durationMs ?: 0L else duration,
            previewBitmap = gestureUi.previewBitmap,
            previewPosition = gestureUi.previewPosition,
            getPreviewPosition = { gestureUi.previewPosition },
            isSeekPreviewLarge = gestureUi.isSeekPreviewLarge,
            previewFrames = gestureUi.previewFrames,
            bottomDockPadding = playerLayout.bottomDockPadding,
            seekBottomPadding = playerLayout.seekBottomPadding,
            scale = playerLayout.scale,
            smallButton = playerLayout.smallButton,
            playButton = playerLayout.playButton,
            isPlaying = if (dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) dlnaReceiverStatus == com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING else if (castOwnsPlayback) castReceiver?.status == com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PLAYING else isPlaying,
            isVideoEnded = if (castOwnsPlayback) castFinishedMovie != null else !dlnaOwnsControls && isVideoEnded,
            showPrevNextButtons = if (castOwnsPlayback) episodeList.any { java.io.File(it.video.path).absolutePath == castMovie?.path } && episodeList.size > 1 else showPrevNextButtons,
            hasNextVideo = if (castOwnsPlayback) episodeList.indexOfFirst { java.io.File(it.video.path).absolutePath == castMovie?.path }.let { it >= 0 && it < episodeList.lastIndex } else hasNextVideo,
            hasCastPrevious = castOwnsPlayback && episodeList.indexOfFirst { java.io.File(it.video.path).absolutePath == castMovie?.path } > 0,
            onCastPrevious = {
                castOwner.navigateEpisode(episodeList.map { it.video.path }, -1) { success ->
                    if (!success) android.widget.Toast.makeText(context, "Previous episode is unavailable in the current Cast sharing scope.", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onCastNext = {
                castOwner.navigateEpisode(episodeList.map { it.video.path }, 1) { success ->
                    if (!success) android.widget.Toast.makeText(context, "Next episode is unavailable in the current Cast sharing scope.", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            autoPlayEnabled = autoPlayEnabled,
            diagnostics = playbackRecovery.playbackDiagnosticsSnapshot,
            hwLabel = when (playbackRecovery.activeVideoDecoderStatus.kind) {
                ActiveVideoDecoderKind.HARDWARE -> "HW VIDEO"
                ActiveVideoDecoderKind.SOFTWARE -> "SW VIDEO"
                ActiveVideoDecoderKind.UNKNOWN -> "INFO"
            },
            hwNeedsAttention = shouldShowPlaybackStatusPill(playbackRecovery.playbackDiagnosticsSnapshot),
            hwSoftware = playbackRecovery.activeVideoDecoderStatus.kind == ActiveVideoDecoderKind.SOFTWARE,
            onHwClick = {
                val opening = !hwInfoOpen
                playerMenuCloseCoordinator.closeAll()
                hwInfoOpen = opening
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "video info=$hwInfoOpen state=${exoPlayer.playbackState} surface=${localPlayerView?.isAttachedToWindow}")
            },
            onBack = onBack,
            playbackNavigationCoordinator = playbackNavigationCoordinator,
            playerMenuCloseCoordinator = playerMenuCloseCoordinator,
            onShowSpeedMenuChanged = { chromeUi.showSpeedMenu = it },
            onShowSleepMenuChanged = { chromeUi.showSleepMenu = it },
            onShowControlsChanged = { chromeUi.showControls = it },
            onClusterHeightMeasured = { clusterHeightPx = it },
            onPlayNextEpisode = { next ->
                showNextEpisodeOverlay = false
                pendingNextEpisode = null
                currentMediaType = next.type
                currentVideo = next.video
                onPlayNext(next)
            },
            onCancelNextEpisode = {
                showNextEpisodeOverlay = false
                pendingNextEpisode = null
                nextEpisodeCountdown = 0
                nextEpisodeDismissed = true
                if (isVideoEnded && !transport.remote) {
                    exoPlayer.pause()
                    exoPlayer.seekTo(0L)
                }
                chromeUi.showControls = true
            },
            onPositionChanged = { position = it },
            onShowTopBarChanged = { chromeUi.showTopBar = it },
            onVideoEndedChanged = { ended ->
                if (!ended && isVideoEnded) {
                    pendingNextEpisode = null
                    showNextEpisodeOverlay = false
                }
                isVideoEnded = ended
            },
            onAutoPlayEnabledChanged = {
                autoPlayEnabled = it
                if (it) nextEpisodeDismissed = false
                behavior.edit().putBoolean("autoplay", it).apply()
                if (!it) {
                    pendingNextEpisode = null
                    showNextEpisodeOverlay = false
                    if (isVideoEnded && !transport.remote) {
                        exoPlayer.pause()
                        exoPlayer.seekTo(0L)
                    }
                }
            },
            onShowAudioSelectorChanged = {
                    if (it && transport.remote) PlayerConnectUi.visible = true else chromeUi.showAudioSelector = it
                },
            onMenuTouch = { menuTouchKey++ },
            onAudioCenterMeasured = { audioIconX = it },
            onAudioFxClick = panel@{
                if (transport.remote) {
                    playerMenuCloseCoordinator.closeAll()
                    PlayerConnectUi.visible = true
                    return@panel
                }
                val wasOpen = showAudioFxDashboard
                playerMenuCloseCoordinator.closeAll()
                showAudioFxDashboard = !wasOpen
                chromeUi.showControls = true
                chromeUi.showTopBar = true
                menuTouchKey++
            },
            onSubtitleClick = panel@{
                if (transport.remote) {
                    playerMenuCloseCoordinator.closeAll()
                    PlayerConnectUi.visible = true
                    return@panel
                }
                val wasOpen = showSubtitleDock ||
                    showSubtitleBloom ||
                    trackUi.showSelector ||
                    searchUi.showSearch ||
                    driftUi.showDialog ||
                    coreUi.showAppearanceStudio
                playerMenuCloseCoordinator.closeAll()
                showSubtitleDock = !wasOpen
                // On the glasses the dock sits above the controls, like Audio Studio's window.
                if (showSubtitleDock && !stereoSecondaryMenus &&
                    com.sole.cinevault.glasses.PlayerOutput.external == null) {
                    chromeUi.showControls = false
                    chromeUi.showTopBar = false
                } else {
                    chromeUi.showControls = true
                }
                menuTouchKey++
            },
            onSubtitleLongClick = panel@{
                if (transport.remote) {
                    playerMenuCloseCoordinator.closeAll()
                    PlayerConnectUi.visible = true
                    return@panel
                }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                playerMenuCloseCoordinator.closeAll()
                showSubtitleDock = true
                val keepChrome = stereoSecondaryMenus || com.sole.cinevault.glasses.PlayerOutput.external != null
                chromeUi.showControls = keepChrome
                chromeUi.showTopBar = keepChrome
            },
            onSubtitleCenterMeasured = { subIconX = it },
            onDraggingSeekbarChanged = { chromeUi.isDraggingSeekbar = it },
            onShowSeekPreviewChanged = { gestureUi.showSeekPreview = it },
            onPreviewPositionChanged = { gestureUi.previewPosition = it },
            onPreviewBitmapChanged = { gestureUi.previewBitmap = it },
        )

        val lumenEndInset = lumenRailEndInset()
        val lumenBottomInset = playerLayout.bottomDockPadding + playerLayout.playButton + 64.dp
        androidx.compose.runtime.SideEffect {
            LumenRailState.endInset = lumenEndInset
            LumenRailState.bottomInset = lumenBottomInset
            LumenRailState.onClose = {
                playerMenuCloseCoordinator.closeAll()
                chromeUi.showControls = true
                chromeUi.showTopBar = true
            }
        }

        val advancedOverlays: @Composable () -> Unit = {
            LumenWindow(
                visible = showAudioFxDashboard,
                accent = LumenViolet,
                title = "Sound FX",
                icon = androidx.compose.material.icons.Icons.Filled.Equalizer,
                size = LumenSize.L,
                isLandscape = playerLayout.isLandscape,
                bottomInset = lumenBottomInset,
                action = { LumenSwitch(audioFxController.enabled, { audioFxController.updateEnabled(it) }) },
                tabs = {
                    LumenTabs(com.sole.cinevault.audiofx.SoundTab.entries.map { it.label },
                        com.sole.cinevault.audiofx.SoundFxUi.tab.ordinal, LumenViolet) {
                        com.sole.cinevault.audiofx.SoundFxUi.tab = com.sole.cinevault.audiofx.SoundTab.entries[it]
                    }
                },
            ) { AudioFxDashboard(audioFxController) }

            PlayerConnectWindow(
                hostPlayer = exoPlayer,
                sessionOwner = castOwner,
                compatibility = if (PlayerConnectUi.visible) receiverDetails(exoPlayer, currentVideo.path,
                    !isStreamMedia && !isRestrictedFolderMedia && !com.sole.cinevault.profiles.ParentalPolicy.isKids) else null,
                dlnaMuted = dlnaReceiverAudio?.muted,
                onDlnaMute = { muted ->
                    if (!dlnaOwner.setMute(muted) { success ->
                        if (!success) Toast.makeText(context, "TV mute rejected", Toast.LENGTH_SHORT).show()
                    }) Toast.makeText(context, "TV mute unavailable or busy", Toast.LENGTH_SHORT).show()
                },
                dlnaReceiverStatus = dlnaReceiverStatus,
                dlnaPhase = if (dlnaPreparing && dlnaPhase != com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING)
                    com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING else dlnaPhase,
                onStopDlna = {
                    if (dlnaPhase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING) {
                        val checkpoint = dlnaOwner.receiverPosition.value?.positionMs ?: lastDlnaPosition
                        val resume = dlnaOwner.receiverStatus.value ==
                            com.sole.cinevault.network.DlnaPlaybackSession.ReceiverStatus.PLAYING
                        val returningPath = currentVideo.path
                        val returningProfile = com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision
                        dlnaOwner.returnToDevice { confirmed ->
                            if (CineVaultPlayerHolder.currentPlayer === exoPlayer && !transport.remote &&
                                returningPath == currentVideo.path && returningProfile == com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision) {
                                exoPlayer.pause()
                                checkpoint?.let { exoPlayer.seekTo(it.coerceAtLeast(0)) }
                                if (mayResumeAfterStop(confirmed, resume, checkpoint, activity?.hasWindowFocus() == true)) {
                                    exoPlayer.play()
                                }
                                if (!confirmed) android.widget.Toast.makeText(context,
                                    "Sharing ended. Confirm TV playback stopped before resuming.", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        dlnaActivation?.cancel()
                        dlnaOwner.stop()
                    }
                },
                onStartDlna = { renderer ->
                    if (!castBusy && !dlnaPreparing && dlnaPhase != com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING &&
                        dlnaPhase != com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING) {
                    dlnaPreparing = true
                    val path = currentVideo.path
                    val title = currentVideo.name
                    val profileRevision = com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision
                    dlnaActivation = scope.launch {
                        try {
                            val nearby = com.sole.cinevault.network.CineVaultNearbyRuntime.get(context)
                            val catalogue = nearby.availableCastMedia()
                            val privacy = nearby.castPrivacyPredicate(profileRevision)
                            if (profileRevision == com.sole.cinevault.profiles.ProfileStore.receiverProfileRevision && currentVideo.path == path && castOwner.state.value in setOf(com.sole.cinevault.casting.CastSessionOwner.Phase.IDLE, com.sole.cinevault.casting.CastSessionOwner.Phase.FAILED, com.sole.cinevault.casting.CastSessionOwner.Phase.DISCONNECTED) &&
                                dlnaOwner.start(renderer, catalogue, path, title, exoPlayer.currentPosition.coerceAtLeast(0),
                                    exoPlayer.playWhenReady, privacy)) {
                                val phase = kotlinx.coroutines.withTimeoutOrNull(60000L) {
                                    dlnaOwner.phase.first {
                                        it != com.sole.cinevault.network.DlnaSessionOwner.Phase.PREPARING
                                    }
                                }
                                if (phase == com.sole.cinevault.network.DlnaSessionOwner.Phase.PLAYING &&
                                    currentVideo.path == path) {
                                    exoPlayer.pause()
                                } else {
                                    dlnaOwner.stop()
                                    android.widget.Toast.makeText(context, "Unable to hand over movie to TV.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            dlnaOwner.stop()
                            throw cancelled
                        } catch (_: Exception) {
                            dlnaOwner.stop()
                            android.widget.Toast.makeText(context, "Unable to prepare DLNA playback.", android.widget.Toast.LENGTH_SHORT).show()
                        } finally {
                            dlnaPreparing = false
                        }
                    }
                    }
                },
                isLandscape = playerLayout.isLandscape,
                railBottomInset = playerLayout.bottomDockPadding + playerLayout.playButton + 64.dp,
                keepControlsVisible = { chromeUi.showControls = true },
                currentPlayback = {
                    CastPlayerSnapshot(currentVideo.path, exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.playWhenReady)
                },
                onCastConfirmed = { path ->
                    if (currentVideo.path == path) exoPlayer.pause()
                },
                onReturnToLocal = { path, snapshot ->
                    val sourcePath = currentVideo.path
                    val profile = com.sole.cinevault.profiles.ProfileStore.activeProfileId()
                    val generation = castOwner.sessionRevision
                    if (currentVideo.path != path) {
                        scope.launch {
                            val target = withContext(Dispatchers.IO) {
                                val hiddenPaths = loadSecretVideoPaths(context)
                                val hiddenFolders = loadSecretFolderPaths(context)
                                loadLibraryCache(context)?.videos.orEmpty().firstOrNull {
                                    java.io.File(it.video.path).absolutePath == path &&
                                        java.io.File(it.video.path).isFile &&
                                        !isRestrictedFolderItem(it) && !isSecretItem(it, hiddenPaths, hiddenFolders)
                                }
                            }
                            if (!sameReturnTarget(generation, castOwner.sessionRevision, sourcePath, currentVideo.path,
                                    profile, com.sole.cinevault.profiles.ProfileStore.activeProfileId(), transport.remote) ||
                                CineVaultPlayerHolder.currentPlayer !== exoPlayer) return@launch
                            if (target != null && !com.sole.cinevault.profiles.ParentalPolicy.isKids) {
                                if (snapshot.positionMs > 0L) savePlaybackPosition(context, target.video.path, snapshot.positionMs)
                                else clearPlaybackPosition(context, target.video.path)
                                exoPlayer.pause()
                                playerRuntime.decoderSelector.engineMode = PlaybackEngineMode.HARDWARE
                                playbackRecovery.resetForNewVideo()
                                castReturnPausedPath = if (mayResumeAfterStop(true,
                                    snapshot.status == com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PLAYING,
                                    snapshot.positionMs, activity?.hasWindowFocus() == true)) null else target.video.path
                                currentMediaType = target.type
                                currentVideo = target.video
                                onPlayNext(target)
                            } else {
                                Toast.makeText(context, "The television movie is no longer available locally.", Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        exoPlayer.seekTo(snapshot.positionMs)
                        if (mayResumeAfterStop(true,
                                snapshot.status == com.sole.cinevault.casting.CastSessionOwner.ReceiverStatus.PLAYING,
                                snapshot.positionMs, activity?.hasWindowFocus() == true)) {
                            exoPlayer.play()
                        } else exoPlayer.pause()
                    }
                },
            )

            StereoVisionWindow(pictureController, playerLayout.isLandscape, lumenBottomInset)
            PlayerGlassesPanels(playerLayout.isLandscape, lumenBottomInset)

            // Picture enhancement panel (draws nothing while closed).
            PicturePanelHost(pictureController, railBottomInset = playerLayout.bottomDockPadding + playerLayout.playButton + 64.dp)

            // Slice 60: all non-main-control overlay surfaces are now hosted
            // together: lock/Auto-Sync/delete feedback, Subtitle Studio surfaces,
            // and the AI subtitle panels. State remains owned by this screen.
            PlayerOverlaySurfacesHost(
                context = context,
                player = exoPlayer,
                haptics = haptics,
                controlsLocked = chromeUi.controlsLocked,
                lockButtonVisibleWhileLocked = chromeUi.lockButtonVisibleWhileLocked,
                showControls = chromeUi.showControls,
                externalDisplayActive = false,
                isLandscape = playerLayout.isLandscape,
                containerWidth = if (stereoSecondaryMenus) playerMaxWidth / 2 else playerMaxWidth,
                containerHeight = playerMaxHeight,
                bottomDockPadding = playerLayout.bottomDockPadding,
                playButton = playerLayout.playButton,
                subtitleIconCenterX = subIconX,
                autoSyncStatus = autoSyncStatus,
                autoSyncCoordinator = autoSyncCoordinator,
                subtitleSearchCoordinator = subtitleSearchCoordinator,
                subtitleDeletionCoordinator = subtitleDeletionCoordinator,
                onLaunchSrtPicker = subtitleFileRuntime.launchSrtPicker,
                isAssOrSsaFormat = isAssOrSsaFormat,
                pendingDeleteFile = pendingDeleteConfirmFile,
                snackbarHostState = snackbarHostState,
                pendingDeletePaths = pendingDeletePaths,
                currentVideoPath = currentVideo.path,
                canDownloadExternalSubtitles = canDownloadExternalSubtitles,
                generatedSubtitleFiles = subtitleAiUi.generatedSubtitleFiles,
                coreUi = coreUi,
                trackUi = trackUi,
                searchUi = searchUi,
                studioUi = studioUi,
                dualUi = dualUi,
                appearanceUi = appearanceUi,
                driftUi = driftUi,
                showSubtitleDock = showSubtitleDock,
                showSubtitleBloom = showSubtitleBloom,
                studioCategory = studioCategory,
                showSubtitleBehaviourWindow = showSubtitleBehaviourWindow,
                showDualSubsWindow = showDualSubsWindow,
                autoSyncSpeechTimeline = autoSyncSpeechTimeline,
                dualSecondaryColorHex = dualSecondaryColorHex,
                pendingDualAiLanguage = pendingDualAiLanguage,
                subtitleStudioNavigation = subtitleStudioNavigation,
                subtitleResetCoordinator = subtitleResetCoordinator,
                subtitleSyncTools = subtitleSyncTools,
                speechJobLabel = speechJobLabel,
                speechJobProgress = speechJobProgress,
                translationJobLabel = translationJobLabel,
                translationJobProgress = translationJobProgress,
                showSpeechSubtitlePanel = subtitleAiUi.showSpeechSubtitlePanel,
                showSubtitleTranslationPanel = subtitleAiUi.showSubtitleTranslationPanel,
                speechSubtitleStatus = subtitleAiUi.speechSubtitleStatus,
                subtitleTranslationStatus = subtitleAiUi.subtitleTranslationStatus,
                speechSubtitleCoordinator = speechSubtitleCoordinator,
                subtitleTranslationCoordinator = subtitleTranslationCoordinator,
                generatedSubtitleOrchestrator = generatedSubtitleOrchestrator,
                onControlsLockedChanged = {
                    chromeUi.controlsLocked = it
                    if (!it) {
                        chromeUi.showControls = true
                        chromeUi.showTopBar = true
                    }
                },
                onLockButtonVisibleWhileLockedChanged = { chromeUi.lockButtonVisibleWhileLocked = it },
                onAutoSyncStatusChanged = { autoSyncStatus = it },
                onDismissDelete = { subtitleFileRuntime.pendingDeleteFileState.value = null },
                onConfirmDelete = { file ->
                    subtitleFileRuntime.pendingDeleteFileState.value = null
                    subtitleDeletionCoordinator.deleteWithUndo(file)
                },
                onStudioCategoryChanged = { studioCategory = it },
                onTrackSelectorManageModeChanged = { trackSelectorManageMode = it },
                onShowSubtitleBloomChanged = { if (it) showSubtitleDock = true else showSubtitleBloom = false },
                onShowSubtitleBehaviourWindowChanged = { showSubtitleBehaviourWindow = it },
                onShowDualSubsWindowChanged = { showDualSubsWindow = it },
                onShowSpeechSubtitlePanelChanged = { subtitleAiUi.showSpeechSubtitlePanel = it },
                onShowSubtitleDockChanged = { showSubtitleDock = it },
                onShowSubtitleTranslationPanelChanged = { subtitleAiUi.showSubtitleTranslationPanel = it },
                onPendingDualAiLanguageChanged = { pendingDualAiLanguage = it },
                onDualSecondaryColorHexChanged = { dualSecondaryColorHex = it },
            )

            PlaybackInfoOverlayHost(
                snapshot = playbackRecovery.playbackDiagnosticsSnapshot,
                compatibilityRecorder = playbackCompatibilityRecorder,
                infoRequested = hwInfoOpen,
                onInfoRequestedChange = { hwInfoOpen = it },
                topPadding = playerLayout.topClusterPaddingTop,
                sidePadding = playerLayout.sidePadding,
                railBottomInset = playerLayout.bottomDockPadding + playerLayout.playButton + 64.dp,
                railMaxHeight = playerMaxHeight - (playerLayout.bottomDockPadding + playerLayout.playButton + 64.dp) - 12.dp,
            )
        }
        if (stereoSecondaryMenus) {
            com.sole.cinevault.glasses.display.ExternalFlatControlsLayer(duplicateEyes = true, content = advancedOverlays)
        } else {
            advancedOverlays()
        }

    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun transportCueView(view: androidx.media3.ui.PlayerView?): android.view.View? = view?.subtitleView
