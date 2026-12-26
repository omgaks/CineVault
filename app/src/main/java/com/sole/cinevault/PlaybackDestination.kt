package com.sole.cinevault

/** Source (including Nearby) and surface (tablet or glasses) never acquire transport ownership. */
internal enum class PlaybackDestination { LOCAL, CAST, DLNA, CONFLICT }

internal fun destination(castConfirmed: Boolean, dlnaConfirmed: Boolean) = when {
    castConfirmed && dlnaConfirmed -> PlaybackDestination.CONFLICT
    castConfirmed -> PlaybackDestination.CAST
    dlnaConfirmed -> PlaybackDestination.DLNA
    else -> PlaybackDestination.LOCAL
}

internal class DestinationLease {
    var owner = PlaybackDestination.LOCAL
        private set
    var generation = 0L
        private set
    private var identity: String? = null

    fun bind(next: PlaybackDestination, path: String): Long {
        if (owner != next || identity != path) {
            generation++
            owner = next
            identity = path
        }
        return generation
    }

    fun accepts(ticket: Long, path: String) = generation == ticket && identity == path &&
        owner != PlaybackDestination.CONFLICT
}

internal fun completedNextIndex(autoplay: Boolean, index: Int, count: Int): Int? =
    if (autoplay) nextPlaylistIndex(index, count) else null

/** A near-end checkpoint is insufficient evidence, even if this title was watched in the past. */
internal fun canWriteLocalCheckpoint(remote: Boolean, completed: Boolean, stream: Boolean) =
    !remote && !completed && !stream

/** A stale stop acknowledgement, background return or unknown position cannot authorize autoplay. */
internal fun mayResumeAfterStop(
    confirmed: Boolean,
    wasPlaying: Boolean,
    position: Long?,
    foreground: Boolean,
): Boolean = confirmed && wasPlaying && position != null && position >= 0 && foreground

internal fun sameReturnTarget(
    expectedRevision: Long, actualRevision: Long,
    expectedPath: String, actualPath: String,
    expectedProfile: String, actualProfile: String,
    stillRemote: Boolean,
): Boolean = !stillRemote && expectedRevision == actualRevision &&
    expectedPath == actualPath && expectedProfile == actualProfile

internal fun allowHostStart(pausedReturn: Boolean, restoredReceiver: Boolean, remote: Boolean) =
    !pausedReturn && !restoredReceiver && !remote
