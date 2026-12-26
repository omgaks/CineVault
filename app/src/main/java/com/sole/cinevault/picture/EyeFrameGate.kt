package com.sole.cinevault.picture

/**
 * B13-03: keeps the glasses black until a frame made by the NEW eye layout is on screen.
 *
 * Installing the layout restarts the video pipeline. The last frame of the old pipeline stays on
 * the surface meanwhile, and the surface has already been resized for the new layout, so that old
 * frame was shown stretched for 0.4 to 0.9 s at every start (b12 trace 6262, 13:56:52.907 to .363).
 *
 * "First frame" alone isn't proof: the old pipeline's own first-frame message can still arrive
 * after the restart. The old renderer always reports being switched off in between, so a frame
 * counts only after that, or when it was clearly drawn later (so black can never stay on).
 */
internal class EyeFrameGate(private val lateMs: Long = 250L) {
    var pending = false
        private set
    private var oldStopped = false
    private var since = 0L

    fun restarted(nowMs: Long) { pending = true; oldStopped = false; since = nowMs }
    fun rendererStopped() { oldStopped = true }

    /** Returns true when this frame opens the picture. */
    fun frameShown(renderedAtMs: Long): Boolean {
        if (!pending || !(oldStopped || renderedAtMs - since > lateMs)) return false
        pending = false
        return true
    }

    fun abandon() { pending = false }
}
