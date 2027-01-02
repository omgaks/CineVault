package com.sole.cinevault.picture.stereo.research

/**
 * CV27-R05 research prototype, not app code. What "Adaptive" could do that Balanced doesn't.
 *
 * Balanced means: always Balanced, and only the existing protection may ease or stop it. Lite means: always Lite.
 * Adaptive starts at the best level and watches the whole picture budget, not only the rebuild. It eases early,
 * before frames are lost, takes the step that saves most and shows least first, and may return once things stay calm.
 * Admission, the 12.5 ms limit and the heat stop stay with the existing code: this can only choose less work than they allow.
 */
enum class WorkLevel(val rebuild: String, val pictureShare: Float, val rebuildShare: Float) {
    FULL("Balanced", 1f, 1f),
    /** The picture pass without the six far clarity reads and the double resample (tools/stereovision/picture_cost.py: 77%). */
    EASED("Balanced", .77f, 1f),
    /** Lite in the isolated device test took about 40% of Balanced. */
    LIGHT("Lite", .77f, .40f);
}

/** One report, every few seconds of real playing time. Milliseconds are the slow (nine in ten) values, null when the GPU has no clock. */
data class WorkReading(val playedMs: Long, val frameMs: Float, val lostShare: Float, val heat: Int, val rebuildMs: Float? = null, val pictureMs: Float? = null)

data class WorkChoice(val level: WorkLevel, val reason: String)

class StereoAdaptive(private val highest: WorkLevel = WorkLevel.FULL) {
    companion object {
        /** Of one frame, for both passes together. The decoder, the screen and everything else need the rest. */
        const val EASE_AT = .70f
        /** Below EASE_AT by a clear margin, so one guess that is a little wrong does not undo itself. The owner's own film needs 53%. */
        const val RETURN_BELOW = .60f
        const val LOST = .02f
        const val MODERATE = 2              // Android: PowerManager.THERMAL_STATUS_MODERATE
        const val SETTLE_MS = 6_000L
        const val EASE_AFTER_MS = 10_000L
        const val CALM_MS = 60_000L
        /** After this many returns that had to be undone it stays down for the film. */
        const val MAX_UNDONE = 2
    }
    var choice = WorkChoice(highest, "room to spare"); private set
    private var sinceChange = 0L; private var busy = 0L; private var calm = 0L; private var undone = 0; private var returned = false

    /** What [to] would take, guessed from what the level in use takes now. */
    private fun share(r: WorkReading, to: WorkLevel = choice.level): Float? {
        val a = r.rebuildMs ?: return null; val b = r.pictureMs ?: return null; if (r.frameMs <= 0f) return null
        val now = choice.level; return (a * to.rebuildShare / now.rebuildShare + b * to.pictureShare / now.pictureShare) / r.frameMs
    }

    /** True when the level changed. A change needs no restart: both passes read their level between two frames. */
    fun report(r: WorkReading): Boolean {
        sinceChange += r.playedMs
        if (sinceChange < SETTLE_MS) return false                                  // the change itself may cost a few frames
        val warm = r.heat >= MODERATE; val full = share(r); val why = when {
            warm -> "the device is warm"; r.lostShare > LOST -> "frames were lost"; full != null && full > EASE_AT -> "little time left for each frame"; else -> null }
        if (why != null) { calm = 0; busy += r.playedMs; val down = WorkLevel.entries.getOrNull(choice.level.ordinal + 1)
            return if (busy < EASE_AFTER_MS || down == null) false else { if (returned) undone++; move(down, why, false) } }
        busy = 0; calm += r.playedMs
        if (returned && calm >= CALM_MS) returned = false                          // the return held, so it no longer counts as a try
        val up = WorkLevel.entries.getOrNull(choice.level.ordinal - 1)?.takeIf { it >= highest } ?: return false
        // Without a GPU clock there is nothing to predict with, so it doesn't climb: a blind try could cost frames.
        val then = share(r, up) ?: return false
        return if (undone >= MAX_UNDONE || calm < CALM_MS * (1 + undone) || then >= RETURN_BELOW) false else move(up, "room to spare", true)
    }
    private fun move(to: WorkLevel, why: String, up: Boolean): Boolean { choice = WorkChoice(to, why); sinceChange = 0; busy = 0; calm = 0; returned = up; return true }
}
