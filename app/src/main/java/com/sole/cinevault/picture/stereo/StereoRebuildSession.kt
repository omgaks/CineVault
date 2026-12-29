package com.sole.cinevault.picture.stereo

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.sole.cinevault.CineVaultToast
import com.sole.cinevault.glasses.GlassesTrace
import com.sole.cinevault.picture.LiveGpuTiming
import com.sole.cinevault.glasses.stereo.PackingChoice
import java.util.concurrent.atomic.AtomicLong

/**
 * Everything the experiment needs to remember for one player: the switch, the device check, the tier, dropped
 * frames, heat and what is really installed. The picture controller only asks [plan], reports [installed] and rebuilds
 * its chain when [reinstall] is called. [chainLive] is false whenever the controller has no picture chain at
 * all. All calls are on the player's thread.
 */
@OptIn(UnstableApi::class)
internal class StereoRebuildSession(
    private val context: Context, private val player: ExoPlayer,
    /** Whether the playing film is the bound, unprotected local file, and the layout saved for it. */
    private val saved: () -> Pair<Boolean, PackingChoice?>,
    private val chainLive: () -> Boolean,
    /** Asks the controller again what the next chain would do. */
    private val next: () -> StereoRebuildPlan?, private val reinstall: () -> Unit,
) {
    private var trial: Any? = null
    /** A Test Lab run may ask for one tier only; it still has to pass every rule. */
    private var only: StereoTier? = null
    private val requested get() = trial != null || StereoRebuildFlag.requested
    private var dropsSeen = 0L
    private var thermalStatus = -1
    private val guard = StereoRebuildGuard()
    private var released = false
    private var checking = false
    private var gpu: StereoGpu? = null
    private var installedNow = false
    private val inChain get() = installedNow && chainLive()
    private val main by lazy { android.os.Handler(player.applicationLooper) }
    /** When the chain or the tier last changed. */
    private var changedAtMs = 0L
    /** Read by the GPU thread before every frame. */
    @Volatile private var tier = StereoTier.BALANCED
    /** True while the film is paused and ready: the only time the device is tested. Read by the test's own thread. */
    @Volatile private var quiet = false
    private var armed = false
    private val test = Runnable { armed = false; if (quiet && !released && gpu == null && !inChain && last.reason == StereoRebuildPolicy.PAUSE) check() }
    private var generation = 0
    private var frames = AtomicLong()
    private var lastFrame = AtomicLong(C.TIME_UNSET)
    private var heat: Any? = null
    private var last = StereoRebuildPlan(false, "off")

    private val drops = object : AnalyticsListener {
        override fun onEvents(player: Player, events: AnalyticsListener.Events) {
            if (events.containsAny(AnalyticsListener.EVENT_PLAY_WHEN_READY_CHANGED, AnalyticsListener.EVENT_PLAYBACK_STATE_CHANGED)) settle()
        }

        // The chain can be set up before the film's format is known, or while the player restarts. The answer was
        // "waiting" then, so it is asked once more now; the device check starts from there too.
        override fun onVideoInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format, reuse: DecoderReuseEvaluation?) {
            main.post {
                if (!released && requested && chainLive() && !inChain && last.reason == StereoRebuildPolicy.NO_FORMAT && next()?.runs == true) reinstall()
            }
        }

        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (inChain) dropsSeen += droppedFrames
            if (inChain && guard.dropped(droppedFrames, elapsedMs, player.videoFormat?.frameRate ?: 0f, SystemClock.elapsedRealtime() - changedAtMs)) ease("too many dropped frames")
        }
    }

    init {
        StereoRebuildFlag.load(context)
        player.addAnalyticsListener(drops)
        if (Build.VERSION.SDK_INT >= 29) (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.let { power ->
            thermalStatus = power.currentThermalStatus
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                thermalStatus = status
                if (!released && inChain) when {
                    status >= PowerManager.THERMAL_STATUS_SEVERE -> { guard.stop(StereoRebuildPolicy.HOT); fallBack() }
                    // Getting warm: do less before it gets hot. If there is nothing lighter, go on until it is.
                    status >= PowerManager.THERMAL_STATUS_MODERATE && lighter() != null -> ease(StereoRebuildPolicy.HOT)
                }
            }
            power.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
            heat = listener
        }
    }

    /** What the next chain should do. Null while the switch is off: the planner then behaves as if this didn't exist. */
    private val preference get() = if (trial != null) only else StereoRebuildFlag.preferred

    fun prefer(value: StereoTier?) {
        if (released || trial != null || StereoRebuildFlag.preferred == value) return
        StereoRebuildFlag.prefer(context, value)
        if (!requested) return
        val desired = next()
        if ((desired?.runs == true) != inChain || (inChain && desired?.tier != tier)) reinstall()
    }

    private fun ceiling() = maxOf(guard.ceiling, preference ?: StereoTier.BALANCED,
        if (Build.VERSION.SDK_INT >= 29 && thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE)
            StereoTier.LITE else StereoTier.BALANCED)

    fun plan(sideBySide: Boolean, verifiedSdr: Boolean, underPressure: Boolean): StereoRebuildPlan? {
        if (!requested) return null
        if (Build.VERSION.SDK_INT >= 29 && thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE)
            guard.stop(StereoRebuildPolicy.HOT)
        val source = source(verifiedSdr)
        // Pressure keeps it from starting. Once it runs, dropped frames and heat decide, so it can't flap.
        fun decide() = StereoRebuildPolicy.plan(true, sideBySide, source, gpu, underPressure && !inChain, guard.stopped,
            ceiling = ceiling(), checking = checking).let { p -> if (only != null && p.runs && p.tier != only) StereoRebuildPlan(false, "this device is too slow for the tier asked for") else p }
        var plan = decide()
        // The device is asked only for a film that would really use it.
        if (gpu == null && !plan.runs && StereoRebuildPolicy.plan(true, sideBySide, source, ANY_GPU, false, null).runs) {
            gpu = StereoRebuildCheck.stored(context)
            plan = decide()
        }
        last = plan
        if (gpu == null && plan.reason == StereoRebuildPolicy.PAUSE) settle()
        return plan
    }

    /** What is in the chain now, for the Lab: never what would be chosen for the next one. */
    fun shown(next: StereoRebuildPlan?): StereoRebuildPlan? = when {
        next == null -> null
        next.runs && !inChain -> StereoRebuildPlan(false, "not started: switch it off and on again")
        !next.runs && inChain -> StereoRebuildPlan(true, "still running until the picture is set up again")
        else -> next
    }

    // A late GL callback retains only the counters of its own pass.
    fun effect(): HalfSbsRebuildEffect {
        val count = AtomicLong()
        val pts = AtomicLong(C.TIME_UNSET)
        frames = count
        lastFrame = pts
        last.tier?.let { tier = it }
        return HalfSbsRebuildEffect({ tier }) { time -> pts.set(time); count.incrementAndGet() }
    }

    fun installed(rebuilds: Boolean) {
        if (rebuilds != inChain) GlassesTrace.event("3d detail rebuild effective=$rebuilds")
        installedNow = rebuilds
        changedAtMs = SystemClock.elapsedRealtime()
        generation++
        frames.set(0)
        lastFrame.set(C.TIME_UNSET)
        guard.installed()
    }

    fun newFilm() {
        trial = null
        only = null
        dropsSeen = 0
        guard.newFilm()
        installedNow = false
    }

    /** From the Lab. The chain is set up again only when it would really change. */
    fun set(on: Boolean) {
        trial = null
        only = null
        StereoRebuildFlag.set(context, on)
        if (on) {
            guard.newFilm()
            // Asked again: an answer that kept the rebuild from running is measured afresh.
            if (gpu != null && source(verifiedSdr = true) != null && StereoTier.entries.none(::fits)) { StereoRebuildCheck.forget(context); gpu = null }
        }
        GlassesTrace.event("3d detail rebuild requested=$on")
        if ((next()?.runs == true) != inChain) reinstall()
    }

    /** Measures the device again. It starts as soon as the film is paused, and never makes the film pause. */
    fun measureAgain() {
        if (released || checking || inChain) return
        StereoRebuildCheck.forget(context)
        gpu = null
        next()
    }

    /** One Test Lab run, without touching the saved switch; with [tier], only that one. */
    fun startTrial(token: Any, tier: StereoTier? = null) {
        if (released || trial != null || guard.stopped != null) return
        trial = token
        only = tier
        val desired = next()
        if (desired?.runs == true && (!inChain || desired.tier != this.tier)) reinstall()
    }

    fun endTrial(token: Any) {
        if (trial !== token) return
        trial = null
        only = null
        if (!released) {
            val restored = next()
            if ((restored?.runs == true) != inChain || (inChain && restored?.tier != tier)) reinstall()
        }
    }

    fun metrics() = "drops=$dropsSeen thermal=$thermalStatus"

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
        val choice = if (known && answer?.works == true && source != null) StereoTier.entries.firstOrNull {
            (StereoRebuildPolicy.cost(source, answer, it) ?: Float.MAX_VALUE) <= StereoRebuildPolicy.limit(source)
        } else null
        return StereoRebuildState(
            requested = requested, effective = inChain,
            reason = if (!requested) "off" else (shown(last) ?: last).reason,
            stopped = guard.stopped,
            layout = source?.let { StereoRebuildPolicy.layout(it) } ?: StereoLayoutProof.WAITING,
            deviceCheck = when {
                checking -> StereoDeviceCheck.CHECKING
                answer == null -> StereoDeviceCheck.NOT_CHECKED
                answer.works -> StereoDeviceCheck.PASSED
                else -> StereoDeviceCheck.valueOf((answer.fault ?: StereoGpu.Fault.FAILED).name)
            },
            thermal = thermalStatus.takeIf { it >= 0 }?.let { StereoRebuildState.thermalName(it) }, generation = generation,
            benchmark = answer?.takeIf { it.timings.isNotEmpty() }?.let { a ->
                val shown = if (inChain) tier else last.tier ?: choice ?: a.timings.last().tier
                val ms = a.timings.firstOrNull { it.tier == shown } ?: a.timings.last()
                StereoBenchmark(ms.slowMs, source?.let { StereoRebuildPolicy.cost(it, a, shown) }, source?.let { StereoRebuildPolicy.limit(it) }, a.timings)
            },
            playback = StereoPlayback(frames.get(), lastFrame.get().takeIf { it != C.TIME_UNSET }, dropsSeen,
                LiveGpuTiming.read(LiveGpuTiming.Part.REBUILD)?.typicalMs),
            tier = tier.takeIf { inChain }, ceiling = ceiling(),
            frameRate = f?.frameRate?.takeIf { it.isFinite() && it in 1f..240f },
            temporary = trial != null, requestedTier = preference,
            benchmarkTier = choice,
            eyes = if (known) listOf(listOf(0, 0, w / 2, h), listOf(w / 2, 0, w, h)) else emptyList(),
            outputWidth = (w * 2).takeIf { inChain && known }, outputHeight = h.takeIf { inChain && known },
        )
    }

    /** For the Lab, only while the switch is on. The isolated test and real playback stay on separate lines. */
    fun facts(): List<Pair<String, String>> {
        if (!requested) return emptyList()
        val s = state()
        return listOf(
            "Request" to (if (s.temporary) "Test Lab" else "Saved") + " · " + (s.requestedTier?.label ?: "Adaptive"),
            "Speed test choice" to (s.benchmarkTier?.label ?: "None"),
            "3D detail rebuild" to if (s.effective) "On · ${s.tier?.label} · ${s.frames} frames rebuilt, ${s.playback.droppedFrames} dropped (any cause)" else "Requested, not running · ${s.reason}",
            "3D layout" to s.layout.label,
            "Graphics check" to when (s.deviceCheck) {
                StereoDeviceCheck.PASSED -> "Passed"
                StereoDeviceCheck.NOT_CHECKED -> "Not done yet"
                StereoDeviceCheck.CHECKING -> "Running"
                else -> "Not passed"
            },
            "Rebuild speed test" to (s.benchmark?.timings?.takeIf { it.isNotEmpty() }?.joinToString(", ") {
                "%s %.1f ms%s".format(java.util.Locale.getDefault(), it.tier.label, it.slowMs, if (it.reliable) "" else " (unsteady)")
            }?.let { t -> "$t per frame on a test picture" + (s.benchmark?.filmLimitMs?.let { " · limit %.1f ms".format(java.util.Locale.getDefault(), it) } ?: "") + ". Not playback speed" } ?: "Not available"),
            "Heat" to (s.thermal?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Not available"),
        )
    }

    fun release() {
        released = true
        quiet = false
        main.removeCallbacks(test)
        player.removeAnalyticsListener(drops)
        if (Build.VERSION.SDK_INT >= 29) (heat as? PowerManager.OnThermalStatusChangedListener)?.let {
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.removeThermalStatusListener(it)
        }
        heat = null
    }

    private fun source(verifiedSdr: Boolean): StereoRebuildSource? = player.videoFormat?.let { f ->
        val (local, choice) = saved()
        StereoRebuildSource(f.width, f.height, f.pixelWidthHeightRatio, f.frameRate, f.rotationDegrees,
            verifiedSdr = verifiedSdr && f.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION, protectedFilm = f.drmInitData != null,
            confirmed = choice, local = local)
    }

    private fun lighter() = StereoTier.entries.firstOrNull { it > tier && fits(it) }

    private fun fits(t: StereoTier): Boolean {
        val film = source(verifiedSdr = true) ?: return false
        return (StereoRebuildPolicy.cost(film, gpu ?: return false, t) ?: return false) <= StereoRebuildPolicy.limit(film)
    }

    /** Too much for this device now: go on with the lighter tier from the next frame, or end the rebuild for this film. */
    private fun ease(reason: String) {
        val next = if (only != null) { guard.stop(reason); null } else guard.ease(tier, reason, ::fits)
        if (next == null) return fallBack()
        tier = next
        changedAtMs = SystemClock.elapsedRealtime()
        GlassesTrace.event("3d detail rebuild tier=${next.name.lowercase()} reason=${if (reason == StereoRebuildPolicy.HOT) "heat" else "dropped frames"}")
    }

    private fun fallBack() {
        GlassesTrace.event("3d detail rebuild stopped reason=${if (guard.stopped == StereoRebuildPolicy.HOT) "heat" else "dropped frames"}")
        CineVaultToast.show(context, "3D detail rebuild stopped to keep playback smooth")
        // Not from inside the player's own report.
        val ticket = generation
        main.post { if (!released && installedNow && generation == ticket) reinstall() }
    }

    /**
     * The device is tested only while the film rests: paused and loaded, for a moment already. During playback the
     * decoder, the picture pass and the screen share the GPU, and a test then would read too slow and cost frames.
     */
    private fun settle() {
        val now = !released && !player.playWhenReady && player.playbackState == Player.STATE_READY
        quiet = now
        val wanted = now && requested && gpu == null && !checking
        if (wanted == armed) return
        armed = wanted
        main.removeCallbacks(test)
        if (wanted) main.postDelayed(test, 700)
    }

    private fun check() {
        if (checking) return
        checking = true
        GlassesTrace.event("3d detail rebuild check started")
        Thread({
            val answer = StereoRebuildCheck.run(context.applicationContext) { quiet }
            main.post {
                checking = false
                // Null: the film started again. The next pause tries once more.
                gpu = answer
                if (!released && requested && !inChain && next()?.runs == true) reinstall()
            }
        }, "3d-rebuild-check").start()
    }

    private companion object {
        val ANY_GPU = StereoGpu(true, null, listOf(StereoTiming(StereoTier.BALANCED, 0.001f, 0.001f, 0f, 0f, 0f, null, StereoTiming.MIN_SAMPLES)))
    }
}
