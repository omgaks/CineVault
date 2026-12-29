package com.sole.cinevault.picture.visual

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.glasses.GlassesTrace
import com.sole.cinevault.glasses.stereo.StereoPlaybackDetector
import com.sole.cinevault.glasses.stereo.StereoPlaybackMode
import com.sole.cinevault.picture.PictureContent
import com.sole.cinevault.picture.PictureEnhanceController
import com.sole.cinevault.picture.PictureHdrRouting
import com.sole.cinevault.picture.PicturePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Experimental switch (Settings › Quick switches). Off by default until validated on devices. */
object PictureVisualGate {
    private const val PREFS = "cinevault_picture_flags"
    private const val KEY = "picture_visual_detection"
    /** Experimental: stays off until accuracy and device performance are validated. */
    const val DEFAULT_ENABLED = false
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, DEFAULT_ENABLED)
    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }
}

private const val STABLE_PLAYBACK_MS = 10_000L
private const val RESUME_WAIT_MS = 30_000L

/**
 * Runs the experimental visual check for the current film. It is owned by the player's
 * composition: leaving the film, changing profile or turning Auto off cancels it, and the
 * cancellation propagates into the frame reader. It never touches the active player; it only
 * reads its state on the main thread. Heavy work runs on background dispatchers.
 */
@OptIn(UnstableApi::class)
@Composable
fun PictureVisualAnalysisEffect(
    controller: PictureEnhanceController, player: ExoPlayer, path: String, fileName: String, isStream: Boolean,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val auto = controller.settings.content == PictureContent.AUTO
    val enhancementOn = controller.settings.preset != PicturePreset.OFF
    val reanalyse = controller.reanalyseRequest
    LaunchedEffect(controller, path, auto, enhancementOn, reanalyse) {
        controller.visualStatus = null
        val gateOn = withContext(Dispatchers.IO) { PictureVisualGate.isEnabled(context) }
        // B10-06: b9 traces had no visual lines at all; every not-started case now says why.
        val notStarted = visualNotStartedReason(auto, enhancementOn, gateOn)
        GlassesTrace.event("picture visual ${notStarted?.let { "not started reason=\"$it\"" } ?: "scheduled"} " +
            "classifier=${PictureVisualAnalysis.CLASSIFIER_VERSION} reanalyse=${reanalyse > 0}")
        if (!auto || !enhancementOn) return@LaunchedEffect
        if (!gateOn) {
            // Discoverability only: Auto is in use, so say where the experimental check lives.
            controller.visualStatus = PictureVisualStatus.Off
            return@LaunchedEffect
        }
        controller.visualStatus = PictureVisualStatus.Waiting

        fun autoStillOn() = controller.settings.content == PictureContent.AUTO &&
            controller.settings.preset != PicturePreset.OFF
        fun eligibility(): VisualEligibility {
            val format = player.videoFormat
            return PictureVisualEligibility.check(
                path = path, isStream = isStream,
                protected = format?.drmInitData != null ||
                    player.currentMediaItem?.localConfiguration?.drmConfiguration != null,
                hdrSignalled = format == null || !PictureHdrRouting.eyeCopySafe(format),
                width = format?.width ?: 0, height = format?.height ?: 0, durationMs = player.duration,
                lowRamDevice = lowRamDevice(context),
            )
        }
        fun stopReason(): String? = eligibility().takeIf { !it.allowed }?.reason
            ?: PictureVisualEligibility.runtimeStop(
                sameTitle = controller.isCurrentTitle(path),
                autoStillOn = autoStillOn(),
                appVisible = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
                playbackUnderPressure = controller.playbackUnderPressure,
                devicePressure = devicePressure(context),
            )

        fun layoutNow(): PictureFrameLayout {
            val format = player.videoFormat
            return when (StereoPlaybackDetector.detect(fileName, fileName, format?.width, format?.height).mode) {
                StereoPlaybackMode.SIDE_BY_SIDE -> PictureFrameLayout.SIDE_BY_SIDE
                StereoPlaybackMode.TOP_BOTTOM -> PictureFrameLayout.TOP_BOTTOM
                else -> PictureFrameLayout.FLAT
            }
        }

        // 0. A remembered result: apply at once only while nothing has visibly played yet,
        //    otherwise through the controller's calm-moment rule. No decoder is opened.
        // B11-04: wait for the authoritative format too, so stereo packing comes from the real
        // source size, not the file name alone, before any cache key is built.
        var waitedForDuration = 0L
        while ((player.duration <= 0L || player.videoFormat == null) && waitedForDuration < STABLE_PLAYBACK_MS) {
            delay(250L)
            waitedForDuration += 250L
        }
        val freshLook = reanalyse > 0 && !controller.canReanalyse(path)
        if (freshLook && player.duration > 0L) {
            val forgetLayout = layoutNow()
            val forgetDuration = player.duration
            withContext(Dispatchers.IO) {
                PictureVisualCache.forget(context, VisualIdentity.read(context, path, forgetLayout, forgetDuration))
            }
        }
        if (freshLook) GlassesTrace.event("picture visual reanalyse bypass=cache layout=${layoutNow()}")
        if (player.duration > 0L && player.videoFormat != null && !freshLook) {
            // Player state is read here on the main thread; only file and cache work moves off it.
            val earlyLayout = layoutNow()
            val earlyDuration = player.duration
            val early = withContext(Dispatchers.IO) {
                PictureVisualCache.load(context, VisualIdentity.read(context, path, earlyLayout, earlyDuration))
            }
            if (early != null) {
                GlassesTrace.event("picture visual cache=hit content=${early.content} confidence=${early.confidence}")
                if (controller.isCurrentTitle(path)) {
                    controller.offerVisual(path, early, immediate = !player.isPlaying || player.currentPosition < 3_000L)
                    controller.visualStatus = PictureVisualStatus.of(early, cached = true)
                }
                return@LaunchedEffect
            }
        }

        // 1. Wait for ten seconds of stable playback (no buffering, seeking or pause).
        var stableFor = 0L
        while (stableFor < STABLE_PLAYBACK_MS) {
            delay(1_000L)
            stableFor = if (player.isPlaying && player.playbackState == Player.STATE_READY) stableFor + 1_000L else 0L
        }

        // 2. Eligibility (and device/playback state) checked before anything is opened.
        stopReason()?.let {
            GlassesTrace.event("picture visual skipped reason=\"$it\"")
            controller.visualStatus = PictureVisualStatus.Skipped(it)
            return@LaunchedEffect
        }

        // 3. Packed 3D: analyse one eye, never the side-by-side or top/bottom pair.
        val layout = layoutNow()
        val durationMs = player.duration
        val identity = withContext(Dispatchers.IO) { VisualIdentity.read(context, path, layout, durationMs) }

        controller.visualStatus = PictureVisualStatus.Analysing
        var finished = false
        try {
            val mayContinue: suspend () -> Boolean = {
                withContext(Dispatchers.Main.immediate) {
                    var waited = 0L
                    var settled = true
                    // Defer during buffering, seeking or pause; give up if it does not settle.
                    while (!(player.isPlaying && player.playbackState == Player.STATE_READY)) {
                        if (waited >= RESUME_WAIT_MS) {
                            settled = false
                            break
                        }
                        delay(1_000L)
                        waited += 1_000L
                    }
                    val stop = if (settled) stopReason() else "playback did not resume"
                    if (stop != null) GlassesTrace.event("picture visual stopped reason=\"$stop\"")
                    stop == null
                }
            }
            GlassesTrace.event("picture visual identity layout=$layout formatKnown=${player.videoFormat != null} fresh=$freshLook")
            val outcome = PictureVisualAnalysis.run(
                context, identity, durationMs, RetrieverFrameSource(context, path), mayContinue, bypassCache = freshLook)
            when (outcome) {
                is VisualOutcome.Skipped -> {
                    GlassesTrace.event("picture visual skipped reason=\"${outcome.reason}\"")
                    controller.visualStatus = PictureVisualStatus.Skipped(outcome.reason)
                    finished = true
                }
                is VisualOutcome.Done -> {
                    val v = outcome.verdict
                    GlassesTrace.event(
                        "picture visual content=${v.content} confidence=${v.confidence} accepted=${v.accepted} " +
                            "rejected=${v.rejected} votes=${v.votes} ms=${outcome.durationMs} layout=$layout " +
                            "cache=${if (outcome.fromCache) "hit" else "miss"} classifier=${PictureVisualAnalysis.CLASSIFIER_VERSION} reason=\"${v.reason}\"")
                    // Both remembered and fresh results go through the controller's calm-moment rule.
                    if (controller.isCurrentTitle(path)) {
                        controller.offerVisual(path, v, immediate = false)
                        controller.visualStatus = PictureVisualStatus.of(v, outcome.fromCache)
                        finished = true
                    }
                }
            }
        } finally {
            // Runs on cancellation too; the cancellation itself still propagates.
            if (!finished) controller.visualStatus = null
        }
    }
}

private fun lowRamDevice(context: Context): Boolean =
    (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true

/** A reason to stop now (heat or low memory), or null when the device is comfortable. */
private fun devicePressure(context: Context): String? {
    if (Build.VERSION.SDK_INT >= 29) {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (power != null && power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) return "device is warm"
    }
    val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
    val memory = ActivityManager.MemoryInfo()
    activity.getMemoryInfo(memory)
    return if (memory.lowMemory) "low memory" else null
}

/** Why the visual check won't start for this title, or null when it is scheduled. */
internal fun visualNotStartedReason(auto: Boolean, enhancementOn: Boolean, gateOn: Boolean): String? = when {
    !auto -> "content is chosen manually"
    !enhancementOn -> "Picture enhancement is off"
    !gateOn -> "experimental switch is off"
    else -> null
}
