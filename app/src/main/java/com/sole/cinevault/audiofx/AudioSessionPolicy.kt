package com.sole.cinevault.audiofx

internal enum class SessionAction { RELEASE, KEEP, BIND }

internal fun sessionAction(current: Int, incoming: Int): SessionAction = when {
    incoming <= 0 -> SessionAction.RELEASE
    current == incoming -> SessionAction.KEEP
    else -> SessionAction.BIND
}

internal fun audioPath(enabled: Boolean, session: Int, effects: Int, recentPcm: Boolean): String = when {
    !enabled -> "Audio FX off"
    session <= 0 -> "Waiting for playback audio"
    effects == 0 -> "No controllable effects on this route"
    !recentPcm -> "No recent PCM · paused or bypass possible"
    else -> "PCM received · $effects effects enabled by Android"
}

/** Route notifications must never immediately re-enable a rejected effect chain. */
internal class EffectGuard {
    var blocked = false
        private set

    fun reset() { blocked = false }
    fun reject() { blocked = true }
    fun canAttach(enabled: Boolean, session: Int) = !blocked && enabled && session > 0

    fun initialize(configure: () -> Unit, rollback: (String) -> Unit) {
        if (blocked) return
        try {
            configure()
        } catch (failure: RuntimeException) {
            reject()
            rollback(failure.javaClass.simpleName)
        }
    }
}
