package com.sole.cinevault.network

import com.sole.cinevault.steppedVolume
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal interface RenderingControl {
    suspend fun volume(): Int?
    suspend fun muted(): Boolean?
    suspend fun setVolume(volume: Int): DlnaCommandResult
    suspend fun setMute(muted: Boolean): DlnaCommandResult
}

internal data class AudioReadback(val volume: Int?, val muted: Boolean?, val confirmed: Boolean)

/** A stale request produces no UI state. Never retry a write after an ambiguous response. */
internal suspend fun RenderingControl.readChangeVerify(
    step: Int, toggle: Boolean, displayedMute: Boolean?, current: () -> Boolean,
): AudioReadback? {
    val context = currentCoroutineContext()
    fun valid(): Boolean {
        context.ensureActive()
        return current()
    }
    if (!valid() || (toggle && step != 0)) return null
    val initial = volume()
    if (!valid()) return null
    val muted = muted()
    if (!valid()) return null
    if (!toggle && step == 0) return AudioReadback(initial, muted, false)
    val next = steppedVolume(initial, step)
    val response = when {
        next != null && next != initial -> setVolume(next)
        toggle && muted != null && displayedMute == muted -> setMute(!muted)
        else -> return AudioReadback(initial, muted, false)
    }
    if (!valid()) return null
    val after = if (toggle) initial else volume()
    if (!valid()) return null
    val state = if (toggle) this.muted() else muted
    if (!valid()) return null
    val matches = if (toggle) state != null && state != muted else after == next
    return AudioReadback(after, state, matches && response == DlnaCommandResult.ACCEPTED)
}
