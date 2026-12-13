package com.sole.cinevault.glasses

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A film selected in the Presentation for the Activity to open. */
internal class ExternalPlayRequest(
    val video: com.sole.cinevault.library.VideoFile,
    val mediaType: String,
    val episodeList: List<com.sole.cinevault.VideoWithMetadata>,
)

/** These flags describe UI destinations. The Activity always owns playback. */
internal object GlassesFilmOwner {
    /** The tablet is showing the real player screen. */
    var hostShowsPlayer by mutableStateOf(false)

    /** The glasses copy is showing the real player screen. */
    var externalShowsPlayer by mutableStateOf(false)

    /** Set by the glasses copy and consumed once by the host. */
    var request by mutableStateOf<ExternalPlayRequest?>(null)

    fun take(): ExternalPlayRequest? {
        val r = request
        request = null
        return r
    }
}

/** Pure rule: should a film start be handed to the glasses copy instead of the tablet? */
internal fun shouldOpenFilmOnGlasses(isHostCopy: Boolean, glassesSessionActive: Boolean): Boolean =
    isHostCopy && glassesSessionActive
