package com.sole.cinevault.audiofx

/**
 * B12-09: Android documents PresetReverb as an auxiliary effect. It is created on the output mix
 * (session 0, which needs the install-time MODIFY_AUDIO_SETTINGS permission) and a player feeds
 * it only after attaching to its effect id with a send level. b11 inserted it on the playback
 * session instead, never attached a send and never read the preset back, so a selected preset
 * could be inaudible while the UI showed it as chosen.
 *
 * Owner rules: only CineVault's own track is attached; an output-mix effect another app controls
 * is never changed; None/off, a new owner, release or failure sends zero (detach). Requested,
 * applied and unsupported are reported separately; nothing else (global sound, device volume,
 * other apps' effects) is touched.
 */
internal enum class ReverbState { OFF, APPLIED, IN_USE_ELSEWHERE, UNSUPPORTED, FAILED }

internal sealed interface ReverbSend {
    data class Attach(val effectId: Int, val sendLevel: Float) : ReverbSend
    data object Detach : ReverbSend
}

/** What one reverb instance reports after configuration; abstract so tests need no device. */
internal interface ReverbEffectHandle {
    val id: Int
    fun hasControl(): Boolean
    /** Sets the preset and enabled flag; returns false when Android rejected either. */
    fun apply(preset: Short, enabled: Boolean): Boolean
    /** The preset Android reports back, or null when it cannot be read. */
    fun readPreset(): Short?
    fun release()
}

internal data class ReverbDecision(val state: ReverbState, val send: ReverbSend)

internal object ReverbRouting {
    const val SEND_LEVEL = 1f

    /**
     * [effect] null means the output-mix reverb could not be created on this device or route.
     * [requestedPreset] PRESET_NONE (0) or a disabled Audio Studio always detaches.
     */
    fun decide(effect: ReverbEffectHandle?, requestedPreset: Short, studioEnabled: Boolean): ReverbDecision {
        val wanted = studioEnabled && requestedPreset != NONE
        if (!wanted) {
            effect?.let { if (it.hasControlSafe()) it.applySafe(NONE, false) }
            return ReverbDecision(ReverbState.OFF, ReverbSend.Detach)
        }
        if (effect == null) return ReverbDecision(ReverbState.UNSUPPORTED, ReverbSend.Detach)
        if (!effect.hasControlSafe()) return ReverbDecision(ReverbState.IN_USE_ELSEWHERE, ReverbSend.Detach)
        if (!effect.applySafe(requestedPreset, true)) return ReverbDecision(ReverbState.FAILED, ReverbSend.Detach)
        val readBack = runCatching { effect.readPreset() }.getOrNull()
        if (readBack != requestedPreset) return ReverbDecision(ReverbState.FAILED, ReverbSend.Detach)
        return ReverbDecision(ReverbState.APPLIED, ReverbSend.Attach(effect.id, SEND_LEVEL))
    }

    fun label(state: ReverbState): String = when (state) {
        ReverbState.OFF -> "Off"
        ReverbState.APPLIED -> "Applied · CineVault audio only"
        ReverbState.IN_USE_ELSEWHERE -> "Not applied · another app controls the device reverb"
        ReverbState.UNSUPPORTED -> "Not supported on this device or output"
        ReverbState.FAILED -> "Not applied · Android rejected the preset"
    }

    private const val NONE: Short = 0
    private fun ReverbEffectHandle.hasControlSafe() = runCatching { hasControl() }.getOrDefault(false)
    private fun ReverbEffectHandle.applySafe(preset: Short, enabled: Boolean) =
        runCatching { apply(preset, enabled) }.getOrDefault(false)
}

/** The real PresetReverb on the output mix. Creation may throw (no permission, unsupported). */
internal class OutputMixReverb private constructor(private val effect: android.media.audiofx.PresetReverb) : ReverbEffectHandle {
    override val id: Int get() = effect.id
    override fun hasControl() = effect.hasControl()
    override fun apply(preset: Short, enabled: Boolean): Boolean {
        effect.preset = preset
        return effect.setEnabled(enabled) == android.media.audiofx.AudioEffect.SUCCESS
    }
    override fun readPreset(): Short? = effect.preset
    override fun release() = effect.release()

    companion object {
        fun create(): OutputMixReverb? = runCatching {
            OutputMixReverb(android.media.audiofx.PresetReverb(0, 0))
        }.getOrNull()
    }
}
