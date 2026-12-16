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
import com.sole.cinevault.picture.PictureHdrPolicy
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
    val eligible get() = external && !secure && !drm && local && sdr && !kids
}

internal class CaptureClock {
    var elapsed = 0L
        private set
    private var last = 0L
    private var paused = false
    fun tick(now: Long, pause: Boolean): Boolean {
        if (!paused) elapsed += now - last
        last = now
        paused = pause
        return elapsed < 90_000 && now < 180_000
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class Source(val view: SurfaceView, val player: ExoPlayer, val path: String, val host: Window) {
    val size get() = FrameSize(view.width, view.height)
    fun valid(): Boolean {
        val window = GlassesCapture.window ?: return false
        if (GlassesDisplay3d.active && !ExternalPlayerHudState.fullFrame3d) return false
        val display = view.display ?: return false
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        if (!view.isShown || view.rootView !== window.decorView || !view.holder.surface.isValid ||
            !display.isValid || view.width < 16 || view.height < 16) return false
        val item = player.currentMediaItem?.localConfiguration ?: return false
        val format = player.videoFormat ?: return false
        return CaptureAccess(
            external = display.displayId != Display.DEFAULT_DISPLAY,
            secure = (host.attributes.flags or window.attributes.flags) and secure != 0,
            drm = item.drmConfiguration != null || format.drmInitData != null,
            local = File(path).isAbsolute && (item.uri.scheme == null || item.uri.scheme == "file") &&
                item.uri.path == path,
            sdr = PictureHdrRouting.decide(format).route == PictureHdrPolicy.Route.SDR_ENHANCEMENT,
            kids = ParentalPolicy.isKids,
        ).eligible
    }

    suspend fun allowed(context: Context): Boolean = withContext(Dispatchers.IO) {
        val item = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
            ?: return@withContext false
        !isRestrictedFolderItem(item) &&
            !isSecretItem(item, loadSecretVideoPaths(context), loadSecretFolderPaths(context))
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
internal fun BindCapture(pv: PlayerView?, player: ExoPlayer, path: String, host: Window?) {
    val view = pv?.videoSurfaceView as? SurfaceView ?: return
    if (host == null) return
    DisposableEffect(view, player, path, host) {
        val source = Source(view, player, path, host)
        GlassesCapture.source = source
        onDispose {
            if (GlassesCapture.source === source) {
                GlassesCapture.source = null
                if (GlassesCapture.active != CaptureKind.Trace) GlassesCapture.stop("surface detached")
            }
        }
    }
}

internal object GlassesCapture {
    internal var source by mutableStateOf<Source?>(null)
    var window: Window? = null
    var open by mutableStateOf(false)
    var active by mutableStateOf<CaptureKind?>(null)
        private set
    var paused by mutableStateOf(false)
    var seconds by mutableIntStateOf(0)
    var preview by mutableStateOf<File?>(null)
    var status by mutableStateOf("")
    private var stopping = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val indicator get() = if (active == null) "Capture" else
        (if (paused) "Paused" else "● ${active?.name}") + " ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    fun stop(reason: String) {
        if (active == null || stopping) return
        GlassesTrace.event("capture end requested $reason")
        stopping = true
    }

    fun directory(context: Context) = File(context.cacheDir, "share/glasses/" +
        android.net.Uri.encode(ProfileStore.activeProfileId()).replace(".", "_"))

    fun start(context: Context, kind: CaptureKind, selection: FrameSize? = null, logs: Boolean = false) {
        if (active != null || window == null || ParentalPolicy.isKids) return
        val target = if (kind == CaptureKind.Trace) null else source?.takeIf { it.valid() } ?: return
        val profile = ProfileStore.activeProfileId()
        val privacyRevision = secretVisibilityRevision.get()
        val app = context.applicationContext
        val dir = directory(app)
        val original = target?.size
        val size = selection ?: original?.fit(3840, 2160)
        val mode = GlassesDisplay3d.active
        val sourceMode = ExternalPlayerHudState.sourceMode
        fun swapping() = ExternalPlayerHudState.swapAvailable && StereoModePrefs.swapEyesSelected
        val swap = swapping()
        val swapRevision = StereoModePrefs.swapRevision
        val trace = logs || kind == CaptureKind.Trace
        val name = "Glasses-${System.currentTimeMillis()}"
        val file = File(dir, "$name.${kind.suffix}")
        val temp = File(dir, "$name.part")
        active = kind
        stopping = false
        paused = false
        seconds = 0
        status = "Preparing"
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    dir.listFiles()?.filter { it.extension == "part" }?.forEach { it.delete() }
                    check(dir.usableSpace > 32_000_000)
                }
                if (target != null && !target.allowed(app)) {
                    status = "Only public local library movies can be captured"
                    return@launch
                }
                fun current() = !stopping && !ParentalPolicy.isKids && profile == ProfileStore.activeProfileId() &&
                    window != null && (target == null || (target === source && secretVisibilityRevision.get() == privacyRevision && target.valid() &&
                    target.size == original && mode == GlassesDisplay3d.active && sourceMode == ExternalPlayerHudState.sourceMode &&
                    swapRevision == StereoModePrefs.swapRevision && swap == swapping()))
                if (!current()) {
                    status = "Output changed before capture"
                    return@launch
                }
                if (trace) GlassesTrace.startRecording()
                val start = SystemClock.elapsedRealtime()
                val clock = CaptureClock()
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
                                val encoder = Clip()
                                clip = encoder
                                encoder.begin(temp, checkNotNull(size))
                            }
                            status = "Capturing ${kind.name}"
                            GlassesTrace.event("capture $kind source=$original output=$size dual=$mode format=$sourceMode swap=$swap")
                            var held = false
                            while (current()) {
                                val now = SystemClock.elapsedRealtime()
                                if (!clock.tick(now - start, paused)) break
                                seconds = (clock.elapsed / 1000).toInt()
                                if (paused != held) {
                                    held = paused
                                    withContext(worker) { clip?.pause(held) }
                                    if (trace) GlassesTrace.pauseRecording(held)
                                }
                                if (held || target == null || frame == null) {
                                    delay(100)
                                    continue
                                }
                                if (!current()) break
                                val result = target.copy(frame, worker)
                                if (!current()) break
                                if (result != PixelCopy.SUCCESS) {
                                    GlassesTrace.event("PixelCopy stopped result=$result")
                                    if (count > 0) break
                                    error("No external frame available")
                                }
                                val written = withContext(worker) {
                                    if (count % 30 == 0) {
                                        if (dir.usableSpace < 16_000_000) return@withContext false
                                        if (Build.VERSION.SDK_INT >= 29 && power != null &&
                                            power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE)
                                            return@withContext false
                                    }
                                    if (kind == CaptureKind.Frame) {
                                        temp.outputStream().use { check(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                                    } else checkNotNull(clip).draw(frame)
                                    true
                                }
                                if (!written) {
                                    stop("storage or thermal limit")
                                    break
                                }
                                if (count++ % 30 == 0) GlassesTrace.event("capture frame=$count elapsedMs=${clock.elapsed}")
                                if (kind == CaptureKind.Frame) break
                                delay((34 - (SystemClock.elapsedRealtime() - now)).coerceAtLeast(1))
                            }
                        } finally {
                            withContext(worker) { clip?.close() }
                        }
                    }
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) { allocated?.recycle() }
                    if (trace) {
                        val data = GlassesTrace.finishRecording()
                        withContext(Dispatchers.IO) { File(dir, "$name.txt").writeText(data) }
                    }
                }
                if (target != null) {
                    check(count > 0 && target.allowed(app) && !ParentalPolicy.isKids &&
                        profile == ProfileStore.activeProfileId() && secretVisibilityRevision.get() == privacyRevision)
                    withContext(Dispatchers.IO) { check(temp.length() > 0 && temp.renameTo(file)) }
                }
                if (target != null) preview = file
                status = "Saved ${file.name} in Capture Gallery"
                if (target != null && Build.VERSION.SDK_INT >= 29) {
                    try {
                        withContext(Dispatchers.IO) {
                            check(profile == ProfileStore.activeProfileId() &&
                                secretVisibilityRevision.get() == privacyRevision && target.allowed(app))
                            publishCapture(app, file)
                        }
                        status = "Saved to device gallery · ${file.name}"
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        status = "Saved in Capture Gallery; device gallery export failed. Share from Gallery."
                    }
                }
            } catch (_: OutOfMemoryError) {
                GlassesTrace.event("capture allocation failed")
                status = "Insufficient memory for capture"
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                // Boundary for vendor codec, PixelCopy, database and filesystem errors.
                GlassesTrace.event("capture failed ${failure.javaClass.simpleName}")
                status = "Capture failed · ${failure.javaClass.simpleName}. Check output and free space."
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { temp.delete() }
                active = null
                paused = false
            }
        }
    }
}
