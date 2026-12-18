package com.sole.cinevault.glasses.audio

internal enum class CineAudioRouteKind { GLASSES, HDMI, BLUETOOTH, WIRED, BUILTIN, OTHER }

internal data class CineAudioRouteDevice(
    val id: Int,
    val kind: CineAudioRouteKind,
    val name: String,
    val isSink: Boolean = true,
)

internal enum class CineAudioRouteReason {
    GLASSES_PREFERRED, SYSTEM_EXTERNAL_FALLBACK, BUILTIN_FALLBACK, SYSTEM_DEFAULT
}

internal data class CineAudioRouteDecision(
    val preferredDeviceId: Int?,
    val reason: CineAudioRouteReason,
)

internal object CineAudioRoutePolicy {
    fun decide(
        devices: List<CineAudioRouteDevice>,
        glassesSessionActive: Boolean,
    ): CineAudioRouteDecision {
        if (!glassesSessionActive) {
            return CineAudioRouteDecision(null, CineAudioRouteReason.SYSTEM_DEFAULT)
        }
        val sinks = devices.filter { it.isSink }
        fun first(kind: CineAudioRouteKind) = sinks.firstOrNull { it.kind == kind }

        first(CineAudioRouteKind.GLASSES)?.let {
            return CineAudioRouteDecision(it.id, CineAudioRouteReason.GLASSES_PREFERRED)
        }
        listOf(CineAudioRouteKind.HDMI, CineAudioRouteKind.BLUETOOTH, CineAudioRouteKind.WIRED)
            .firstNotNullOfOrNull(::first)?.let {
                return CineAudioRouteDecision(it.id, CineAudioRouteReason.SYSTEM_EXTERNAL_FALLBACK)
            }
        first(CineAudioRouteKind.BUILTIN)?.let {
            return CineAudioRouteDecision(it.id, CineAudioRouteReason.BUILTIN_FALLBACK)
        }
        return CineAudioRouteDecision(null, CineAudioRouteReason.SYSTEM_DEFAULT)
    }
}

internal fun hotPlugHeadphones(devices: List<CineAudioRouteDevice>, added: Set<Int>, previous: Int?): Int? {
    val outputs = devices.filter { it.isSink && it.kind in setOf(CineAudioRouteKind.BLUETOOTH, CineAudioRouteKind.WIRED) }
    return outputs.firstOrNull { it.id in added }?.id ?: previous?.takeIf { id -> outputs.any { it.id == id } }
}

/** Ephemeral choices only. A recycled Android ID must also match the original sink. */
internal fun retainedOutput(choice: CineAudioRouteDevice?, available: List<CineAudioRouteDevice>) =
    choice?.takeIf { it.isSink && it in available }

internal fun resolveOutput(outputs: List<CineAudioRouteDevice>, glasses: Boolean,
                          manual: CineAudioRouteDevice?, headphones: Int?, remote: Boolean): Int? {
    if (remote) return null
    return retainedOutput(manual, outputs)?.id
        ?: headphones?.takeIf { glasses && hotPlugHeadphones(outputs, emptySet(), it) != null }
        ?: CineAudioRoutePolicy.decide(outputs, glasses).preferredDeviceId
}
