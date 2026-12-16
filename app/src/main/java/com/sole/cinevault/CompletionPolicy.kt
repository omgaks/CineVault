package com.sole.cinevault

internal fun nextPlaylistIndex(index: Int, size: Int): Int? =
    if (index >= 0 && index < size - 1) index + 1 else null

internal fun resumeCheckpoint(position: Long, ended: Boolean, stream: Boolean): Long? =
    if (ended || stream) null else position.coerceAtLeast(0L)

/** An EBML parser failure isn't a decoder failure or evidence of a completed movie. */
internal fun invalidVarint(error: Throwable?): Boolean = generateSequence(error) { it.cause }
    .take(8).any { it.message?.contains("No valid varint length mask found", ignoreCase = true) == true }

internal fun retryCheckpoint(position: Long, error: Throwable?): Long =
    if (invalidVarint(error)) (position.coerceAtLeast(0L) - 30_000L).coerceAtLeast(0L) else position

// Never infer completion from a percentage. A checkpoint exactly at known EOF cannot resume.
// Do not delete the old row or mark watched merely for an EOF seek.
internal fun startupPosition(saved: Long, duration: Long): Long =
    if (duration > 0 && saved == duration) 0 else saved.coerceAtLeast(0)

internal class CompletionLatch {
    private var consumed = false
    fun accept(local: Boolean, validItem: Boolean, error: Boolean): Boolean {
        if (!local || !validItem || error || consumed) return false
        consumed = true
        return true
    }

    fun playing() { consumed = false }
}
