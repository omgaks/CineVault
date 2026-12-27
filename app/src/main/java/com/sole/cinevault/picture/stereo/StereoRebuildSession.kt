package com.sole.cinevault.picture.stereo

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.sole.cinevault.CineVaultToast
import com.sole.cinevault.glasses.GlassesTrace
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Everything the experiment needs to remember for one player: the switch, the device check, dropped frames,
 * heat and what is really installed. The picture controller only asks [plan], reports [installed] and rebuilds
 * its chain when [reinstall] is called. [chainLive] is false whenever the controller has no picture chain at
 * all. All calls are on the player's thread.
 */
@OptIn(UnstableApi::class)
internal class StereoRebuildSession(
    private val context: Context, private val player: ExoPlayer,
    /** The film's own address, only to look up the layout saved for it. Never kept, shown or logged. */
    private val path: () -> String,
    private val chainLive: () -> Boolean, private val next: () -> StereoRebuildPlan?, private val reinstall: () -> Unit,
) {
    private val guard = StereoRebuildGuard()
    private var released = false
    private var checking = false
    private var gpu: StereoGpu? = null
    private var installedNow = false
    private val inChain get() = installedNow && chainLive()
    private val main by lazy { android.os.Handler(player.applicationLooper) }
    private var installedAtMs = 0L
    private var generation = 0
    private val frames = AtomicLong()
    private val lastFrame = AtomicLong(C.TIME_UNSET)
    private var dropped = 0L
    private val scope = MainScope()
    private var heat: Any? = null
    private var last = StereoRebuildPlan(false, "off")

    private val drops = object : AnalyticsListener {
        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (inChain) dropped += droppedFrames
            if (inChain && guard.dropped(droppedFrames, elapsedMs, player.videoFormat?.frameRate ?: 0f, SystemClock.elapsedRealtime() - installedAtMs)) fallBack()
        }
    }

    init {
        StereoRebuildFlag.load(context)
        player.addAnalyticsListener(drops)
        if (Build.VERSION.SDK_INT >= 29) (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.let { power ->
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                if (!released && inChain && status >= PowerManager.THERMAL_STATUS_SEVERE) { guard.stop(StereoRebuildPolicy.HOT); fallBack() }
            }
            power.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
            heat = listener
        }
        // A layout confirmed, changed or forgotten during the film takes effect at once.
        scope.launch {
            snapshotFlow { StereoModePrefs.confirmedRevision }.drop(1).collectLatest {
                // The player first follows the new layout itself (it may leave side by side).
                delay(400)
                if (!released && StereoRebuildFlag.requested && chainLive() && (next()?.runs == true) != inChain) reinstall()
            }
        }
    }

    /** What the next chain should do. Null while the switch is off: the planner then behaves as if this didn't exist. */
    fun plan(sideBySide: Boolean, verifiedSdr: Boolean, underPressure: Boolean): StereoRebuildPlan? {
        if (!StereoRebuildFlag.requested) return null
        val source = source(verifiedSdr)
        // Pressure keeps it from starting. Once it runs, dropped frames and heat decide, so it can't flap.
        fun decide() = StereoRebuildPolicy.plan(true, sideBySide, source, gpu, underPressure && !inChain, guard.stopped,
            hot = !inChain && (thermal() ?: 0) >= PowerManager.THERMAL_STATUS_SEVERE)
        var plan = decide()
        // The device is asked only for a film that would really use it.
        if (gpu == null && !plan.runs && StereoRebuildPolicy.plan(true, sideBySide, source, ANY_GPU, false, null).runs) {
            gpu = StereoRebuildCheck.stored(context)
            if (gpu == null) check() else plan = decide()
        }
        last = plan
        return plan
    }

    /** What is in the chain now, for the Lab: never what would be chosen for the next one. */
    fun shown(next: StereoRebuildPlan?): StereoRebuildPlan? = when {
        next == null -> null
        next.runs && !inChain -> StereoRebuildPlan(false, "not started: switch it off and on again")
        !next.runs && inChain -> StereoRebuildPlan(true, "still running until the picture is set up again")
        else -> next
    }

    fun effect() = HalfSbsRebuildEffect { time -> frames.incrementAndGet(); lastFrame.set(time) }

    fun installed(rebuilds: Boolean) {
        if (rebuilds != inChain) GlassesTrace.event("3d detail rebuild effective=$rebuilds")
        installedNow = rebuilds
        installedAtMs = SystemClock.elapsedRealtime()
        generation++
        frames.set(0)
        lastFrame.set(C.TIME_UNSET)
        dropped = 0
        guard.installed()
    }

    fun newFilm() {
        guard.newFilm()
        installedNow = false
    }

    /** From the Lab. The chain is set up again only when it would really change. */
    fun set(on: Boolean) {
        StereoRebuildFlag.set(context, on)
        if (on) {
            guard.newFilm()
            // A slow or failed answer may have been a busy moment: ask again when the owner asks again.
            if (gpu?.let { StereoRebuildCheck.lasting(it) } == false) gpu = null
        }
        GlassesTrace.event("3d detail rebuild requested=$on")
        if ((next()?.runs == true) != inChain) reinstall()
    }

    /** The GPU gave up on the chain. True when this pass was in it: the caller then sets up the chain without it. */
    fun failed(): Boolean {
        if (!inChain) return false
        guard.stop("the graphics driver reported a fault")
        GlassesTrace.event("3d detail rebuild stopped reason=failed")
        return true
    }

    fun state(): StereoRebuildState {
        val f = player.videoFormat
        val w = f?.width ?: 0
        val h = f?.height ?: 0
        val known = w > 1 && h > 0
        val source = if (known) source(verifiedSdr = false) else null
        val answer = gpu ?: StereoRebuildCheck.stored(context)
        return StereoRebuildState(
            requested = StereoRebuildFlag.requested, effective = inChain,
            reason = if (!StereoRebuildFlag.requested) "off" else (shown(last) ?: last).reason,
            stopped = guard.stopped,
            layout = source?.let { StereoRebuildPolicy.layout(it) } ?: StereoLayoutProof.PENDING,
            deviceCheck = when {
                checking -> StereoDeviceCheck.CHECKING
                answer == null -> StereoDeviceCheck.NOT_CHECKED
                answer.works -> StereoDeviceCheck.PASSED
                else -> StereoDeviceCheck.valueOf((answer.fault ?: StereoGpu.Fault.FAILED).name)
            },
            thermal = thermal()?.let { StereoRebuildState.thermalName(it) }, generation = generation,
            benchmark = answer?.frameMs?.let { StereoBenchmark(it, source?.let { s -> StereoRebuildPolicy.cost(s, answer) }, source?.let { s -> StereoRebuildPolicy.limit(s) }) },
            playback = StereoPlayback(frames.get(), lastFrame.get().takeIf { it != C.TIME_UNSET }, dropped),
            eyes = if (known) listOf(listOf(0, 0, w / 2, h), listOf(w / 2, 0, w, h)) else emptyList(),
            outputWidth = (w * 2).takeIf { inChain && known }, outputHeight = h.takeIf { inChain && known },
        )
    }

    /** For the Lab, only while the switch is on. The isolated test and real playback stay on separate lines. */
    fun facts(): List<Pair<String, String>> {
        if (!StereoRebuildFlag.requested) return emptyList()
        val s = state()
        return listOf(
            "3D detail rebuild" to if (s.effective) "On · ${s.playback.framesRebuilt} frames rebuilt, ${s.playback.droppedFrames} dropped (any cause)" else "Requested, not running · ${s.reason}",
            "3D layout" to s.layout.label,
            "Graphics check" to when (s.deviceCheck) {
                StereoDeviceCheck.PASSED -> "Passed"
                StereoDeviceCheck.NOT_CHECKED -> "Not done yet"
                StereoDeviceCheck.CHECKING -> "Running"
                else -> "Not passed"
            },
            "Rebuild speed test" to (s.benchmark?.let { "%.1f ms per frame, tested alone without a film. Not playback speed".format(java.util.Locale.getDefault(), it.isolatedGpuMs) } ?: "Not available"),
            "Heat" to (s.thermal?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Not available"),
        )
    }

    fun release() {
        released = true
        scope.cancel()
        player.removeAnalyticsListener(drops)
        if (Build.VERSION.SDK_INT >= 29) (heat as? PowerManager.OnThermalStatusChangedListener)?.let {
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.removeThermalStatusListener(it)
        }
        heat = null
    }

    private fun thermal(): Int? =
        if (Build.VERSION.SDK_INT >= 29) (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.currentThermalStatus else null

    private fun source(verifiedSdr: Boolean): StereoRebuildSource? = player.videoFormat?.let { f ->
        StereoRebuildSource(f.width, f.height, f.pixelWidthHeightRatio, f.frameRate, f.rotationDegrees,
            verifiedSdr = verifiedSdr && f.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION, protectedFilm = f.drmInitData != null,
            confirmed = StereoModePrefs.confirmedLookup(context)(path()), signalled = f.stereoMode == C.STEREO_MODE_LEFT_RIGHT)
    }

    private fun fallBack() {
        GlassesTrace.event("3d detail rebuild stopped reason=${if (guard.stopped == StereoRebuildPolicy.HOT) "heat" else "dropped frames"}")
        CineVaultToast.show(context, "3D detail rebuild stopped to keep playback smooth")
        // Not from inside the player's own report.
        main.post { if (!released && installedNow) reinstall() }
    }

    private fun check() {
        if (checking) return
        checking = true
        Thread({
            val answer = StereoRebuildCheck.run(context.applicationContext)
            main.post {
                checking = false
                gpu = answer
                if (!released && StereoRebuildFlag.requested && !inChain && last.reason == CHECKING && answer.works) reinstall()
            }
        }, "3d-rebuild-check").start()
    }

    private companion object {
        val ANY_GPU = StereoGpu(true, 0.001f, null)
        const val CHECKING = StereoRebuildPolicy.CHECKING
    }
}
