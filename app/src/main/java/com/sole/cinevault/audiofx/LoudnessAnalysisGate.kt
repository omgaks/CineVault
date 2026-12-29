package com.sole.cinevault.audiofx

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * B12-07: one current loudness request per controller.
 *
 * b11 trace line 1544 caught the main thread blocked for 2 s inside MediaExtractor.seekTo: the
 * whole window decode ran on the caller's (main) dispatcher. The decode now runs on an IO
 * dispatcher. A native extractor call can't be interrupted, so a request that is replaced while
 * it is still inside native code finishes in the background and its result is discarded: only
 * the request that is still current for the same file and the same player may apply gain.
 *
 * At most one stale request can still be finishing next to the current one, because a request
 * only starts when the file or player changes and the decode loop checks cancellation between
 * buffers.
 */
internal class LoudnessAnalysisGate {
    private var generation = 0L
    private var current: Ticket? = null

    data class Ticket(val generation: Long, val path: String, val owner: Any?)

    /** Null when this file and player already have a request running. */
    fun begin(path: String, owner: Any?): Ticket? {
        current?.let { if (it.path == path && it.owner === owner) return null }
        return Ticket(++generation, path, owner).also { current = it }
    }

    fun isCurrent(ticket: Ticket, path: String?, owner: Any?): Boolean =
        current == ticket && ticket.path == path && ticket.owner === owner

    /** Ends [ticket]; a newer request keeps running. True when it was the current one. */
    fun finish(ticket: Ticket): Boolean {
        if (current != ticket) return false
        current = null
        return true
    }

    /** Player released or file changed: every running request becomes stale. */
    fun invalidate() { current = null }

    val running get() = current != null
}

internal enum class LoudnessOutcome { APPLIED, NO_AUDIO, NOT_MEASURABLE, STALE, FAILED }

/**
 * The analysis sequence without Android types, so the threading and stale-result rules are
 * testable: [extract] and [measure] run on [io] / [compute]; [apply] runs on the caller's
 * dispatcher only when [stillCurrent] holds after the work.
 */
internal suspend fun <S, R> runLoudnessAnalysis(
    io: CoroutineDispatcher,
    compute: CoroutineDispatcher,
    extract: suspend () -> S?,
    measure: (S) -> R?,
    stillCurrent: () -> Boolean,
    apply: (R) -> Unit,
): LoudnessOutcome {
    val samples = try {
        withContext(io) { extract() }
    } catch (failure: kotlinx.coroutines.CancellationException) {
        throw failure
    } catch (_: Exception) {
        return LoudnessOutcome.FAILED
    } ?: return if (stillCurrent()) LoudnessOutcome.NO_AUDIO else LoudnessOutcome.STALE
    val result = withContext(compute) { measure(samples) }
    if (!stillCurrent()) return LoudnessOutcome.STALE
    if (result == null) return LoudnessOutcome.NOT_MEASURABLE
    apply(result)
    return LoudnessOutcome.APPLIED
}
