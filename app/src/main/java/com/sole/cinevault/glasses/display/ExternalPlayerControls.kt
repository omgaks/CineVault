package com.sole.cinevault.glasses.display

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the glasses controls can ask the REAL player screen (on the tablet side of the app) to
 * do. VideoPlayerScreen fills these in; the glasses never own a second player, they send
 * commands to the one that exists. Play, pause, seek, speed and audio tracks go straight to
 * the shared ExoPlayer instead.
 */
internal object ExternalPlayerCommands {
    var back: (() -> Unit)? = null
    var next: (() -> Unit)? = null
    var previous: (() -> Unit)? = null
    var setSubtitles: ((Boolean) -> Unit)? = null
    var hasEpisodes by mutableStateOf(false)
    var subtitlesOn by mutableStateOf(false)

    /** Bumped on every glasses control press so the tablet does not auto-hide mid-use. */
    var interactionKey by mutableIntStateOf(0)

    private var lastTouchedAt = Long.MIN_VALUE / 2

    /** Throttled so a moving finger or Halo restarts the timer without recomposing every frame. */
    fun touched(now: Long = android.os.SystemClock.uptimeMillis()) {
        if (interactionShouldCount(lastTouchedAt, now)) {
            lastTouchedAt = now
            interactionKey++
        }
    }

    fun clear() {
        back = null
        next = null
        previous = null
        setSubtitles = null
        hasEpisodes = false
        subtitlesOn = false
    }
}

/** 0..1 across the seek bar to a film position. */
internal fun seekPositionMs(fraction: Float, durationMs: Long): Long =
    (fraction.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()

/** One interaction bump per [windowMs] is enough to restart a 9 s inactivity timer. */
internal fun interactionShouldCount(last: Long, now: Long, windowMs: Long = 400L): Boolean = now - last >= windowMs
