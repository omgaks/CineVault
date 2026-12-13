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
