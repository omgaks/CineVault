package com.sole.cinevault.glasses.capture

import android.content.Context
import android.graphics.Bitmap
import android.os.*
import android.view.*
import androidx.compose.runtime.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.sole.cinevault.glasses.GlassesTrace
import com.sole.cinevault.glasses.display.ExternalPlayerHudState
import com.sole.cinevault.glasses.display.GlassesDisplay3d
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.library.*
import com.sole.cinevault.picture.PictureHdrRouting
import com.sole.cinevault.profiles.*
import kotlinx.coroutines.*
import java.io.*
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

internal enum class CaptureKind(val suffix: String) { Frame("png"), Clip("mp4"), Trace("txt") }

internal data class CaptureAccess(
    val external: Boolean,
    val secure: Boolean,
    val drm: Boolean,
    val local: Boolean,
    val sdr: Boolean,
    val kids: Boolean,
) {
    fun allowedFor(verifiedHostSurface: Boolean) = (external || verifiedHostSurface) && !secure && !drm && local && sdr && !kids
    val eligible get() = allowedFor(false)
}

/** Photo and video stop at 90 s; a manual trace runs until Stop, bounded at 20 minutes. */
internal class CaptureClock(private val limitMs: Long = 90_000, private val wallMs: Long = 180_000) {
    companion object {
        fun forKind(kind: CaptureKind) =
            if (kind == CaptureKind.Trace) CaptureClock(20 * 60_000L, 40 * 60_000L) else CaptureClock()
    }
    var elapsed = 0L
        private set
    private var last = 0L
    private var paused = false
    fun tick(now: Long, pause: Boolean): Boolean {
        if (!paused) elapsed += now - last
        last = now
        paused = pause
        return elapsed < limitMs && now < wallMs
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class Source(val view: SurfaceView, val player: ExoPlayer, val path: String, val host: Window, val localScreen: Boolean = false) {
    val size get() = FrameSize(view.width, view.height)
    /** Clean Movie: the film alone, and only in a layout where it owns the whole frame. */
    fun valid(): Boolean {
        if (!localScreen && GlassesDisplay3d.active && !ExternalPlayerHudState.fullFrame3d) return false
        return filmEligible()
    }

    /**
     * Full Experience: the composed glasses window may be captured in any layout, including the
     * broken ones being diagnosed. Secure windows and Kids profiles are never captured.
     */
    fun fullValid(): Boolean {
        if (localScreen) return false
        val window = GlassesCapture.window ?: return false
        val display = window.decorView.display ?: return false
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        return Build.VERSION.SDK_INT >= 26 && display.isValid && display.displayId != Display.DEFAULT_DISPLAY &&
            (host.attributes.flags or window.attributes.flags) and secure == 0 && !ParentalPolicy.isKids &&
            window.decorView.isShown
    }

    /** The film's own pixels may be copied: owned movie surface, not secure, not DRM, local, SDR, not Kids. */
    fun filmEligible(): Boolean {
        val window = if (localScreen) host else GlassesCapture.window ?: return false
        val display = view.display ?: return false
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        if (!view.isShown || view.rootView !== window.decorView || !view.holder.surface.isValid ||
            !display.isValid || view.width < 16 || view.height < 16) return false
        val item = player.currentMediaItem?.localConfiguration ?: return false
        val format = player.videoFormat ?: return false
        if (localScreen != (display.displayId == Display.DEFAULT_DISPLAY)) return false
        return CaptureAccess(
            external = display.displayId != Display.DEFAULT_DISPLAY,
            secure = (host.attributes.flags or window.attributes.flags) and secure != 0,
            drm = item.drmConfiguration != null || format.drmInitData != null,
            local = File(path).isAbsolute && (item.uri.scheme == null || item.uri.scheme == "file") &&
                item.uri.path == path,
            // Same rule as the glasses copy: only a real HDR signal excludes a film, not a missing label.
            sdr = PictureHdrRouting.eyeCopySafe(format),
            kids = ParentalPolicy.isKids,
        ).allowedFor(localScreen && GlassesCapture.window == null && GlassesCapture.source === this)
    }

    suspend fun allowed(context: Context): Boolean = access(context) == FilmAccess.ALLOWED

    /** Why a film may not be captured at all, so the Studio can say it (P1: "unavailable" said nothing). */
    suspend fun access(context: Context): FilmAccess = withContext(Dispatchers.IO) {
        val item = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
        when {
            item == null -> FilmAccess.NOT_IN_LIBRARY
            isRestrictedFolderItem(item) ||
                isSecretItem(item, loadSecretVideoPaths(context), loadSecretFolderPaths(context)) -> FilmAccess.PRIVATE
            else -> FilmAccess.ALLOWED
        }
    }

    /** The film's own picture can't be copied for a reason that won't pass: its protection or its HDR. */
    fun pictureLimit(): PictureLimit {
        val format = player.videoFormat ?: return PictureLimit.NONE
        return when {
            player.currentMediaItem?.localConfiguration?.drmConfiguration != null || format.drmInitData != null -> PictureLimit.PROTECTED
            !com.sole.cinevault.picture.PictureHdrRouting.eyeCopySafe(format) -> PictureLimit.HDR
            else -> PictureLimit.NONE
        }
    }

    private val callbacks = Handler(Looper.getMainLooper())

    suspend fun copy(bitmap: Bitmap, worker: CoroutineDispatcher): Int {
        // Inspect the View only on main. Older PixelCopy implementations do
        // synchronous GPU readback before posting the completion callback.
        val surface = view.holder.surface
        return withContext(worker) {
            suspendCoroutine<Int> { done ->
                try {
                    PixelCopy.request(surface, bitmap, { result -> done.resume(result) }, callbacks)
                } catch (invalid: IllegalArgumentException) {
                    if (surface.isValid) throw invalid
                    done.resume(PixelCopy.ERROR_SOURCE_INVALID)
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun BindCapture(pv: PlayerView?, player: ExoPlayer, path: String, host: Window?, localScreen: Boolean = false) {
    val view = pv?.videoSurfaceView as? SurfaceView ?: return
    if (host == null) return
    DisposableEffect(view, player, path, host, localScreen) {
        val source = Source(view, player, path, host, localScreen)
        GlassesCapture.source = source
        onDispose {
            if (GlassesCapture.source === source) {
                GlassesCapture.source = null
                GlassesCapture.stop("surface detached")
            }
        }
    }
}

internal enum class CapturePage { STUDIO, LAB }

internal object GlassesCapture {
    internal var source by mutableStateOf<Source?>(null)
    var window: Window? = null
    var opening by androidx.compose.runtime.mutableStateOf(0L)
        private set
    /** Capture Studio and Test Lab are two separate windows over the same capture engine. */
    var page by mutableStateOf(CapturePage.STUDIO)
    /** A running test, or answers not saved yet: a stray tap outside must not throw them away. */
    var labBusy by mutableStateOf(false)
    private var showing by mutableStateOf(false)
    var open: Boolean
        get() = showing
        set(value) {
            if (value) opening++
            // B12-15: each new opening starts in Full Experience when idle; an active recording
            // keeps the mode it started with.
            if (value && !showing && active == null && Build.VERSION.SDK_INT >= 26) view = if (source?.localScreen == true) CaptureView.CLEAN else CaptureView.FULL
            showing = value
        }
    var active by mutableStateOf<CaptureKind?>(null)
        private set
    var labOwner: LabEvidence? = null
        private set
    var snapshotBusy by mutableStateOf(false)
        private set
    private var snapshotPending = false

    fun requestVideoFrame() {
        if (active != CaptureKind.Clip || stopping || paused || snapshotBusy || ParentalPolicy.isKids) return
        snapshotPending = true
        snapshotBusy = true
        status = "Saving next recorded frame…"
    }

    var paused by mutableStateOf(false)
    var seconds by mutableIntStateOf(0)
    var preview by mutableStateOf<File?>(null)
    var status by mutableStateOf("")
    /** Clean Movie or Full Experience, and which part of a packed 3D frame to keep. */
    var view by mutableStateOf(CaptureView.CLEAN)
    var eye by mutableStateOf(StereoView.PACKED)
    /** The last manual trace written to Downloads, for the Open and Share actions. */
    var lastTrace by mutableStateOf<TraceSaved?>(null)
    private var stopping = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /**
     * Record Trace runs on its own, independent of screenshots and video (b8: a running trace
     * blocked Screenshot, so the trace had to be stopped first). Frames taken while it runs are
     * logged into it with their file name and wall clock, so the two can be matched.
     */
    var tracing by mutableStateOf(false)
        private set
    var tracePaused by mutableStateOf(false)
    var traceSeconds by mutableIntStateOf(0)
    var traceDropped by mutableIntStateOf(0)
        private set
    private var traceStopping = false
    private var traceInterrupted = false
    val indicator get() = captureIndicator(active, paused, seconds, tracing, tracePaused, traceSeconds)

    private var interrupted = false
    fun stop(reason: String) {
        if (active == null || stopping) return
        GlassesTrace.event("capture end requested $reason")
        interrupted = reason != "user"
        stopping = true
    }

    /**
     * A manual trace is also written to Downloads/CineVault/Traces when enabled (default on in
     * private test builds). The private copy in History is already saved and stays if this fails.
     * B12-06: the public file has the same collision-free name as the private one, and the
     * outcome is kept as the Latest Trace across restarts.
     */
    private suspend fun exportManualTrace(app: Context, data: String, privateName: String, recovered: Boolean = false) {
        lastTrace = null
        traceStatus = null
        var latest = LatestTrace(privateName, null, null, System.currentTimeMillis(), recovered)
        if (traceDownloadsEnabled(app) && Build.VERSION.SDK_INT >= 29) {
            try {
                val saved = withContext(NonCancellable + Dispatchers.IO) { exportTraceToDownloads(app, "$privateName.txt", data) }
                lastTrace = saved
                latest = latest.copy(downloadsName = saved.name, uri = saved.uri.toString())
                traceStatus = (if (recovered) "Interrupted trace recovered · " else "Trace saved · ") +
                    "${saved.location}/${saved.name}"
                GlassesTrace.event("trace exported downloads=true recovered=$recovered")
            } catch (failure: Exception) {
                GlassesTrace.nonFatal("trace export", failure)
                GlassesTrace.event("trace exported downloads=false recovered=$recovered")
                traceStatus = "Trace kept privately in History ($privateName) · Downloads save failed · Retry in Settings"
            }
        } else {
            GlassesTrace.event("trace exported downloads=off recovered=$recovered")
        }
        latestTrace = latest
        LatestTraceStore.save(app, ProfileStore.activeProfileId(), latest)
    }

    /** Latest manual trace of the active profile (private name, Downloads copy if any). */
    var latestTrace by mutableStateOf<LatestTrace?>(null)
        private set

    fun loadLatestTrace(context: Context) {
        latestTrace = LatestTraceStore.read(context, ProfileStore.activeProfileId())
        lastTrace = latestTrace?.asSaved()
    }

    /** Explicit retry of a failed or skipped Downloads save for the latest private trace. */
    fun retryTraceExport(context: Context) {
        val latest = latestTrace ?: return
        if (ParentalPolicy.isKids || tracing) return
        val app = context.applicationContext
        val file = File(directory(app), "${latest.privateName}.txt")
        scope.launch {
            val data = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrNull() }
            if (data == null) {
                status = "Private trace no longer available"
                return@launch
            }
            if (!traceDownloadsEnabled(app)) {
                status = "Turn on Auto-save traces to Downloads first"
                return@launch
            }
            exportManualTrace(app, data, latest.privateName, latest.recovered)
            status = traceStatus ?: "Trace saved privately · ${latest.privateName}.txt"
            traceStatus = null
        }
    }

    /**
     * Finishes traces whose recording process died (checkpoint left behind): saved privately as
     * interrupted, noted in History and exported like a normal stop. Never starts recording.
     */
    fun recoverInterruptedTraces(context: Context) {
        if (ParentalPolicy.isKids) return
        val app = context.applicationContext
        scope.launch {
            val dir = directory(app)
            val store = TraceCheckpoints(dir)
            withContext(Dispatchers.IO) {
                val failed = failedVideo(app, dir)
                if (System.currentTimeMillis() - failed.lastModified() > 3_600_000L) failed.delete()
            }
            val names = withContext(Dispatchers.IO) { store.pending() }.filter { it != activeTraceName }
            for (name in names) {
                val text = withContext(Dispatchers.IO) {
                    runCatching { store.recover(name, "--- trace interrupted; recovered from the last checkpoint ---") }.getOrNull()
                } ?: continue
                CaptureHistory.append(dir, CaptureEvent(System.currentTimeMillis(), CaptureKind.Trace,
                    CaptureResult.INTERRUPTED, 0, false, ""))
                CaptureHistory.append(dir, CaptureEvent(System.currentTimeMillis(), CaptureKind.Trace,
                    CaptureResult.SAVED, 0, false, "$name.txt"))
                GlassesTrace.event("trace recovered from checkpoint")
                exportManualTrace(app, text, name, recovered = true)
                status = traceStatus ?: "Interrupted trace recovered privately · $name.txt"
                traceStatus = null
            }
            if (names.isEmpty()) loadLatestTrace(app)
        }
    }
    @Volatile private var activeTraceName: String? = null
    private var traceStatus: String? = null

    // Opt in for the next clip only. A failed silent intermediate is never a Gallery item.
    var diagnosticOwner by mutableStateOf<File?>(null)
    private fun failedVideo(context: Context, dir: File) = File(context.cacheDir, "cv-failed-${dir.name}.part")
    fun eraseDiagnostic(context: Context, dir: File) {
        diagnosticOwner = null
        failedVideo(context, dir).delete()
    }

    fun directory(context: Context) = File(context.filesDir, "captures/" +
        android.net.Uri.encode(ProfileStore.activeProfileId()).replace(".", "_"))

    // Migrate only completed items belonging to this profile. Never overwrite a newer file.
    fun migrate(context: Context, dir: File) {
        val old = File(context.cacheDir, "share/glasses/" + dir.name)
        migrateGallery(old, dir)
    }

    fun stopTrace(reason: String) {
        if (!tracing || traceStopping) return
        GlassesTrace.event("trace end requested $reason")
        traceInterrupted = reason != "user"
        traceStopping = true
    }

    private fun startTrace(context: Context) {
        if (tracing || ParentalPolicy.isKids) return
        val app = context.applicationContext
        val dir = directory(app)
        val name = captureBaseName(com.sole.cinevault.BuildConfig.VERSION_CODE, "Trace", System.currentTimeMillis()) +
            "_" + java.util.UUID.randomUUID().toString().take(4)
        tracing = true
        traceStopping = false
        traceInterrupted = false
        tracePaused = false
        traceSeconds = 0
        traceDropped = 0
        scope.launch {
            var started = false
            var saved = false
            var journalOk = true
            var checkpoint: Job? = null
            suspend fun log(result: CaptureResult, ref: String = "") {
                val entry = CaptureEvent(System.currentTimeMillis(), CaptureKind.Trace, result, traceSeconds, GlassesDisplay3d.active, ref)
                if (!CaptureHistory.append(dir, entry)) journalOk = false
            }
            try {
                withContext(Dispatchers.IO) { dir.mkdirs() }
                activeTraceName = name
                GlassesTrace.startRecording()
                started = true
                log(CaptureResult.STARTED)
                val clock = CaptureClock.forKind(CaptureKind.Trace)
                val start = SystemClock.elapsedRealtime()
                var held = false
                val checkpoints = TraceCheckpoints(dir)
                var checkpointAt = start
                while (!traceStopping && !ParentalPolicy.isKids) {
                    if (!clock.tick(SystemClock.elapsedRealtime() - start, tracePaused)) break
                    // B12-06: one writer, atomic replacement, never on the main thread.
                    val now = SystemClock.elapsedRealtime()
                    if (now - checkpointAt >= TraceCheckpoints.INTERVAL_MS && checkpoint?.isActive != true) {
                        checkpointAt = now
                        checkpoint = launch(Dispatchers.IO) {
                            GlassesTrace.recordingSnapshot()?.let { text ->
                                runCatching { checkpoints.write(name, text) }
                                    .onFailure { GlassesTrace.nonFatal("trace checkpoint", it) }
                            }
                        }
                    }
                    traceSeconds = (clock.elapsed / 1000).toInt()
                    traceDropped = GlassesTrace.recordingDropped
                    if (tracePaused != held) {
                        held = tracePaused
                        GlassesTrace.pauseRecording(held)
                    }
                    delay(250)
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                GlassesTrace.event("trace failed ${failure.javaClass.simpleName}")
                status = "Trace failed · ${failure.javaClass.simpleName}. Check free space."
            } finally {
                if (started) withContext(NonCancellable) {
                    try {
                        // A checkpoint still being written must finish before the private trace
                        // replaces it, or a stale checkpoint would be "recovered" next launch.
                        checkpoint?.join()
                        val data = GlassesTrace.finishRecording()
                        log(if (traceInterrupted) CaptureResult.INTERRUPTED else CaptureResult.STOPPED)
                        withContext(Dispatchers.IO) {
                            val pending = File(dir, "$name.trace.part")
                            pending.writeText(data)
                            check(pending.renameTo(File(dir, "$name.txt")))
                            TraceCheckpoints(dir).clear(name)
                        }
                        activeTraceName = null
                        log(CaptureResult.SAVED, "$name.txt")
                        saved = true
                        exportManualTrace(app, data, name)
                        status = traceStatus ?: "Trace saved privately · $name.txt"
                        traceStatus = null
                    } catch (failure: Exception) {
                        GlassesTrace.nonFatal("trace save", failure)
                        status = "Trace could not be saved · ${failure.javaClass.simpleName}"
                    }
                }
                if (!saved) log(CaptureResult.FAILED)
                if (!journalOk) status += " · History unavailable"
                activeTraceName = null
                tracing = false
                tracePaused = false
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun start(context: Context, kind: CaptureKind, selection: FrameSize? = null, logs: Boolean = false, lab: LabEvidence? = null) {
        if (kind == CaptureKind.Trace) return startTrace(context)
        if (active != null || (window == null && source?.localScreen != true) || ParentalPolicy.isKids) return
        val full = lab == null && source?.localScreen != true && view == CaptureView.FULL && Build.VERSION.SDK_INT >= 26
        val chosenEye = if (lab != null) StereoView.PACKED else eye
        val target = source?.takeIf { if (full) it.fullValid() else it.valid() } ?: return
        val compositor = if (full && Build.VERSION.SDK_INT >= 26) FullFrameCompositor() else null
        val startLayout = if (compositor != null && Build.VERSION.SDK_INT >= 26) window?.let { compositor.layout(it, target.view) } else null
        val profile = ProfileStore.activeProfileId()
        val privacyRevision = secretVisibilityRevision.get()
        val app = context.applicationContext
        val dir = directory(app)
        val autoPublish = lab == null && Build.VERSION.SDK_INT >= 29 &&
            gallerySettings(app).getBoolean("auto", true)
        val original = if (startLayout != null) {
            val region = fullCaptureRegion(startLayout.windowWidth, startLayout.windowHeight, GlassesDisplay3d.active, chosenEye)
            FrameSize(region.width, region.height)
        } else target.size
        val size = selection ?: original?.fit(3840, 2160)
        val mode = GlassesDisplay3d.active
        val sourceMode = ExternalPlayerHudState.sourceMode
        fun swapping() = ExternalPlayerHudState.swapAvailable && StereoModePrefs.swapEyesSelected
        val swap = swapping()
        val swapRevision = StereoModePrefs.swapRevision
        // With Record Trace already running, this capture is written into that trace instead of
        // starting (and later taking over) a second one.
        val trace = logs && !tracing
        val modeLabel = captureModeLabel(if (full) CaptureView.FULL else CaptureView.CLEAN, GlassesDisplay3d.active, chosenEye)
        // Build, mode and local time; a short suffix keeps two captures in the same second apart.
        val name = captureBaseName(com.sole.cinevault.BuildConfig.VERSION_CODE, modeLabel, System.currentTimeMillis()) +
            "_" + java.util.UUID.randomUUID().toString().take(4)
        val file = File(dir, "$name.${kind.suffix}")
        val temp = File(dir, "$name.part")
        val videoOnly = File(dir, "$name.video.part")
        val recording = kind == CaptureKind.Clip
        val keepDiagnostic = recording && lab == null && diagnosticOwner == dir
        if (keepDiagnostic) diagnosticOwner = null
        val tap = if (recording) com.sole.cinevault.glasses.audio.RoutedOutput.captureOutput(target.player) else null
        val movie = target.player.currentMediaItem
        fun playable(): Boolean {
            val audio = target.player.audioFormat ?: return false
            return com.sole.cinevault.glasses.audio.RoutedOutput.allowsRecording(target.player) &&
                target.filmEligible() && target.player.isPlaying && target.player.playbackParameters.speed == 1f &&
                audio.drmInitData == null && target.player.currentMediaItem === movie &&
                (if (tap != null) com.sole.cinevault.glasses.audio.RoutedOutput.captureOutput(target.player) === tap
                else audio.sampleMimeType == "audio/mp4a-latm" && audio.channelCount in 1..2)
        }
        if (recording && !playable()) {
            status = "Video needs playing, unprotected local SDR at 1× with decoded PCM16 or a single AAC mono/stereo track."
            return
        }
        labOwner = lab
        lab?.packed = mode && !target.localScreen
        active = kind
        stopping = false
        interrupted = false
        paused = false
        seconds = 0
        status = "Preparing"
        scope.launch {
            var sound: MovieSound? = null
            var processed: ProcessedSound? = null
            var snapshotJob: Job? = null
            var stage = "prepare"
            var started = false
            var saved = false
            var journalOk = true
            suspend fun log(type: CaptureKind, result: CaptureResult, ref: String = "") {
                val entry = CaptureEvent(System.currentTimeMillis(), type, result, seconds, mode, ref)
                if (!CaptureHistory.append(dir, entry)) journalOk = false
            }
            try {
                withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    // A concurrent manual trace may be committing its .trace.part now.
                    val staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                    dir.listFiles()?.filter { it.extension == "part" && it.lastModified() in 1L..staleBefore }
                        ?.forEach { it.delete() }
                    check(dir.usableSpace > 32_000_000)
                }
                if (!target.allowed(app)) {
                    status = "Only public local library movies can be captured"
                    return@launch
                }
                // A trace survives glasses unplug/reconnect, minimize and the folder picker:
                // only frame and video capture need the glasses window.
                // Full Experience keeps recording through geometry and window changes: those are
                // what it is for. Clean Movie stops when the film's layout changes.
                fun current() = !stopping && !ParentalPolicy.isKids && profile == ProfileStore.activeProfileId() &&
                    ((full && window != null && target === source &&
                        secretVisibilityRevision.get() == privacyRevision && target.fullValid()) ||
                    (!full && target === source && secretVisibilityRevision.get() == privacyRevision && target.valid() &&
                    target.size == original && mode == GlassesDisplay3d.active && sourceMode == ExternalPlayerHudState.sourceMode &&
                    swapRevision == StereoModePrefs.swapRevision && swap == swapping()))
                if (!current()) {
                    status = "Output changed before capture"
                    return@launch
                }
                if (trace) GlassesTrace.startAttached()
                val clock = if (recording && gallerySettings(app).getBoolean("extended", false))
                    CaptureClock(180_000, 360_000) else CaptureClock.forKind(kind)
                var allocated: Bitmap? = null
                var count = 0
                val power = app.getSystemService(PowerManager::class.java)
                try {
                    Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { worker ->
                        val frame = withContext(worker) {
                            size?.let { Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888) }
                        }
                        allocated = frame
                        var clip: Clip? = null
                        try {
                            if (kind == CaptureKind.Clip) withContext(worker) {
                                check(Build.VERSION.SDK_INT >= 29 && size in supportedSizes(checkNotNull(original)))
                                if (tap == null) {
                                    val selected = MovieSound(target.path) { stage = it }
                                    sound = selected
                                    selected.prepare()
                                } else {
                                    val selected = ProcessedSound(tap, File(dir, "$name.audio.part"))
                                    processed = selected
                                    selected.start()
                                }
                                val encoder = Clip()
                                clip = encoder
                                encoder.begin(videoOnly, checkNotNull(size))
                            }
                            if (processed != null) {
                                kotlinx.coroutines.withTimeoutOrNull(2500L) {
                                    while (!checkNotNull(processed).ready()) {
                                        check(current() && playable())
                                        delay(10)
                                    }
                                    true
                                } ?: error("Audio clock unavailable")
                            }
                            started = true
                            if (kind != CaptureKind.Frame) log(kind, CaptureResult.STARTED)
                            if (trace) log(CaptureKind.Trace, CaptureResult.STARTED)
                            status = "Capturing ${kind.name}"
                            GlassesTrace.event("capture $kind view=$modeLabel file=${file.name} source=$original output=$size dual=$mode format=$sourceMode swap=$swap traceRunning=$tracing wallClock=${System.currentTimeMillis()}")
                            val start = SystemClock.elapsedRealtime()
                            var newSpan = true
                            var held = false
                            while (current()) {
                                val now = SystemClock.elapsedRealtime()
                                if (!clock.tick(now - start, paused)) break
                                seconds = (clock.elapsed / 1000).toInt()
                                if (paused != held) {
                                    newSpan = true
                                    held = paused
                                    if (held && count > 0) {
                                        val position = target.player.currentPosition
                                        processed?.let { withContext(worker) { it.frame(clock.elapsed, position, false) } }
                                    }
                                    if (trace) GlassesTrace.pauseAttached(held)
                                }
                                if (held || frame == null) {
                                    delay(100)
                                    continue
                                }
                                if (!current()) break
                                val captureNs = clock.elapsed * 1_000_000L
                                // Sample both clocks together, but do not advance the sound track
                                // until this exact acquisition survives PixelCopy and Stop.
                                stage = "audio-clock"
                                if (recording) check(playable())
                                val movieMs = target.player.currentPosition
                                val sampleHead = processed?.let { withContext(worker) { it.head() } }
                                stage = "pixel-copy"
                                val result = if (compositor != null && Build.VERSION.SDK_INT >= 26) {
                                    val glassesWindow = window ?: break
                                    val layout = compositor.layout(glassesWindow, target.view)
                                    val region = fullCaptureRegion(layout.windowWidth, layout.windowHeight,
                                        GlassesDisplay3d.active, chosenEye)
                                    compositor.copy(glassesWindow, target.view, layout, target.filmEligible(), region, frame, worker)
                                } else target.copy(frame, worker)
                                if (!current()) break
                                if (result != PixelCopy.SUCCESS) {
                                    GlassesTrace.event("PixelCopy stopped result=$result")
                                    if (count > 0) break
                                    error("No external frame available")
                                }
                                stage = "encode"
                                val written = withContext(worker) {
                                    if (count % 30 == 0) {
                                        if (dir.usableSpace < 16_000_000) return@withContext false
                                        if (Build.VERSION.SDK_INT >= 29 && power != null &&
                                            power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE)
                                            return@withContext false
                                    }
                                    if (kind == CaptureKind.Frame) {
                                        temp.outputStream().use { check(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                                    } else {
                                        stage = "audio-clock"
                                        sound?.frame(clock.elapsed, movieMs, newSpan)
                                        processed?.frame(clock.elapsed, movieMs, newSpan, checkNotNull(sampleHead))
                                        newSpan = false
                                        stage = "encode"
                                        checkNotNull(clip).draw(frame, captureNs)
                                    }
                                    true
                                }
                                if (!written) {
                                    stop("storage or thermal limit")
                                    break
                                }
                                if (snapshotPending && recording && current()) {
                                    snapshotPending = false
                                    val stamp = "${name}_${count}.png"
                                    val still = File(dir, stamp)
                                    val pending = File(dir, "$stamp.part")
                                    val image = try {
                                        withContext(worker) { frame.copy(Bitmap.Config.ARGB_8888, false) }
                                    } catch (_: OutOfMemoryError) { null }
                                    if (image == null) {
                                        snapshotBusy = false
                                        status = "Insufficient memory for screenshot"
                                    } else snapshotJob = scope.launch {
                                        fun authorized() = !ParentalPolicy.isKids && profile == ProfileStore.activeProfileId() &&
                                            privacyRevision == secretVisibilityRevision.get()
                                        try {
                                            check(authorized() && current() && target.allowed(app))
                                            withContext(Dispatchers.IO) {
                                                check(dir.usableSpace > 32_000_000)
                                                pending.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                                            }
                                            check(authorized() && target === source && target.allowed(app) &&
                                                target.filmEligible() && target.player.currentMediaItem === movie && pending.renameTo(still))
                                            lab?.still = still
                                            log(CaptureKind.Frame, CaptureResult.SAVED, stamp)
                                            GlassesTrace.event("video screenshot saved frame=$stamp")
                                            status = "Screenshot saved privately"
                                            if (autoPublish && Build.VERSION.SDK_INT >= 29 && authorized()) {
                                                withContext(Dispatchers.IO) {
                                                    publishCapture(app, still) { authorized() && gallerySettings(app).getBoolean("auto", true) }
                                                }
                                                status = "Screenshot saved to both Galleries"
                                            }
                                        } catch (cancelled: CancellationException) { throw cancelled }
                                        catch (failure: Exception) {
                                            GlassesTrace.event("video screenshot failed ${captureFailureSite(failure)}")
                                            status = if (still.exists()) "Screenshot saved privately only" else "Screenshot unavailable"
                                        } finally {
                                            image.recycle()
                                            pending.delete()
                                            snapshotBusy = false
                                        }
                                    }
                                }
                                if (count++ % 30 == 0) GlassesTrace.event("capture frame=$count elapsedMs=${clock.elapsed}")
                                if (kind == CaptureKind.Frame) break
                                delay((34 - (SystemClock.elapsedRealtime() - now)).coerceAtLeast(1))
                            }
                        } finally {
                            try {
                                withContext(NonCancellable + worker) { clip?.close() }
                            } catch (failure: Exception) {
                                stage = "avc-drain"
                                throw failure
                            }
                        }
                    }
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) { allocated?.recycle() }
                    compositor?.let { GlassesTrace.event("capture full composite=${it.method ?: "none"} film=${it.filmStatus}") }
                    compositor?.release()
                    val end = if (interrupted || (!stopping && !current())) CaptureResult.INTERRUPTED else CaptureResult.STOPPED
                    if (started && kind == CaptureKind.Clip) log(kind, end)
                    if (trace) {
                        val data = GlassesTrace.finishAttached()
                        log(CaptureKind.Trace, end)
                        withContext(NonCancellable + Dispatchers.IO) {
                            val pending = File(dir, "$name.trace.part")
                            pending.writeText(data)
                            check(pending.renameTo(File(dir, "$name.txt")))
                        }
                        log(CaptureKind.Trace, CaptureResult.SAVED, "$name.txt")
                    }
                }
                if (recording) {
                    check(!interrupted && target === source && target.filmEligible() && target.allowed(app) &&
                        profile == ProfileStore.activeProfileId() && privacyRevision == secretVisibilityRevision.get())
                    stage = "sound-finalize"
                    status = if (processed != null) "Saving video with decoded sound…" else "Saving video with original AAC…"
                    withContext(Dispatchers.IO) {
                        processed?.finish(videoOnly, temp) { stage = it } ?: checkNotNull(sound).finish(videoOnly, temp)
                    }
                }
                run {
                    check(count > 0 && target.allowed(app) && !ParentalPolicy.isKids &&
                        profile == ProfileStore.activeProfileId() && secretVisibilityRevision.get() == privacyRevision)
                    withContext(Dispatchers.IO) { check(temp.length() > 0 && temp.renameTo(file)) }
                }
                saved = true
                lab?.video = file
                run {
                    log(kind, CaptureResult.SAVED, file.name)
                    preview = file
                }
                // Say plainly when a Full capture holds the interface but not the film.
                val filmNote = compositor?.filmStatus?.takeIf { it != "drawn" }?.let { " · film layer $it" }.orEmpty()
                status = traceStatus ?: "Saved privately · ${file.name}$filmNote"
                traceStatus = null
                if (autoPublish && !interrupted && Build.VERSION.SDK_INT >= 29 &&
                    gallerySettings(app).getBoolean("auto", true) && target === source &&
                    (if (full) target.fullValid() else target.valid())) {
                    try {
                        if (target.allowed(app) && target === source && (if (full) target.fullValid() else target.valid())) {
                            withContext(Dispatchers.IO) {
                                publishCapture(app, file) {
                                    profile == ProfileStore.activeProfileId() &&
                                        secretVisibilityRevision.get() == privacyRevision &&
                                        gallerySettings(app).getBoolean("auto", true)
                                }
                            }
                            status = "Saved to private and device Galleries"
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        GlassesTrace.event("gallery export failed ${failure.javaClass.simpleName}")
                        status = "Saved privately · device Gallery failed. Check storage and retry."
                    }
                }
            } catch (_: OutOfMemoryError) {
                GlassesTrace.event("capture allocation failed")
                status = "Insufficient memory for capture"
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (keepDiagnostic && stage in setOf("video-copy", "clock-match", "verify-container") &&
                    target === source && target.player.currentMediaItem === movie && target.filmEligible() &&
                    target.allowed(app) && !ParentalPolicy.isKids && profile == ProfileStore.activeProfileId() &&
                    secretVisibilityRevision.get() == privacyRevision) {
                    val diagnostic = failedVideo(app, dir)
                    val kept = withContext(Dispatchers.IO) {
                        videoOnly.length() in 1..256_000_000L && videoOnly.renameTo(diagnostic)
                    }
                    if (kept) scope.launch(Dispatchers.IO) {
                        val stamp = diagnostic.lastModified()
                        delay(60 * 60 * 1000L)
                        if (diagnostic.lastModified() == stamp) diagnostic.delete()
                    }
                    GlassesTrace.event("capture private diagnostic retained=$kept")
                }
                // Boundary for vendor codec, PixelCopy, database and filesystem errors.
                GlassesTrace.event("capture failed stage=$stage decoded=${processed != null} seconds=$seconds ${captureFailureSite(failure)}")
                status = when {
                    !recording -> "Screenshot failed during $stage."
                    stage.startsWith("aac") || stage.startsWith("audio") || stage.startsWith("pcm") ->
                        "Audio stopped at $stage. Keep the same track and output at 1×. Video was not saved."
                    stage == "clock-match" -> "Audio and video clocks diverged. Recording discarded to avoid incorrect sync."
                    stage == "avc-drain" -> "Encoder did not finalize every frame. Keep playback running until Stop finishes."
                    stage == "video-copy" -> "The encoded video timeline could not be verified. Export the trace before retrying."
                    stage.startsWith("mux") || stage == "verify-container" -> "MP4 could not be finalized at $stage. Check available storage and export the trace."
                    else -> "Video not saved · $stage (${failure.javaClass.simpleName})"
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    temp.delete()
                    videoOnly.delete()
                    try {
                        sound?.close()
                        processed?.close()
                    } catch (failure: RuntimeException) {
                        GlassesTrace.event("capture audio release failed ${failure.javaClass.simpleName}")
                    }
                }
                withContext(NonCancellable) { snapshotJob?.join() }
                snapshotPending = false
                snapshotBusy = false
                if (!saved) log(kind, CaptureResult.FAILED)
                if (!journalOk) status += " · History unavailable"
                labOwner = null
                active = null
                paused = false
            }
        }
    }
}

/** The pad and Studio label: a running trace and a running video can both show. */
internal fun captureIndicator(active: CaptureKind?, paused: Boolean, seconds: Int,
                              tracing: Boolean, tracePaused: Boolean, traceSeconds: Int): String {
    fun clock(value: Int) = "${value / 60}:${(value % 60).toString().padStart(2, '0')}"
    val parts = buildList {
        if (active != null) add((if (paused) "Paused " else "● ${active.name} ") + clock(seconds))
        if (tracing) add((if (tracePaused) "Trace paused " else "● Trace ") + clock(traceSeconds))
    }
    return if (parts.isEmpty()) "Capture" else parts.joinToString(" · ")
}

// R8 changes package names. Keep retraceable coordinates but never exception messages or paths.
internal fun captureFailureSite(error: Throwable): String =
    generateSequence(error) { it.cause }.take(3).joinToString(" <- ") { cause ->
        cause.javaClass.simpleName + ":" + cause.stackTrace.take(5).joinToString(",") {
            "${it.className.substringAfterLast('.') }.${it.methodName}:${it.lineNumber}"
        }
    }.take(500)
