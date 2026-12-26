package com.sole.cinevault

/** Resource budgets are independent of ABI. Keep decoder, shader and route probes at point of use. */
internal data class DeviceBudget(val compact: Boolean) {
    val previewKb = (if (compact) 6 else 20) * 1024
    val thumbnailKb = (if (compact) 10 else 28) * 1024
    val parallelMetadata = if (compact) 2 else 6
    /** Covers one 10 s step back without reading again. Kept data counts towards the memory limit (B13-01). */
    val backBufferMs = if (compact) 5_000 else 15_000
    val maxBufferMs = if (compact) 25_000 else 50_000

    companion object {
        fun resolve(lowRam: Boolean, totalBytes: Long, heapMb: Int) = DeviceBudget(
            lowRam || totalBytes in 1L..(2L shl 30) || heapMb in 1..128
        )
    }
}

internal fun televisionMode(uiTv: Boolean, leanback: Boolean, tvFeature: Boolean, fireTv: Boolean) =
    uiTv || leanback || tvFeature || fireTv

internal fun googleServicesReady(status: () -> Int): Boolean = try {
    status() == 0
} catch (_: RuntimeException) {
    false
} catch (_: LinkageError) {
    false
}

/** Load only after an explicit speech request. Native failure must not affect normal playback. */
internal fun speechRuntimeReady(load: () -> Unit): Boolean = try {
    load()
    true
} catch (_: LinkageError) {
    false
} catch (_: SecurityException) {
    false
}
