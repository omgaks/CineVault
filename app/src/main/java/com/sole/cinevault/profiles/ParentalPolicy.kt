package com.sole.cinevault.profiles

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.metadata.TmdbClient
import com.sole.cinevault.metadata.tmdbAuthorizationHeader
import kotlinx.coroutines.delay

/** What a Kids profile is allowed to see. Stored per profile, so each Kids profile has its own rules. */
object ParentalRulesStore {
    private const val PREFS = "cinevault_parental"
    private const val KEY_CEILING = "ceiling"
    private const val KEY_APPROVED = "approved"

    fun ceiling(context: Context): Int =
        ProfileStore.prefsFor(context, PREFS).getInt(KEY_CEILING, ParentalLogic.DEFAULT_CEILING)

    fun approved(context: Context): Set<String> =
        ProfileStore.prefsFor(context, PREFS).getStringSet(KEY_APPROVED, emptySet())?.toSet() ?: emptySet()

    /** Rules of one specific profile (used while an adult edits a Kids profile). */
    fun prefsOf(context: Context, profileId: String) =
        context.applicationContext.getSharedPreferences(ProfileLogic.scopedName(PREFS, profileId), Context.MODE_PRIVATE)

    fun ceilingOf(context: Context, profileId: String): Int =
        prefsOf(context, profileId).getInt(KEY_CEILING, ParentalLogic.DEFAULT_CEILING)

    fun approvedOf(context: Context, profileId: String): Set<String> =
        prefsOf(context, profileId).getStringSet(KEY_APPROVED, emptySet())?.toSet() ?: emptySet()

    fun save(context: Context, profileId: String, ceiling: Int, approved: Set<String>) {
        prefsOf(context, profileId).edit().putInt(KEY_CEILING, ceiling).putStringSet(KEY_APPROVED, approved).apply()
    }
}

/** US age ratings looked up once from TMDB and remembered on the device. Shared by all profiles. */
object RatingCache {
    private const val PREFS = "cinevault_cert_cache"
    private const val NONE = "-"

    /** Bumped when new ratings arrive so screens recompute what a Kids profile may see. */
    var version by mutableIntStateOf(0)
        private set

    private fun key(type: String, id: Int) = (if (type == "tv") "t" else "m") + id

    fun cert(context: Context, item: VideoWithMetadata): String? {
        val id = item.tmdbId?.takeIf { it > 0 } ?: return null
        return context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(item.type, id), null)?.takeIf { it != NONE }
    }

    /** Looks up every title that has no rating yet, gently, one at a time. */
    suspend fun fetchMissing(context: Context, items: List<VideoWithMetadata>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = tmdbAuthorizationHeader()
        if (token.isBlank()) return
        val todo = items.filter { (it.type == "movie" || it.type == "tv") && (it.tmdbId ?: 0) > 0 }
            .distinctBy { key(it.type, it.tmdbId!!) }
            .filter { !prefs.contains(key(it.type, it.tmdbId!!)) }
        var fetched = 0
        for (item in todo) {
            val id = item.tmdbId!!
            val cert = runCatching {
                if (item.type == "tv") {
                    ParentalLogic.usTvRating(TmdbClient.api.getTvContentRatings(token, id).results.map { it.iso_3166_1 to it.rating })
                } else {
                    ParentalLogic.usMovieCertification(
                        TmdbClient.api.getMovieReleaseDates(token, id).results
                            .map { c -> c.iso_3166_1 to c.release_dates.map { it.certification } }
                    )
                }
            }
            // A network error is retried next time; "no US rating" is remembered.
            if (cert.isFailure) continue
            prefs.edit().putString(key(item.type, id), cert.getOrNull() ?: NONE).apply()
            fetched++
            if (fetched % 10 == 0) version++
            delay(150)
        }
        if (fetched > 0) version++
    }
}

/** The rules of the open profile. Adults are unrestricted; Kids see only what passes. */
object ParentalPolicy {
    var isKids by mutableStateOf(false)
        private set
    private var ceiling = ParentalLogic.DEFAULT_CEILING
    private var approved: Set<String> = emptySet()

    /** Called whenever a profile is opened. */
    fun load(context: Context) {
        isKids = ProfileStore.active(context).kind == ProfileKind.KIDS
        ceiling = if (isKids) ParentalRulesStore.ceiling(context) else ParentalLogic.DEFAULT_CEILING
        approved = if (isKids) ParentalRulesStore.approved(context) else emptySet()
    }

    fun allows(context: Context, item: VideoWithMetadata): Boolean {
        if (!isKids) return true
        return ParentalLogic.allowed(
            path = item.video.path,
            folderPath = item.video.folderPath,
            isTv = item.type == "tv",
            title = item.title,
            cert = RatingCache.cert(context, item),
            ceiling = ceiling,
            approved = approved
        )
    }

    fun filter(context: Context, items: List<VideoWithMetadata>): List<VideoWithMetadata> =
        if (!isKids) items else items.filter { allows(context, it) }

    /** True when this file path (opened directly, for example from another app) is approved for the open Kids profile. */
    fun allowsPath(context: Context, items: List<VideoWithMetadata>, path: String): Boolean {
        if (!isKids) return true
        return items.firstOrNull { it.video.path == path }?.let { allows(context, it) } ?: false
    }

    /**
     * The home-screen widget can be used without opening the app. Once a Kids profile exists it only
     * shows what a Kids profile may see, unless an adult has the app open.
     */
    fun widgetAllows(context: Context, item: VideoWithMetadata): Boolean {
        if (!ProfileStore.hasKidsProfile(context)) return true
        if (ProfileSession.openProfileId == null) {
            load(context)
            return isKids && allows(context, item)
        }
        return allows(context, item)
    }
}
