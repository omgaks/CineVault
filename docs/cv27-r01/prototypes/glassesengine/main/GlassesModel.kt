package com.sole.cinevault.glasses.engine

/** Where a claim comes from. A claim never moves up this list without a new event. */
enum class Evidence {
    NONE,
    /** From a mock. Never shown to the owner as real. */
    SIMULATED,
    /** The maker says so in writing. Says nothing about the glasses connected now. */
    DOCUMENTED,
    /** Read from Android's display or audio lists. The glasses themselves said nothing. */
    OBSERVED_BY_ANDROID,
    CONFIRMED_BY_USER,
    /** The glasses answered with their own mode. */
    CONFIRMED_BY_HARDWARE,
}

enum class EyeMode {
    UNKNOWN,
    /** Ordinary wide-screen timing. Usually 2D, but a 1920x1080 Half SBS mode looks the same to Android. */
    ORDINARY_FRAME,
    TWO_D,
    FULL_SBS,
    HALF_SBS;

    val is3d get() = this == FULL_SBS || this == HALF_SBS
}

data class ModeClaim(val mode: EyeMode, val evidence: Evidence)

enum class Capability { READ_MODE, SET_MODE, BRIGHTNESS, VOLUME, HEAD_TRACKING }

data class CapabilityClaim(val capability: Capability, val evidence: Evidence)

enum class DisplayKind { GLASSES, TV, MONITOR }

/** [productKey] names a model, never one physical unit. [id] is Android's and is reused. */
data class DisplayFacts(val id: Int, val name: String?, val productKey: String?, val width: Int, val height: Int)

enum class AudioKind { GLASSES, HDMI, BLUETOOTH, WIRED, BUILT_IN, UNKNOWN }

/** What the screen shape shows, using the same 3:1 rule as GlassesDisplay3d.kt. */
fun observedMode(width: Int, height: Int): ModeClaim = when {
    width <= 0 || height <= 0 -> ModeClaim(EyeMode.UNKNOWN, Evidence.NONE)
    width.toFloat() / height >= 3f -> ModeClaim(EyeMode.FULL_SBS, Evidence.OBSERVED_BY_ANDROID)
    else -> ModeClaim(EyeMode.ORDINARY_FRAME, Evidence.OBSERVED_BY_ANDROID)
}

data class ModeEntry(val model: String, val mode: EyeMode, val width: Int, val height: Int, val evidence: Evidence)

/** Modes a model is said, or was seen, to have. Listing a mode never means that it is on now. */
class ModeRegistry(private val entries: Set<ModeEntry> = emptySet()) {
    fun add(entry: ModeEntry) = ModeRegistry(entries + entry)
    fun of(model: String) = entries.filter { it.model == model }

    /** True when this timing could be more than one mode, so the shape alone cannot decide. */
    fun ambiguous(model: String, width: Int, height: Int) =
        of(model).filter { it.width == width && it.height == height }.map { it.mode }.distinct().size > 1
}
