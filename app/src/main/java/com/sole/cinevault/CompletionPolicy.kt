package com.sole.cinevault

internal fun nextPlaylistIndex(index: Int, size: Int): Int? =
    if (index >= 0 && index < size - 1) index + 1 else null

internal fun resumeCheckpoint(position: Long, ended: Boolean, stream: Boolean): Long? =
    if (ended || stream) null else position.coerceAtLeast(0L)

/** An EBML parser failure isn't a decoder failure or evidence of a completed movie. */
internal fun invalidVarint(error: Throwable?): Boolean = generateSequence(error) { it.cause }
    .take(8).any { it.message?.contains("No valid varint length mask found", ignoreCase = true) == true }

/**
 * Bounded recovery for a damaged Matroska element: resume a little past it, then further, then
 * stop. Never past the last few seconds of a known duration: a damaged tail is reported, not
 * treated as the end of the film (b8 Age of Ultron failed at 2:16:50 and again at the very end).
 */
internal fun containerSkipTarget(position: Long, duration: Long, attempt: Int): Long? {
    val step = when (attempt) { 0 -> 3_000L; 1 -> 15_000L; else -> return null }
    if (position < 0 || position > Long.MAX_VALUE - step) return null
    val target = position + step
    if (duration > 0 && target >= duration - 5_000L) return null
    return target
}

/** Error text for diagnostics: no paths, URIs or file names. */
internal fun sanitizedCause(text: String?): String? = text
    ?.replace(Regex("""(content|file|https?|smb|sftp)://\S+"""), "<uri>")
    ?.replace(Regex("""/(storage|sdcard|data|mnt)/\S+"""), "<path>")
    ?.replace(Regex("""[^\s/]+\.(mkv|mp4|m4v|avi|webm|ts|mov)\b""", RegexOption.IGNORE_CASE), "<file>")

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

// Owned by one player/title. A seek landing on a previous keyframe is not a new retry budget.
internal class ContainerRecovery {
    var attempts = 0
        private set
    private var anchor: Long? = null

    fun claim(position: Long, duration: Long, seekable: Boolean): Long? {
        if (!seekable || position < 0 || duration <= 0) return null
        if (anchor?.let { position - it > 120_000L } == true) {
            attempts = 0
            anchor = null
        }
        val target = containerSkipTarget(position, duration, attempts) ?: return null
        if (anchor == null) anchor = position
        attempts++
        return target
    }
}
