package com.sole.cinevault.picture.visual

import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent

/**
 * What the experimental "look at the film" check is doing for the current title, shown as one
 * small line in Picture Studio. Words only: no frames, titles or paths.
 */
sealed class PictureVisualStatus(val label: String, val busy: Boolean = false) {
    /** Auto is on, the experimental switch is off: says where to find it. */
    object Off : PictureVisualStatus("Look at the film: off (Settings › Quick switches)")
    object Waiting : PictureVisualStatus("Look at the film: waiting for 10 s of smooth playback", busy = true)
    object Analysing : PictureVisualStatus("Looking at the film…", busy = true)
    // B11-04: this line is the raw pixel result only (experimental), fresh or remembered. The
    // category actually applied, its confidence and source stay on the Auto line above it.
    class Done(content: PictureContent, confidence: PictureConfidence, cached: Boolean) : PictureVisualStatus(
        "Pixel check (experimental): ${content.label} · ${confidence.name.lowercase()} · " + if (cached) "remembered" else "fresh")
    class Inconclusive(cached: Boolean) : PictureVisualStatus(
        "Pixel check (experimental): no clear answer · " + if (cached) "remembered" else "fresh")
    class Skipped(reason: String) : PictureVisualStatus("Look at the film skipped: $reason")

    companion object {
        fun of(verdict: VisualVerdict, cached: Boolean): PictureVisualStatus =
            verdict.content?.let { Done(it, verdict.confidence, cached) } ?: Inconclusive(cached)
    }
}
