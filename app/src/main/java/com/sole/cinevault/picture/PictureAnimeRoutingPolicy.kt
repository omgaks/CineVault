package com.sole.cinevault.picture

/**
 * P4-S3 runtime routing for the Anime engine.
 *
 * AUTO remains persisted as AUTO. Detection is kept only as transient runtime state so the
 * shader receives Anime/Animation/Film without changing the user's saved content choice.
 */
object PictureAnimeRoutingPolicy {
    // The former global "current detected" state was only written by the unreachable legacy
    // detect(); the controller now passes its own classification explicitly.
    fun resolve(
        selected: PictureContent,
        detected: PictureContent,
    ): PictureContent = PictureProfiles.resolveContent(selected, detected)

    fun shouldRunAnime(
        selected: PictureContent,
        detected: PictureContent,
    ): Boolean = resolve(selected, detected) == PictureContent.ANIME
}
