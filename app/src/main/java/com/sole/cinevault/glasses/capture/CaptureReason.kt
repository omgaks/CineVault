package com.sole.cinevault.glasses.capture

internal enum class FilmAccess { ALLOWED, NOT_IN_LIBRARY, PRIVATE }
internal enum class PictureLimit { NONE, HDR, PROTECTED }

/**
 * One plain sentence under the Capture Studio tiles: why screenshots and video are unavailable, or
 * what will be missing from them. Null when a capture will be complete.
 */
internal fun captureNote(
    connected: Boolean, filmOpen: Boolean, access: FilmAccess?, full: Boolean, limit: PictureLimit, ready: Boolean,
): String? = when {
    !connected -> "Connect the glasses for screenshots and video. A trace can start now."
    !filmOpen -> "Open a film on the glasses for screenshots and video. A trace can start now."
    access == FilmAccess.NOT_IN_LIBRARY -> "This file isn't in your library yet. Scan the folder it is in, then it can be captured."
    access == FilmAccess.PRIVATE -> "This film is private, so it can't be captured."
    limit == PictureLimit.PROTECTED && !full -> "This film is copy-protected, so Clean Movie can't record it."
    limit == PictureLimit.HDR && !full -> "This is an HDR film, so Clean Movie can't record it."
    access == null || !ready -> "Waiting for the picture on the glasses."
    limit == PictureLimit.PROTECTED -> "The film is copy-protected and will be black in the capture. Controls and menus are recorded."
    limit == PictureLimit.HDR -> "This is an HDR film and will be black in the capture. Controls and menus are recorded."
    else -> null
}
