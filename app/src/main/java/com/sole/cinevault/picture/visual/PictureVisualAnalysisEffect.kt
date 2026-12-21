package com.sole.cinevault.picture.visual

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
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
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }
}

private const val STABLE_PLAYBACK_MS = 10_000L
private const val RESUME_WAIT_MS = 30_000L

/**
 * Runs the experimental visual check for the current film, inside the player's composition so
 * it is cancelled automatically when the film, profile or Auto setting changes. It never touches
 * the active player: it only reads its state, and frames come from a separate background read.
 */
@OptIn(UnstableApi::class)
@Composable
fun PictureVisualAnalysisEffect(
    controller: PictureEnhanceController, player: ExoPlayer, path: String, fileName: String, isStream: Boolean,
) {
    val context = LocalContext.current
    val auto = controller.settings.content == PictureContent.AUTO
    val enhancementOn = controller.settings.preset != PicturePreset.OFF
    LaunchedEffect(controller, path, auto, enhancementOn) {
        controller.visualStatus = null
        if (!PictureVisualGate.isEnabled(context) || !auto || !enhancementOn) return@LaunchedEffect

        // Library metadata and the safe fallback stay in charge while this is pending.
        withContext(Dispatchers.IO) { PictureVisualCache.load(context, path) }?.let { remembered ->
            GlassesTrace.event("picture visual cache=hit content=${remembered.content} confidence=${remembered.confidence}")
            controller.offerVisual(path, remembered, immediate = true)
            return@LaunchedEffect
        }

        // 1. Wait for ten seconds of stable playback (no buffering, seeking or pause).
        var stableFor = 0L
        while (stableFor < STABLE_PLAYBACK_MS) {
            delay(1_000L)
            stableFor = if (player.isPlaying && player.playbackState == Player.STATE_READY) stableFor + 1_000L else 0L
        }

        // 2. Only eligible sources: local or SAF, not protected, not HDR, not above 4K.
        val format = player.videoFormat
        val eligibility = PictureVisualEligibility.check(
            path = path, isStream = isStream,
            protected = format?.drmInitData != null ||
                player.currentMediaItem?.localConfiguration?.drmConfiguration != null,
            hdrSignalled = format == null || !PictureHdrRouting.eyeCopySafe(format),
            width = format?.width ?: 0, height = format?.height ?: 0, durationMs = player.duration,
        )
        if (!eligibility.allowed) {
            GlassesTrace.event("picture visual skipped reason=\"${eligibility.reason}\"")
            return@LaunchedEffect
        }

        // 3. Packed 3D: analyse one eye, never the side-by-side or top/bottom pair.
        val layout = when (StereoPlaybackDetector.detect(fileName, fileName, format?.width, format?.height).mode) {
            StereoPlaybackMode.SIDE_BY_SIDE -> PictureFrameLayout.SIDE_BY_SIDE
            StereoPlaybackMode.TOP_BOTTOM -> PictureFrameLayout.TOP_BOTTOM
            else -> PictureFrameLayout.FLAT
        }

        controller.visualStatus = "Analysing picture…"
        val mayContinue: suspend () -> Boolean = mayContinue@{
            var waited = 0L
            // Defer during buffering, seeking or pause; give up if it does not settle.
            while (!(player.isPlaying && player.playbackState == Player.STATE_READY)) {
                if (waited >= RESUME_WAIT_MS) return@mayContinue false
                delay(1_000L)
                waited += 1_000L
            }
            devicePressure(context)?.let {
                GlassesTrace.event("picture visual stopped reason=\"$it\"")
                return@mayContinue false
            }
            true
        }
        val outcome = PictureVisualAnalysis.run(
            context, path, player.duration, layout, RetrieverFrameSource(context, path), mayContinue)
        controller.visualStatus = null
        when (outcome) {
            is VisualOutcome.Skipped -> GlassesTrace.event("picture visual skipped reason=\"${outcome.reason}\"")
            is VisualOutcome.Done -> {
                val v = outcome.verdict
                GlassesTrace.event(
                    "picture visual content=${v.content} confidence=${v.confidence} accepted=${v.accepted} " +
                        "rejected=${v.rejected} votes=${v.votes} ms=${outcome.durationMs} layout=$layout reason=\"${v.reason}\"")
                controller.offerVisual(path, v, immediate = false)
            }
        }
    }
}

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
