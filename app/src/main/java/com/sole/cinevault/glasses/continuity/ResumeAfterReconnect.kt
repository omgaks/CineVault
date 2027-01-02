package com.sole.cinevault.glasses.continuity

/**
 * B13-11: a film CineVault paused only because the glasses' screen went away plays on when the
 * glasses are back. Switching the glasses between 2D and 3D removes their screen for a moment
 * (1.5 to 7 s in the b12 traces), so every switch used to end with a stopped film.
 *
 * It resumes only its own pause: the same film, not touched since, within [windowMs] of the last
 * disconnect. A 3D film waits while the glasses came back in 2D and the return-to-3D reminder shows.
 */
internal class ResumeAfterReconnect(private val windowMs: Long = 45_000) {
    private var film: String? = null
    private var at = 0L

    fun paused(film: String, nowMs: Long) { this.film = film; at = nowMs }

    /** The glasses went away again before playback resumed, for example 3D to 2D and back. */
    fun lostAgain(nowMs: Long) { if (film != null) at = nowMs }

    fun forget() { film = null }

    fun shouldPlay(film: String, alreadyPlaying: Boolean, waitingFor3d: Boolean, nowMs: Long): Boolean {
        if (this.film == null) return false
        if (this.film != film || alreadyPlaying || nowMs - at > windowMs) { forget(); return false }
        if (waitingFor3d) return false
        forget()
        return true
    }
}
