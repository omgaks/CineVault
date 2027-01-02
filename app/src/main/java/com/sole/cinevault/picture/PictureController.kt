package com.sole.cinevault.picture

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.sole.cinevault.CineVaultToast

sealed interface PictureAvailability {
    object Available : PictureAvailability
    data class Unavailable(val reason: String) : PictureAvailability
}

/** Lets small UI spots (the top-right "Picture" button) find the controller without plumbing. */
object PictureEnhanceRegistry {
    var current: PictureEnhanceController? by mutableStateOf(null)
}

/**
 * Owns Picture enhancement for the player: settings, per-title memory, the GPU effect, and
 * the safety guards.
 *
 * Design rules learned from device testing:
 *  - The Media3 effect list is changed at most ONCE (the first time Picture is switched on
 *    for a title, before the first prepare() when the choice was saved). After that every
 *    change — presets, sliders, Off, hold-to-compare, split view — only changes shader
 *    uniforms, so nothing ever touches the running video pipeline.
 *  - If the effect pipeline itself fails, the failure is caught here before the player's
 *    own error handling sees it: the effect is removed, playback resumes at the same
 *    position, and the reason is shown in the panel instead of freezing the movie.
 */
@OptIn(UnstableApi::class)
class PictureEnhanceController(
    private val context: Context,
    private val player: ExoPlayer,
    initialPath: String? = null,
) {
    var settings by mutableStateOf(PictureSettings())
        private set
    /** StereoVision has its own pill and window; it is no longer a page of Picture Studio. */
    var stereoOpen by mutableStateOf(false)
    var panelOpen by mutableStateOf(false)
    /** The Intelligence Lab, opened from the top of the panel or from its end. */
    var labOpen by mutableStateOf(false)
    var comparing by mutableStateOf(false)
        private set
    var splitView by mutableStateOf(false)
        private set
    /** Where the split-view divider sits (0..1 across the picture); the user can drag it. */
    var splitPosition by mutableStateOf(0.5f)
        private set
    /** The Auto classifier's structured answer for the current title (never "unclassified"). */
    var classification by mutableStateOf(PictureClassification.SAFE_FALLBACK)
        private set
    /** Library-only answer for the current title, kept so a later visual verdict can merge in. */
    private var libraryClassification = PictureClassification.SAFE_FALLBACK
    private var visualVerdict: com.sole.cinevault.picture.visual.VisualVerdict? = null
    /** A finished visual result waiting for a calm moment (pause, seek, Studio open). */
    private var pendingClassification: PictureClassification? = null
    /** Short status while the experimental visual check runs, for the Studio's reference row. */
    var visualStatus by mutableStateOf<com.sole.cinevault.picture.visual.PictureVisualStatus?>(null)
        internal set
    /** Owner-requested fresh look at the current film: bumps once per title per session. */
    var reanalyseRequest by mutableIntStateOf(0)
        private set
    private val reanalysed = mutableSetOf<String>()
    fun canReanalyse(path: String) = path !in reanalysed
    fun requestReanalysis(path: String) {
        if (!reanalysed.add(path)) return
        com.sole.cinevault.glasses.GlassesTrace.event("picture visual reanalyse requested")
        reanalyseRequest++
    }
    /** The title the Studio is tuning, for its compact reference row. */
    var reference by mutableStateOf<PictureReference?>(null)
        private set
    /** True right after a manual content choice on an episode: offer "whole series". */
    var offerSeriesScope by mutableStateOf(false)
        private set

    fun isCurrentTitle(path: String) = path == currentPath
    /** The title being tuned, or null before one is bound. */
    val titlePath: String? get() = currentPath.ifEmpty { null }

    /** Playback is showing strain (dropped frames or a reduced performance plan): background work should stop. */
    val playbackUnderPressure: Boolean
        get() = badDropWindows > 0 ||
            performancePlan.load != PictureAdaptivePerformancePolicy.Load.NORMAL

    /** What the source is like (resolution, bitrate band, grain...), separate from content type. */
    var sourceQuality by mutableStateOf(PictureSourceQualityProfile.UNKNOWN)
        private set
    /** Profile Auto resolved to; always Film, Anime or Animation. */
    val detected: PictureContent get() = classification.content
    /** What actually drives processing: the manual choice when set, else Auto's answer. */
    val effectiveClassification: PictureClassification
        get() = when {
            settings.content == PictureContent.AUTO -> classification
            seriesInherited == settings.content -> if (reference?.seriesKey != null) PictureClassification.series(settings.content)
                else PictureClassification.sameFilm(settings.content)
            else -> PictureClassification.manual(settings.content)
        }

    /** The series-wide choice this episode is currently following (not its own choice). */
    private var seriesInherited by mutableStateOf<PictureContent?>(null)
    var availability by mutableStateOf<PictureAvailability>(PictureAvailability.Available)
        private set
    /** Explains an automatic pause ("Phone is hot…"), shown in the panel. */
    var note by mutableStateOf<String?>(null)
        private set
    /** Technical reason the last effect failure happened, shown in the panel. */
    var lastError by mutableStateOf<String?>(null)
        private set
    /** "Live · 24 fps", "Off", "Waiting…" … proof that frames really go through the shader. */
    var statusLine by mutableStateOf("Off")
        private set
    var statusLive by mutableStateOf(false)
        private set

    private var suspended by mutableStateOf(false)
    private var hot = false
    private var retried = false
    private var smoothSince = 0L
    private var lastPosition = -1L
    private val resumeCheck = object : Runnable {
        override fun run() {
            if (!suspended || released) return
            val position = player.currentPosition
            val now = SystemClock.elapsedRealtime()
            if (hot || !player.isPlaying || position <= lastPosition || lastPosition < 0 ||
                position - lastPosition > 4_000 || availability !is PictureAvailability.Available) smoothSince = now
            lastPosition = position
            if (now - smoothSince >= 15_000L) {
                suspended = false
                retried = true
                badDropWindows = 0
                note = null
                applyEffects()
            } else gateHandler.postDelayed(this, 1000)
        }
    }

    private fun cancelSuspension() {
        gateHandler.removeCallbacks(resumeCheck)
        suspended = false
        retried = false
    }

    val isActive: Boolean
        get() = !hot && !suspended && settings.preset != PicturePreset.OFF && availability is PictureAvailability.Available

    /** Height of the playing video, kept as state so the suggestion can react to it. */
    private var sourceHeight by mutableStateOf(0)
    private var suggestionSeen by mutableStateOf(false)

    /**
     * A one-line suggestion for this video while Picture is Off and usable. It only ever
     * shows on the Picture button and in the panel: nothing is switched on automatically.
     */
    val suggestionText: String?
        get() {
            if (settings.preset != PicturePreset.OFF || availability !is PictureAvailability.Available) return null
            if (sourceHeight <= 0) return null
            return when {
                PictureProfiles.resolveContent(settings.content, detected) == PictureContent.ANIME ||
                    PictureProfiles.resolveContent(settings.content, detected) == PictureContent.ANIMATION ->
                    "Suggested: anime-tuned enhancement for this video"
                sourceHeight <= 576 -> "Suggested: sharpen this low-resolution video"
                else -> "Suggested: cleaner colour and smoother gradients"
            }
        }

    /** True until the panel has been opened for this video: puts a star on the button. */
    val suggestionPending: Boolean
        get() = !suggestionSeen && suggestionText != null

    private val live = PictureLiveParams()
    private val effect = PictureEnhanceEffect(live)
    private val performance = PicturePerformanceRuntime()
    private var performancePlan = performance.plan(settings.intensity)

    // The playback surface owner must report real pixel dimensions; density-based
    // screen metrics are not a valid substitute for the video output surface.
    private var outputSurfaceWidth = 0
    private var outputSurfaceHeight = 0

    /**
     * Called by the playback surface owner with its measured physical pixel size.
     * A size change never rebuilds an active pipeline mid-playback.
     */
    fun updateOutputSurfaceSize(width: Int, height: Int) {
        outputSurfaceWidth = width.coerceAtLeast(0)
        outputSurfaceHeight = height.coerceAtLeast(0)
    }

    private var processedFps: Float? = null

    var enlargeStatus by mutableStateOf("Anime enlargement · Off")
        private set
    private var installedPasses = emptyList<PicturePass>()
    private var installedUpscale: PictureAnime4kPolicy.Plan? = null
    /** StereoVision Advanced, experimental and off by default. */
    private val rebuild: com.sole.cinevault.picture.stereo.StereoRebuildSession =
        com.sole.cinevault.picture.stereo.StereoRebuildSession(context, player,
        saved = { savedLayout() }, chainLive = { pipelineInstalled && nativeSbsInstalled }, next = { fusionInput().rebuild }) {
        if (!released && pipelineInstalled && nativeSbsInstalled) installPipeline(restart = true)
    }
    private var pipelineInstalled = false
    private var monoEyeRequested = false
    var monoEyeInstalled by mutableStateOf(false)
        private set
    private var topBottomRequested = false
    private var nativeSbsRequested = false
    private var nativeSbsInstalled by mutableStateOf(false)
    internal val stereoReady get() = nativeSbsInstalled && monoEyeInstalled
    internal val processedFrames get() = live.frames
    private var topBottomInstalled by mutableStateOf(false)

    fun hasEyeOutput(topBottom: Boolean, nativeSbs: Boolean = false): Boolean =
        monoEyeInstalled && topBottomInstalled == topBottom && nativeSbsInstalled == nativeSbs

    /**
     * The packed eye stage is expected but not running yet: the picture the decoder draws
     * meanwhile has the wrong geometry. False once installed, and false for HDR, protected or
     * failed cases that will never get the stage (those keep their own notices).
     */
    fun eyeStagePending(topBottom: Boolean, nativeSbs: Boolean): Boolean {
        if (!monoEyeRequested || released || setupFailed || failureHandled) return false
        if (hasEyeOutput(topBottom, nativeSbs)) return false
        val format = player.videoFormat ?: return true
        return PictureHdrRouting.eyeCopySafe(format)
    }
    private val eyeFrameGate = EyeFrameGate()
    private val gateHandler by lazy { android.os.Handler(player.applicationLooper) }
    private var boundHolder: android.view.SurfaceHolder? = null
    internal fun bindEyeSurface(holder: android.view.SurfaceHolder) { boundHolder = holder }
    internal fun unbindEyeSurface(holder: android.view.SurfaceHolder?) {
        if (holder === boundHolder) boundHolder = null
    }
    var eyeFrameDelayed by mutableStateOf(false)
        private set
    private val eyeDeadline = Runnable {
        if (!released && eyeFramePending) {
            eyeFrameDelayed = true
            com.sole.cinevault.glasses.GlassesTrace.event("eye frame timeout · mask retained")
        }
    }
    /** The eye layout just changed and no frame made with it is on screen yet: show black. */
    var eyeFramePending by mutableStateOf(false)
        private set
    private var enhancementInstalled = false
    /** The installed picture pass outputs the dual-eye surface shape (native SBS). */
    private var packedShapeInstalled = false
    private val topBottomEffect = com.sole.cinevault.glasses.display.MonoEyeVideoEffect(topBottom = true)
    private val monoEyeEffect = com.sole.cinevault.glasses.display.MonoEyeVideoEffect()

    /** Called by the external surface owner; never installs an independent effects chain. */
    fun ownsPlayer(candidate: Player): Boolean = player === candidate

    private val outputLease = StereoSurfaceLease()
    private var released = false

    internal fun project(owner: Any, enabled: Boolean, topBottom: Boolean, nativeSbs: Boolean) {
        if (!outputLease.bind(owner)) return
        if (enabled && nativeSbs && monoEyeRequested && nativeSbsRequested && pipelineInstalled &&
            rebuild.state().requested) {
            if ((fusionInput().rebuild?.runs == true) != (PicturePass.REBUILD_COLUMNS in installedPasses))
                installPipeline(restart = true)
        } else setMonoEyeOutput(enabled, topBottom, nativeSbs)
    }

    internal fun unproject(owner: Any) {
        if (outputLease.unbind(owner)) setMonoEyeOutput(false)
    }

    private fun setMonoEyeOutput(enabled: Boolean, topBottom: Boolean = false, nativeSbs: Boolean = false) {
        if (monoEyeRequested == enabled && topBottomRequested == topBottom && nativeSbsRequested == nativeSbs) return
        monoEyeRequested = enabled
        topBottomRequested = topBottom
        nativeSbsRequested = nativeSbs
        stereoLooks = enabled && (nativeSbs || topBottom)
        live.layout = when {
            nativeSbs -> 1
            topBottom -> 2
            else -> 0
        }
        // The 3D looks and the flat ones have their own values; the picture chain is set up again here anyway.
        if ((sourceQuality.eye != null) != stereoLooks) applySourceQuality(readSourceQuality())
        applyEffects()
    }
    private var installedAtMs = 0L
    private var badDropWindows = 0
    private var currentPath = ""
    private var setupFailed = false
    private var failureHandled = false
    private var lockedReason: String? = null
    private var lastPreset = PicturePreset.ADAPTIVE
    private var thermalListener: Any? = null
    private var lastFrames = 0L
    private var lastPollAtMs = 0L

    private val playerListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            updatePerformanceSource()
            evaluateAvailability()
        }

        override fun onTracksChanged(tracks: Tracks) {
            updatePerformanceSource()
            evaluateAvailability()
        }

        override fun onRenderedFirstFrame() {
            firstFrameShown = true
        }

        // Calm moments for a finished visual result to change the picture.
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) applyPendingClassification()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) applyPendingClassification()
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
            if (!eyeFramePending) return
            val current = boundHolder?.surface?.takeIf { it.isValid } ?: return
            if (!eyeFrameGate.frameShown(renderTimeMs, output, current)) return
            openEyeGate()
            com.sole.cinevault.glasses.GlassesTrace.event("eye layout first frame shown")
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long,
        ) {
            if (suspended && droppedFrames > 0) smoothSince = SystemClock.elapsedRealtime()
            if (!pipelineInstalled || !isActive || comparing) return
            // Analytics reports dropped frames in an elapsed window; estimate total frames
            // from source fps, including the dropped frames themselves.
            val sourceFps = player.videoFormat?.frameRate?.takeIf { it.isFinite() && it > 0f } ?: 30f
            val renderedEstimate = (sourceFps * elapsedMs.coerceAtLeast(0L) / 1000f).toInt().coerceAtLeast(0)
            performance.recordWindow(droppedFrames, renderedEstimate + droppedFrames.coerceAtLeast(0))
            updatePerformancePlan()
            // Ignore the start-up / seek burst right after the effect is installed.
            if (SystemClock.elapsedRealtime() - installedAtMs < 6_000L) return
            badDropWindows = if (droppedFrames >= 8) badDropWindows + 1 else maxOf(0, badDropWindows - 1)
            if (badDropWindows >= 3) {
                pauseAutomatically("Picture enhancement paused to keep playback smooth")
            }
        }
    }

    // ── Video binding ────────────────────────────────────────────────────────────

    private fun resolvedContent() = PictureProfiles.resolveContent(settings.content, detected)

    private fun qualityAdjust(content: PictureContent = resolvedContent()) =
        PictureSourceQualityPolicy.adjust(content, sourceQuality)

    /** PRISM-06: what the Auto look means for this film right now. */
    private fun adaptiveLook(content: PictureContent = resolvedContent(), quality: PictureSourceQualityProfile = sourceQuality) =
        PictureLooks.adaptive(content, quality)

    /** Native 3D is on the glasses, so the looks are the 3D ones. */
    var stereoLooks by mutableStateOf(false)
        private set
    val offeredLooks: List<PictureLooks.Look> get() = PictureLooks.offered(resolvedContent(), stereoLooks, settings.preset)
    val appliedLine: String? get() = PictureLooks.appliedLine(settings, resolvedContent(), stereoLooks, adaptiveLook(), sourceQuality)

    /** Re-derives a named preset's values for the current content and source. Custom is untouched. */
    private fun tuneAuto() {
        if (settings.preset != PicturePreset.OFF && settings.preset != PicturePreset.CUSTOM) {
            settings = PictureProfiles.withPreset(settings, settings.preset, resolvedContent(), qualityAdjust(), adaptiveLook().base, sourceQuality.eye, sourceQuality.grain)
        }
    }

    /** Container bitrate estimate (file size over duration, audio included) for local files. */
    /** File size supplied by the player (read off the UI thread); used only for the bitrate band. */
    private var sourceFileBytes = 0L
    private var pendingSourceQuality: PictureSourceQualityProfile? = null
    /** Set when the first frame of the current title is on screen; before that, changes are free. */
    private var firstFrameShown = false

    // Listener callbacks and both startup paths read delegated state. Initialize it all first.
    init {
        player.addListener(playerListener)
        player.addAnalyticsListener(analyticsListener)
        if (Build.VERSION.SDK_INT >= 29) registerThermalListener()

        // If this title was left on, install the pipeline NOW — before the first prepare() —
        // so opening it never needs a restart.
        if (!initialPath.isNullOrEmpty()) {
            val saved = PictureMemory.load(context, initialPath)
            if (saved != null && saved.preset != PicturePreset.OFF) {
                currentPath = initialPath
                settings = saved
                if (saved.preset != PicturePreset.CUSTOM) lastPreset = saved.preset
                refreshLive()
                // Defer until Media3 exposes a verified SDR video format.
                // Installing before format detection can attach an SDR-only shader to HDR.
            }
        }
        evaluateAvailability()
    }

    fun setSourceFileBytes(path: String, bytes: Long) {
        if (path != currentPath || bytes <= 0L || bytes == sourceFileBytes) return
        sourceFileBytes = bytes
        refreshSourceQuality()
    }

    private fun estimatedBitrate(): Long? {
        val seconds = player.duration.takeIf { it > 0 }?.div(1000.0) ?: return null
        return sourceFileBytes.takeIf { it > 0 }?.let { (it * 8 / seconds).toLong() }
    }

    /** True when a change would be visible right now and must wait for a calm moment. */
    private fun mustWait(changesPicture: Boolean) = PictureTransitionPolicy.mustWait(
        changesPicture = changesPicture, active = isActive, playing = player.isPlaying,
        panelOpen = panelOpen, firstFrameShown = firstFrameShown,
    )

    private fun readSourceQuality() = PictureSourceQualityProfiler.profile(player.videoFormat, estimatedBitrate(), visualVerdict?.medianNoise,
        stereo = stereoLooks, topBottom = topBottomRequested)

    private fun refreshSourceQuality() {
        val next = readSourceQuality()
        if (next == (pendingSourceQuality ?: sourceQuality)) return
        val namedPreset = settings.preset != PicturePreset.OFF && settings.preset != PicturePreset.CUSTOM
        val changesPicture = next.eye != sourceQuality.eye || namedPreset && (qualityAdjust() != PictureSourceQualityPolicy.adjust(resolvedContent(), next) ||
            (settings.preset == PicturePreset.ADAPTIVE && adaptiveLook().base != adaptiveLook(quality = next).base))
        if (mustWait(changesPicture)) {
            pendingSourceQuality = next
            return
        }
        applySourceQuality(next)
    }

    private fun applySourceQuality(next: PictureSourceQualityProfile) {
        pendingSourceQuality = null
        sourceQuality = next
        tuneAuto()
        refreshLive()
        val route = effectiveClassification
        // Privacy-safe diagnostics: facts and the chosen route only, no names or paths.
        com.sole.cinevault.glasses.GlassesTrace.event(
            "picture source res=${next.resolution} quality=${next.quality} codec=${next.codec} bits=${next.bitDepth} " +
                "fps=${next.frameRate?.let { kotlin.math.round(it).toInt() }} hdr=${next.hdr} grain=${next.grain} " +
                "route=${route.content}/${route.source}/${route.confidence} conservative=${route.conservative} " +
                "adjust=\"${qualityAdjust().note}\" available=${availability is PictureAvailability.Available}")
    }

    fun bindVideo(path: String, classification: PictureClassification, reference: PictureReference? = null) {
        // Never keep the previous film's row during autoplay.
        this.reference = reference?.takeIf { it.path == path }
        if (path != currentPath) {
            offerSeriesScope = false
            visualVerdict = null
            pendingClassification = null
            visualStatus = null
            sourceQuality = PictureSourceQualityProfile.UNKNOWN
            pendingSourceQuality = null
            sourceFileBytes = 0L
            firstFrameShown = false
        }
        libraryClassification = classification
        val resolved = PictureClassificationCombiner.combine(classification, visualVerdict)
        val changed = this.classification.content != resolved.content
        this.classification = resolved
        if (path == currentPath) {
            if (changed) tuneAuto()
            refreshLive()
            return
        }
        cancelSuspension()
        currentPath = path
        openEyeGate()
        // A retained SDR effect must never be carried into a different title.
        // The new title is prepared by its own session owner.
        if (pipelineInstalled) {
            live.current = PictureShaderParams.OFF
            try { player.setVideoEffects(emptyList()) } catch (_: Throwable) { }
            pipelineInstalled = false
                    packedShapeInstalled = false
            monoEyeInstalled = false
        }
        topBottomInstalled = false
        nativeSbsInstalled = false
        enhancementInstalled = false
        installedUpscale = null
        setupFailed = false
        failureHandled = false
        lockedReason = null
        note = null
        comparing = false
        splitView = false
        badDropWindows = 0
        suggestionSeen = false
        rebuild.newFilm()
        performance.reset()
        live.performanceScale = 1f
        updatePerformanceSource()
        settings = PictureMemory.load(context, path) ?: PictureSettings()
        // A series-wide manual choice applies only where this episode has no choice of its own:
        // neither a specific content type nor an explicit Auto.
        val (content, inherited) = PictureSeriesPolicy.resolve(
            saved = settings.content,
            explicitAuto = PictureMemory.isExplicitAuto(context, path),
            series = (reference?.seriesKey ?: reference?.filmKey)?.let { PictureSeriesMemory.load(context, it) },
        )
        settings = settings.copy(content = content)
        seriesInherited = inherited
        tuneAuto()
        if (settings.preset != PicturePreset.OFF && settings.preset != PicturePreset.CUSTOM) {
            lastPreset = settings.preset
        }
        evaluateAvailability()
    }

    /**
     * Offers the experimental visual verdict for [path]. A result that changes nothing visible
     * applies at once; one that would change the picture waits for a pause, a seek or the Studio
     * opening, so the image never jumps mid-scene. [immediate] is for remembered results at start.
     */
    fun offerVisual(path: String, verdict: com.sole.cinevault.picture.visual.VisualVerdict, immediate: Boolean) {
        if (path != currentPath) return
        visualVerdict = verdict
        refreshSourceQuality()
        val combined = PictureClassificationCombiner.combine(libraryClassification, verdict)
        val changesPicture = combined.content != classification.content || combined.conservative != classification.conservative
        if (immediate || !mustWait(changesPicture)) applyClassification(combined)
        else pendingClassification = combined
    }

    private fun applyClassification(next: PictureClassification) {
        pendingClassification = null
        val changed = classification.content != next.content
        classification = next
        if (changed) tuneAuto()
        refreshLive()
    }

    /** One calm moment applies every waiting change together: content and source quality. */
    private fun applyPendingClassification() {
        pendingSourceQuality?.let(::applySourceQuality)
        pendingClassification?.let(::applyClassification)
    }

    // ── User actions ─────────────────────────────────────────────────────────────

    fun togglePanel() {
        if (panelOpen) closePanel() else { panelOpen = true; suggestionSeen = true; applyPendingClassification() }
    }

    fun closePanel() {
        // End transient comparison modes before removing the panel host so the shader receives
        // a normal full-frame state while the UI is still alive.
        comparing = false
        splitView = false
        refreshLive()
        panelOpen = false
    }

    fun setEnabled(on: Boolean) {
        cancelSuspension()
        if (on) {
            selectPreset(if (lastPreset == PicturePreset.OFF) PicturePreset.ADAPTIVE else lastPreset)
        } else {
            if (settings.preset != PicturePreset.OFF && settings.preset != PicturePreset.CUSTOM) {
                lastPreset = settings.preset
            }
            settings = settings.copy(preset = PicturePreset.OFF)
            note = null
            splitView = false
            persist()
            applyEffects()
        }
    }

    fun selectPreset(preset: PicturePreset) {
        cancelSuspension()
        if (preset == PicturePreset.OFF) {
            setEnabled(false)
            return
        }
        note = null
        if (preset != PicturePreset.CUSTOM) lastPreset = preset
        settings = PictureProfiles.withPreset(
            settings,
            preset,
            resolvedContent(),
            qualityAdjust(),
            adaptiveLook().base,
            sourceQuality.eye, sourceQuality.grain,
        )
        com.sole.cinevault.glasses.GlassesTrace.event("picture look=$preset auto=${adaptiveLook().base} stereo=$stereoLooks")
        persist()
        applyEffects()
    }

    fun setContent(content: PictureContent) {
        settings = settings.copy(content = content)
        // An explicit choice on this title: it no longer follows the series, and an explicit
        // Auto on an episode is remembered so a series choice cannot override it later.
        seriesInherited = null
        val episode = reference?.seriesKey != null
        if (currentPath.isNotEmpty()) PictureMemory.setExplicitAuto(context, currentPath, episode && content == PictureContent.AUTO)
        // A film is the same kind of film in every copy; Auto clears the shared choice.
        if (!episode) reference?.filmKey?.let { PictureSeriesMemory.save(context, it, content) }
        offerSeriesScope = episode
        // A named preset follows the content type; Custom keeps the user's sliders.
        if (settings.preset != PicturePreset.OFF && settings.preset != PicturePreset.CUSTOM) {
            settings = PictureProfiles.withPreset(
                settings,
                settings.preset,
                resolvedContent(),
                qualityAdjust(),
                adaptiveLook().base,
            sourceQuality.eye, sourceQuality.grain,
            )
        }
        persist()
        refreshLive()
    }

    /** Applies the current manual (or Auto) choice to every episode of this series, this profile only. */
    fun applyContentToSeries() {
        val key = reference?.seriesKey ?: return
        PictureSeriesMemory.save(context, key, settings.content)
        // This episode now follows the series again (later series changes reach it too).
        if (currentPath.isNotEmpty()) PictureMemory.setExplicitAuto(context, currentPath, false)
        seriesInherited = settings.content.takeIf { it != PictureContent.AUTO }
        persist()
        offerSeriesScope = false
    }

    fun setIntensity(value: Float) {
        settings = settings.copy(intensity = value.coerceIn(0f, 1f))
        refreshLive()
    }

    fun setFineTune(
        sharpen: Float = settings.sharpen,
        deband: Float = settings.deband,
        colour: Float = settings.colour,
        grain: Float = settings.grain,
        denoise: Float = settings.denoise,
    ) {
        settings = settings.copy(
            base = settings.from,
            preset = if (settings.preset == PicturePreset.OFF) PicturePreset.OFF else PicturePreset.CUSTOM,
            sharpen = sharpen.coerceIn(0f, 1f),
            deband = deband.coerceIn(0f, 1f),
            colour = colour.coerceIn(0f, 1f),
            grain = grain.coerceIn(0f, 1f),
            denoise = denoise.coerceIn(0f, 1f),
        )
        refreshLive()
    }

    /** Light and colour sit on top of any look, so moving them keeps the look's name. */
    fun setTone(tone: PictureTone) {
        settings = settings.copy(tone = tone.clamped())
        refreshLive()
    }

    fun resetGroup(group: PictureControlGroup) {
        settings = PictureProfiles.resetGroup(settings, group, resolvedContent(), lastPreset, qualityAdjust(), adaptiveLook().base, sourceQuality.eye, sourceQuality.grain)
        persist()
        refreshLive()
    }

    /** Fine-tune sliders back to the current look's own values. */
    fun resetFineTune() {
        settings = PictureProfiles.resetFineTune(
            settings,
            resolvedContent(),
            lastPreset,
            qualityAdjust(),
            adaptiveLook().base,
            sourceQuality.eye, sourceQuality.grain,
        )
        persist()
        refreshLive()
    }

    /** Everything back to defaults; Picture stays on or off as it was. */
    fun resetAll() {
        // Reset is a live-uniform operation. Never touch/rebuild the running Media3 pipeline here:
        // doing so can disturb playback while Split View is active.
        comparing = false
        splitView = false
        settings = PictureProfiles.resetAll(settings, detected, qualityAdjust(detected), adaptiveLook(detected).base, sourceQuality.eye, sourceQuality.grain)
        note = null
        if (settings.preset != PicturePreset.OFF) lastPreset = PicturePreset.ADAPTIVE
        persist()
        refreshLive()
    }

    /** Call when a slider drag ends. */
    fun commit() {
        persist()
    }

    fun holdCompare(value: Boolean) {
        comparing = value
        refreshLive()
    }

    fun toggleSplit() {
        splitView = !splitView
        refreshLive()
    }

    fun moveSplit(value: Float) {
        splitPosition = value.coerceIn(0.08f, 0.92f)
        refreshLive()
    }

    /**
     * After a rotation while PAUSED, the effect pipeline keeps showing the last frame at the old
     * output size until a new frame is produced. Re-showing the current frame fixes that without
     * the user having to press play.
     */
    suspend fun refreshFrame() {
        if (released || !pipelineInstalled) return
        if (player.playbackState != Player.STATE_READY || player.playWhenReady) return
        // A paused movie only redraws when a NEW frame arrives. Seeking to the same spot was not
        // enough on device, so play for a split second with the sound off, then pause and return
        // to exactly where it was. The picture then re-renders at the new size.
        val position = player.currentPosition
        val volume = player.volume
        player.volume = 0f
        val media = player.currentMediaItem
        try {
            player.playWhenReady = true
            kotlinx.coroutines.delay(260)
        } finally {
            if (!released) {
                player.volume = volume
                if (player.currentMediaItem === media && player.playWhenReady) {
                    player.playWhenReady = false
                    player.seekTo(position)
                }
            }
        }
    }

    /** Called by the panel while it is open so the status line reflects reality. */
    fun refreshActivity() {
        val now = SystemClock.elapsedRealtime()
        val frames = live.frames
        enlargeStatus = when {
            nativeSbsRequested || topBottomRequested -> "Packed stereo · per-eye filter only, upscaling off"
            !isActive -> "Anime enlargement · Off"
            !pipelineInstalled -> "Anime enlargement · Waiting"
            installedUpscale != null -> {
                val target = installedUpscale!!
                "Anime enlargement · ${target.targetWidth}×${target.targetHeight} (requested)"
            }
            PictureProfiles.resolveContent(settings.content, detected) == PictureContent.ANIME ->
                "Anime · Enhanced, not enlarged"
            else -> "Picture · Standard enhancement"
        }
        val dt = now - lastPollAtMs
        val delta = frames - lastFrames
        lastFrames = frames
        lastPollAtMs = now
        val fps = if (dt in 1..5000 && delta >= 0) (delta * 1000f / dt) else 0f
        processedFps = fps.takeIf { pipelineInstalled && player.isPlaying }

        when {
            !isActive -> {
                statusLive = false
                statusLine = if (suspended) "Paused · preference retained" else requestedStatusLine(settings.preset != PicturePreset.OFF,
                    (availability as? PictureAvailability.Unavailable)?.reason)
            }
            !pipelineInstalled -> {
                statusLive = false
                statusLine = "Starting…"
            }
            lockedReason != null -> {
                statusLive = false
                statusLine = "Stopped"
            }
            fps >= 1f -> {
                statusLive = true
                statusLine = "Live · ${fps.toInt()} fps through the GPU filter"
            }
            player.isPlaying && now - installedAtMs > 3_000L -> {
                statusLive = false
                statusLine = "Not running — no frames reached the filter"
            }
            else -> {
                statusLive = false
                statusLine = if (player.isPlaying) "Starting…" else "Paused"
            }
        }
    }

    /**
     * Called first thing from the player's error handler. Returns true when the failure was
     * caused by the picture filter and has been fully handled here (effect removed, playback
     * resumed), so the normal retry / software-fallback / error-screen logic must not run.
     */
    fun consumeEffectFailure(error: PlaybackException): Boolean {
        if (!pipelineInstalled || failureHandled) return false
        val code = error.errorCode
        val sinceInstall = SystemClock.elapsedRealtime() - installedAtMs
        val frameProcessing =
            code == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                code == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED
        val decoderRightAfterInstall = code in 4001..4005 && sinceInstall < 20_000L
        if (!frameProcessing && !decoderRightAfterInstall) return false

        if (rebuild.failed()) {
            // The experiment failed, not the film: continue at the same place with the normal picture.
            val position = player.currentPosition.coerceAtLeast(0L)
            installPipeline(restart = false)
            player.prepare()
            player.seekTo(position)
            return true
        }
        val eyeOutputFailed = monoEyeInstalled || nativeSbsRequested
        failureHandled = true
        openEyeGate()
        val cause = generateSequence<Throwable>(error) { it.cause }.last().message.orEmpty()
        lastError = "${error.errorCodeName}${if (cause.isNotBlank()) ": " + cause.take(140) else ""}"
        lockedReason = if (eyeOutputFailed) "Glasses GPU output failed on this video" else "Stopped: the GPU filter failed on this video"
        availability = PictureAvailability.Unavailable(lockedReason.orEmpty())
        if (!eyeOutputFailed) {
            settings = settings.copy(preset = PicturePreset.OFF)
            persist() // forgets the saved "on" so the title opens normally next time
        }
        live.current = PictureShaderParams.OFF
        live.performanceScale = 1f
        try {
            player.setVideoEffects(emptyList())
        } catch (_: Throwable) {
        }
        pipelineInstalled = false
                    packedShapeInstalled = false
        monoEyeInstalled = false
        CineVaultToast.show(
            context,
            if (eyeOutputFailed) "Glasses conversion stopped — switch glasses to 2D" else "Picture enhancement stopped — your movie continues",
            long = true,
        )

        val resumeAt = player.currentPosition.coerceAtLeast(0L)
        val resumePlaying = player.playWhenReady
        player.prepare()
        player.seekTo(resumeAt)
        player.playWhenReady = resumePlaying
        return true
    }

    fun release() {
        cancelSuspension()
        released = true
        openEyeGate()
        boundHolder = null
        rebuild.release()
        outputLease.release()
        try {
            player.removeListener(playerListener)
            player.removeAnalyticsListener(analyticsListener)
        } catch (_: Throwable) {
        }
        if (Build.VERSION.SDK_INT >= 29) unregisterThermalListener()
    }

    // ── Internals ────────────────────────────────────────────────────────────────

    private fun openEyeGate() {
        gateHandler.removeCallbacks(eyeDeadline)
        eyeFrameDelayed = false
        eyeFrameGate.abandon()
        eyeFramePending = false
    }

    private fun persist() {
        if (currentPath.isEmpty()) return
        // An inherited series choice is saved as "follow the series" (Auto), never pinned here.
        PictureMemory.save(context, currentPath,
            settings.copy(content = PictureSeriesPolicy.contentToSave(settings.content, seriesInherited)))
    }

    private fun refreshLive() {
        updatePerformancePlan()
        live.current = PictureProfiles.toShaderParams(settings, comparing, isActive, splitView, splitPosition, detected,
            conservative = effectiveClassification.conservative, stereo = stereoLooks,
            eye = sourceQuality.eye.takeIf { stereoLooks }, filmGrain = sourceQuality.grain, rebuilt = PicturePass.REBUILD_COLUMNS in installedPasses)
    }

    private fun updatePerformanceSource() {
        val format = player.videoFormat ?: return
        sourceHeight = format.height.coerceAtLeast(0)
        performance.setSource(format.width, format.height, format.frameRate)
        updatePerformancePlan()
        refreshSourceQuality()
    }

    private fun updatePerformancePlan() {
        performancePlan = performance.plan(settings.intensity)
        // At normal load retain the exact P6 appearance, even at low user intensity.
        // Under pressure reduce only optional repair/reconstruction strength.
        // Never alter user sliders, the Movie sharpen ceiling, or Media3 effects.
        live.performanceScale = when (performancePlan.load) {
            PictureAdaptivePerformancePolicy.Load.NORMAL -> 1f
            PictureAdaptivePerformancePolicy.Load.ELEVATED,
            PictureAdaptivePerformancePolicy.Load.CRITICAL -> performancePlan.repairScale
        }
    }

    private fun evaluateAvailability() {
        if (!setupFailed) {
            val format = player.videoFormat
            val reason: String? = when {
                lockedReason != null -> lockedReason
                format == null -> null
                PictureHdrRouting.decide(format).route == PictureHdrPolicy.Route.HDR_PASSTHROUGH ->
                    protectedPlaybackReason(format)
                format.height > 1440 || format.width > 2560 -> "Enhancement unavailable at this resolution"
                else -> null
            }
            val next: PictureAvailability =
                if (reason == null) PictureAvailability.Available else PictureAvailability.Unavailable(reason)
            if (next != availability) {
                availability = next
                // B12-12: which guard made Picture unavailable, in fixed words only.
                com.sole.cinevault.glasses.GlassesTrace.event("picture availability " + availabilityTraceLabel(reason))
            }
        }
        // Detach only for a real HDR signal. An untagged file keeps its colour-neutral eye
        // stage (enhancement is already off for it), avoiding a restart and a black picture.
        if (pipelineInstalled && player.videoFormat != null &&
            PictureHdrRouting.decide(player.videoFormat!!).route ==
                PictureHdrPolicy.Route.HDR_PASSTHROUGH &&
            !PictureHdrRouting.eyeCopySafe(player.videoFormat!!)
        ) {
            // Only at an SDR -> protected HDR boundary: detach the incompatible
            // shader and reprepare once, preserving position and playback intent.
            val snapshot = PictureHdrRecoveryPolicy.snapshot(
                player.currentPosition, player.playWhenReady
            )
            try {
                live.current = PictureShaderParams.OFF
                player.setVideoEffects(emptyList())
                pipelineInstalled = false
                    packedShapeInstalled = false
                monoEyeInstalled = false
                player.stop()
                player.prepare()
                player.seekTo(snapshot.positionMs)
                player.playWhenReady = snapshot.playWhenReady
            } catch (_: Throwable) {
                pipelineInstalled = false
                    packedShapeInstalled = false
                monoEyeInstalled = false
                setupFailed = true
                availability = PictureAvailability.Unavailable("HDR passthrough recovery failed")
            }
        }
        applyEffects()
    }

    private fun applyEffects() {
        refreshLive() // values must be ready before the first frame reaches the shader
        // Fail closed while transfer metadata is unavailable: never assume SDR.
        val format = player.videoFormat
        val verifiedSdr = format != null &&
            PictureHdrRouting.decide(format).route == PictureHdrPolicy.Route.SDR_ENHANCEMENT
        // The eye stage is colour-neutral, so files without any HDR signal may use it even
        // when their transfer is untagged. Enhancement itself still requires verified SDR.
        val eyeSafe = format != null && PictureHdrRouting.eyeCopySafe(format)
        val mono = monoEyeRequested && eyeSafe &&
            (!nativeSbsRequested || (format != null && format.width in 2..4096 && format.width % 2 == 0))
        if (failureHandled || setupFailed || released || !(verifiedSdr || mono)) return
        if (PicturePass.REBUILD_COLUMNS !in installedPasses && reusePicturePass(pipelineInstalled, installedUpscale != null,
                monoEyeInstalled && !nativeSbsInstalled, mono && !nativeSbsRequested,
                packedShapeInstalled, mono && nativeSbsRequested) &&
            (nativeSbsInstalled || (nativeSbsRequested && mono))) {
            // Changing displays must not stop or prepare an unchanged decoder chain.
            monoEyeInstalled = mono
            nativeSbsInstalled = mono && nativeSbsRequested
            topBottomInstalled = false
            enhancementInstalled = true
            return
        }
        if (pipelineInstalled && ((PicturePass.REBUILD_COLUMNS in installedPasses && (!mono || !nativeSbsRequested || !confirmedLocalHalf() || !verifiedSdr)) || monoEyeInstalled != mono ||
                (mono && (topBottomInstalled != topBottomRequested || nativeSbsInstalled != nativeSbsRequested || (!nativeSbsRequested && enhancementInstalled != verifiedSdr))))) {
            if (!mono && !isActive) {
                try {
                    player.setVideoEffects(emptyList())
                    pipelineInstalled = false
                    packedShapeInstalled = false
                    monoEyeInstalled = false
                    installedUpscale = null
                    val position = player.currentPosition
                    val playing = player.playWhenReady
                    player.stop()
                    player.prepare()
                    player.seekTo(position)
                    player.playWhenReady = playing
                } catch (_: Throwable) {
                    setupFailed = true
                }
            } else {
                installPipeline(restart = true)
            }
        } else if ((isActive || mono) && !pipelineInstalled) {
            installPipeline(restart = true)
        }
    }

    private fun fusionSource(): PictureFusionPlanner.Source? = player.videoFormat?.let { format ->
        PictureFusionPlanner.Source(format.width, format.height,
            verifiedSdr = PictureHdrRouting.decide(format).route == PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            eyeSafe = PictureHdrRouting.eyeCopySafe(format))
    }

    /** PRISM-09: read by the open Lab about once a second, never per frame. */
    internal fun labReport(): PictureLabReport = pictureLabReport(
        source = fusionSource(), quality = sourceQuality, classification = effectiveClassification,
        manualContent = settings.content != PictureContent.AUTO, visualVerdict = visualVerdict?.reason,
        plan = PictureFusionPlanner.plan(fusionInput().let { it.copy(rebuild = rebuild.shown(it.rebuild)) }), requestedIntensity = settings.intensity,
        performance = performancePlan, processedFps = processedFps?.takeIf {
            pipelineInstalled && player.isPlaying && SystemClock.elapsedRealtime() - lastPollAtMs in 0L..5_000L
        }, installed = pipelineInstalled, installedPasses = installedPasses,
        outputWidth = outputSurfaceWidth, outputHeight = outputSurfaceHeight, eye = fusionInput().eye,
        unavailableReason = (availability as? PictureAvailability.Unavailable)?.reason, lastError = lastError, params = live.current,
    ).let { it.copy(facts = it.facts + rebuild.facts()) }

    /** For the Test Lab: what was asked for, what really runs, and why. */
    internal fun startRebuildTrial(token: Any, tier: com.sole.cinevault.picture.stereo.StereoTier? = null) {
        if (!released && confirmedLocalHalf() && pipelineInstalled && nativeSbsInstalled)
            rebuild.startTrial(token, tier)
    }
    internal fun endRebuildTrial(token: Any) = rebuild.endTrial(token)
    internal fun rebuildMetrics() = rebuild.metrics()
    internal fun rebuildState() = rebuild.state()
    /** For the Test Lab: the look's values as the graphics chip gets them now. Fixed keys, never a name or path. */
    internal fun lookReport(): Map<String, String> = PictureStereoLooks.report(
        settings.preset, live.current, sourceQuality.eye, PicturePass.REBUILD_COLUMNS in installedPasses)
    /** For [com.sole.cinevault.picture.stereo.StereoComparison]: this film's look now, without and with the rebuild. Changes nothing. */
    internal fun comparisonLook(): com.sole.cinevault.picture.stereo.StereoComparison.Look {
        val eye = sourceQuality.eye.takeIf { stereoLooks }
        fun params(rebuilt: Boolean) = PictureProfiles.toShaderParams(settings, false, true, detectedContent = detected,
            conservative = effectiveClassification.conservative, stereo = stereoLooks, eye = eye, filmGrain = sourceQuality.grain, rebuilt = rebuilt)
        return com.sole.cinevault.picture.stereo.StereoComparison.Look(settings.preset, params(false), params(true), eye)
    }
    internal fun preferTier(value: com.sole.cinevault.picture.stereo.StereoTier?) = rebuild.prefer(value)
    internal fun setRebuild(on: Boolean) = rebuild.set(on)
    /** Tests this device again at the next pause. */
    internal fun measureRebuild() = rebuild.measureAgain()

    private fun confirmedLocalHalf(): Boolean =
        savedLayout() == true to com.sole.cinevault.glasses.stereo.PackingChoice.HALF_SBS

    /** Whether the playing film is the bound local file, and the layout you saved for it. Half counts only when bound to it. */
    private fun savedLayout(): Pair<Boolean, com.sole.cinevault.glasses.stereo.PackingChoice?> {
        val half = com.sole.cinevault.glasses.stereo.PackingChoice.HALF_SBS
        val prefs = com.sole.cinevault.glasses.stereo.StereoModePrefs
        val item = player.currentMediaItem?.localConfiguration ?: return false to null
        val local = com.sole.cinevault.picture.stereo.confirmedRebuildSource(
            currentPath, item.uri.scheme, item.uri.path, item.drmConfiguration != null, confirmedHalf = true)
        return local to if (prefs.confirmsHalfSbs(currentPath)) half else prefs.packingFor(currentPath).takeIf { it != half }
    }

    private fun fusionInput() = PictureFusionPlanner.Input(
        active = isActive, content = resolvedContent(),
        heavyAnimeEligible = effectiveClassification.heavyAnimeEligible, source = fusionSource(),
        outputWidth = outputSurfaceWidth, outputHeight = outputSurfaceHeight,
        eye = when {
            !monoEyeRequested -> PictureEyeRequest.NONE
            nativeSbsRequested -> PictureEyeRequest.SIDE_BY_SIDE
            topBottomRequested -> PictureEyeRequest.TOP_BOTTOM
            else -> PictureEyeRequest.COPY
        },
        load = performancePlan.load, droppingFrames = badDropWindows > 0, params = live.current,
        rebuild = rebuild.plan(monoEyeRequested && nativeSbsRequested, fusionSource()?.verifiedSdr == true,
            performancePlan.load == PictureAdaptivePerformancePolicy.Load.CRITICAL),
    )

    /**
     * The one and only change to the Media3 effect list. [restart] is needed when the player
     * is already prepared, because the renderer builds its effect pipeline when it is enabled.
     */
    private fun installPipeline(restart: Boolean) {
        com.sole.cinevault.glasses.GlassesTrace.event("install restart=$restart dual=$monoEyeRequested sbs=$nativeSbsRequested tb=$topBottomRequested")
        try {
            val needsRestart = restart && player.playbackState != Player.STATE_IDLE
            val resumeAt = player.currentPosition.coerceAtLeast(0L)
            val resumePlaying = player.playWhenReady
            // PRISM-04: one planner decides the chain. Heavy anime stages need real evidence (or your
            // manual choice); a verified-SDR glasses chain keeps the enhancement pass even while
            // Picture is off, copying pixels unchanged, so toggling never restarts the decoder (b8).
            val plan = PictureFusionPlanner.plan(fusionInput())
            // SBS already has the correct geometry. Swap and enhance within the same
            // source-sized pass. The swap uniform changes without stopping the decoder.
            player.setVideoEffects(plan.passes.map { pass ->
                when (pass) {
                    PicturePass.REBUILD_COLUMNS -> rebuild.effect()
                    PicturePass.ENHANCE -> effect
                    PicturePass.ENLARGE -> PictureEnlargeEffect(plan.enlarge.targetWidth, plan.enlarge.targetHeight)
                    PicturePass.EYE_COPY -> monoEyeEffect
                    PicturePass.EYE_TOP_BOTTOM -> topBottomEffect
                }
            })
            installedPasses = plan.passes.toList()
            refreshLive() // sharpening depends on whether the columns are rebuilt
            // Fixed words only: which passes and stages were chosen, never a name or path.
            com.sole.cinevault.glasses.GlassesTrace.event("picture plan passes=${plan.passes.joinToString("+")} " +
                "identity=${plan.identity} stages=${plan.stages.filter { it.runs }.joinToString("+") { it.stage.name }}")
            val sdr = fusionSource()?.verifiedSdr == true
            val eyeLayoutChanges = monoEyeInstalled != plan.eyeStage ||
                topBottomInstalled != (plan.eyeStage && topBottomRequested) ||
                nativeSbsInstalled != (plan.eyeStage && nativeSbsRequested)
            enhancementInstalled = !plan.eyeStage || sdr
            rebuild.installed(PicturePass.REBUILD_COLUMNS in plan.passes)
            topBottomInstalled = plan.eyeStage && topBottomRequested
            nativeSbsInstalled = plan.eyeStage && nativeSbsRequested
            packedShapeInstalled = plan.eyeStage && nativeSbsRequested
            monoEyeInstalled = plan.eyeStage
            installedUpscale = plan.enlarge.takeIf { it.mode == PictureAnime4kPolicy.Mode.UPSCALE }
            pipelineInstalled = true
            installedAtMs = SystemClock.elapsedRealtime()
            badDropWindows = 0
            performance.resetWindow()
            if (needsRestart) {
                val ticket = if (eyeLayoutChanges || eyeFramePending) {
                    eyeFramePending = true
                    eyeFrameDelayed = false
                    gateHandler.removeCallbacks(eyeDeadline)
                    gateHandler.postDelayed(eyeDeadline, 8_000L)
                    eyeFrameGate.restarted(SystemClock.elapsedRealtime())
                } else null
                player.stop()
                if (ticket != null) {
                    // Drain the old renderer before accepting even a fast first frame.
                    val main = gateHandler
                    android.os.Handler(player.playbackLooper).post {
                        val stoppedAt = SystemClock.elapsedRealtime()
                        main.post { eyeFrameGate.stoppedThrough(ticket, stoppedAt) }
                    }
                }
                player.prepare()
                player.seekTo(resumeAt)
                player.playWhenReady = resumePlaying
            }
        } catch (_: Throwable) {
            openEyeGate()
            setupFailed = true
            installedUpscale = null
            pipelineInstalled = false
                    packedShapeInstalled = false
            monoEyeInstalled = false
            availability = PictureAvailability.Unavailable("Video effects aren't available here")
        }
    }

    /** Switches the filter off without forgetting the user's saved choice for this title. */
    private fun pauseAutomatically(reason: String) {
        if (!isActive) return
        suspended = true
        lastPosition = -1
        note = if (retried) "$reason · switch off and on to retry" else "$reason · retry after 15 smooth seconds"
        if (!retried) gateHandler.postDelayed(resumeCheck, 1000)
        CineVaultToast.show(context, reason)
        refreshLive()
    }

    @RequiresApi(29)
    private fun registerThermalListener() {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            if (released) return@OnThermalStatusChangedListener
            if (status >= PowerManager.THERMAL_STATUS_SEVERE) pauseAutomatically("Phone is hot — picture enhancement paused")
            hot = status >= PowerManager.THERMAL_STATUS_SEVERE
            performance.setThermalStatus(status)
            updatePerformancePlan()
        }
        thermalListener = listener
        pm.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
    }

    @RequiresApi(29)
    private fun unregisterThermalListener() {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        (thermalListener as? PowerManager.OnThermalStatusChangedListener)?.let {
            pm.removeThermalStatusListener(it)
        }
        thermalListener = null
    }
}

/**
 * The switch can show On while the picture engine can't run (HDR, protected output, no GPU
 * path). Say that it was requested and is not active, with the reason, rather than a bare
 * "Not available" under a switch that looks on (b8).
 */
internal fun requestedStatusLine(requested: Boolean, unavailableReason: String?): String = when {
    unavailableReason == null -> "Off"
    requested -> "Requested · not active" + unavailableReason.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    else -> "Not available"
}

/**
 * B12-12: the guard is unchanged (fail closed), but the reason now says which case it is. An
 * untagged HEVC/MKV whose bit depth is not reported cannot be proven SDR, which is different from
 * a real HDR or Dolby Vision signal.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun protectedPlaybackReason(format: androidx.media3.common.Format): String {
    val colour = format.colorInfo
    val hdr = format.sampleMimeType == androidx.media3.common.MimeTypes.VIDEO_DOLBY_VISION ||
        colour?.colorTransfer == androidx.media3.common.C.COLOR_TRANSFER_ST2084 ||
        colour?.colorTransfer == androidx.media3.common.C.COLOR_TRANSFER_HLG ||
        colour?.hdrStaticInfo != null
    return if (hdr) "HDR source — original playback protected"
    else "Colour format not identified (bit depth not reported) — original playback protected"
}

internal fun availabilityTraceLabel(reason: String?): String = when {
    reason == null -> "available"
    reason.startsWith("HDR source") -> "unavailable reason=hdr"
    reason.startsWith("Colour format not identified") -> "unavailable reason=unknown-colour"
    reason.contains("resolution") -> "unavailable reason=resolution"
    else -> "unavailable reason=locked"
}
