package com.sole.cinevault.glasses.continuity

/**
 * B12-01 / Continuity: what a physical glasses 2D<->3D switch looks like to Android, from public
 * DisplayManager callbacks only.
 *
 * Research (Android 16 QPR2 DisplayManager): EXTERNAL_DISPLAY_CONNECTION_PREFERENCE_ASK/DESKTOP/
 * MIRROR exist, keyed by the display's unique id, but both
 * setExternalDisplayConnectionPreference (MANAGE_DISPLAYS) and the getter are @hide: not SDK, not
 * for apps. CineVault never reads or writes them and never answers the system prompt.
 *
 * Hypothesis to test with owner traces: Vivo X300 Pro keeps the same logical display and reports
 * a mode change (or re-adds it with a remembered per-display preference), while Xiaomi Pad 7
 * removes the display and adds a new one per switch (b10/b11 traces: one remove/add per switch),
 * which Android treats as a fresh connection that asks again. The classifier below records which
 * pattern each device shows, so the guided recovery can be chosen by evidence, not by brand.
 */
internal enum class DisplayTransition {
    /** Same display id, new mode or size: no reconnection, no system prompt expected. */
    MODE_CHANGE_SAME_DISPLAY,
    /** Removed then re-added quickly with the same product identity: a link reset. */
    RECONNECT_SAME_PRODUCT,
    /** Re-added as a different product identity, or after a long gap: treat as a new display. */
    NEW_DISPLAY,
    /** Removed and not back yet. */
    DISCONNECTED,
}

internal data class DisplaySnapshot(
    val displayId: Int,
    /** Short hash of public DeviceProductInfo (manufacturer PnP id, product id, year); "-" when unknown. */
    val productHash: String,
    val width: Int,
    val height: Int,
    val refreshHz: Float,
)

/** Process-wide counts for error attribution (b11 Vivo: three errors after 12 reconnects). */
internal object DisplayContinuityCounters {
    @Volatile var reconnects = 0
}

/** Pure state machine fed by display callbacks; deterministic for tests. */
internal class DisplayContinuityTracker(private val reconnectWindowMs: Long = 8_000) {
    private var current: DisplaySnapshot? = null
    private var lastRemoved: DisplaySnapshot? = null
    private var removedAtMs = 0L

    fun added(snapshot: DisplaySnapshot, nowMs: Long): DisplayTransition {
        val previous = lastRemoved
        current = snapshot
        lastRemoved = null
        if (previous == null) return DisplayTransition.NEW_DISPLAY
        val quick = nowMs - removedAtMs <= reconnectWindowMs
        val sameProduct = previous.productHash != "-" && previous.productHash == snapshot.productHash
        if (quick) DisplayContinuityCounters.reconnects++
        return if (quick && sameProduct) DisplayTransition.RECONNECT_SAME_PRODUCT else DisplayTransition.NEW_DISPLAY
    }

    fun changed(snapshot: DisplaySnapshot): DisplayTransition? {
        val before = current ?: return null
        if (before.displayId != snapshot.displayId) return null
        current = snapshot
        val moved = before.width != snapshot.width || before.height != snapshot.height ||
            kotlin.math.abs(before.refreshHz - snapshot.refreshHz) > 0.5f
        return if (moved) DisplayTransition.MODE_CHANGE_SAME_DISPLAY else null
    }

    fun removed(displayId: Int, nowMs: Long): DisplayTransition? {
        val before = current?.takeIf { it.displayId == displayId } ?: return null
        current = null
        lastRemoved = before
        removedAtMs = nowMs
        return DisplayTransition.DISCONNECTED
    }
}

/** Stable short hash, never the raw identity (AGENTS: no device names or identifiers in traces). */
internal fun productHash(pnpId: String?, productId: String?, year: Int): String {
    if (pnpId.isNullOrBlank() && productId.isNullOrBlank()) return "-"
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest("$pnpId|$productId|$year".toByteArray())
    return digest.take(3).joinToString("") { "%02x".format(it) }
}
