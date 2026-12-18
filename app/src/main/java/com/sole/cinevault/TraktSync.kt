package com.sole.cinevault

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.sole.cinevault.library.*
import com.sole.cinevault.profiles.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal enum class TraktChange { HISTORY, PROGRESS, WATCHLIST, REMOVE }

internal fun traktProgress(position: Long, duration: Long): Double? =
    if (duration > 0 && position in 1 until duration) position.toDouble() * 100 / duration else null

internal fun retrySeconds(header: String?, failures: Int, jitter: Int): Long =
    header?.toLongOrNull()?.takeIf { it > 0 }?.coerceAtMost(Long.MAX_VALUE / 2000)
        ?: ((30L shl failures.coerceIn(0, 6)) + jitter.coerceIn(0, 30))

internal fun recoverProgress(percent: Double, duration: Long): Long? =
    if (percent.isFinite() && percent > 0 && percent < 100 && duration > 0)
        (duration * (percent / 100.0)).toLong().takeIf { it in 1 until duration } else null

internal fun retryableChange(key: String, value: String): TraktChange? = when {
    key.startsWith("pending-watchlist-") -> TraktChange.entries.firstOrNull {
        it in setOf(TraktChange.WATCHLIST, TraktChange.REMOVE) && it.name == value
    }
    key.startsWith("pending-progress-") && (value.toLongOrNull() ?: 0) > 0 -> TraktChange.PROGRESS
    else -> null
}

internal object TraktSync {
    private val mutex = Mutex()
    private val client by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).callTimeout(15, TimeUnit.SECONDS).build()
    }
    private val clientId get() = BuildConfig.TRAKT_CLIENT_ID
    private const val AUTH = "https://auth.trakt.tv/oauth/"
    private const val API = "https://api.trakt.tv/"
    private fun store(context: Context) = EncryptedSharedPreferences.create(
        context.applicationContext, "cinevault_trakt",
        MasterKey.Builder(context.applicationContext, "cinevault_trakt_key")
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)

    fun erase(context: Context, id: String) {
        if (clientId.isNotBlank()) store(context).edit().remove(id).commit()
    }

    // State is a single encrypted record per profile. Never log payloads, responses or tokens.
    internal class Account(private val context: Context, val id: String, private val revision: Long) {
        private fun current() = clientId.isNotBlank() && id == ProfileStore.activeProfileId() &&
            revision == ProfileStore.receiverProfileRevision && !ParentalPolicy.isKids
        private lateinit var data: JSONObject
        private fun save() {
            check(current())
            check(store(context).edit().putString(id, data.toString()).commit())
        }

        private fun installTokens(result: JSONObject) {
            val token = result.getString("access_token")
            require(token.isNotBlank())
            data.put("access_token", token)
            data.put("expires", System.currentTimeMillis() +
                result.optLong("expires_in", 604800).coerceIn(1, 604800) * 1000)
            data.remove("refresh_token")
            if (BuildConfig.TRAKT_REDIRECT.isNotBlank() && result.optString("refresh_token").isNotBlank())
                data.put("refresh_token", result.getString("refresh_token"))
            save()
        }

        private suspend fun post(endpoint: String, body: JSONObject?): Pair<Int, JSONObject> {
            currentCoroutineContext().ensureActive()
            check(current())
            if (data.optLong("retry") > System.currentTimeMillis()) return 429 to JSONObject()
            if (endpoint.startsWith(API) && data.optLong("expires", Long.MAX_VALUE) <= System.currentTimeMillis() + 60000) {
                if (!data.has("refresh_token") || BuildConfig.TRAKT_REDIRECT.isBlank()) return 401 to JSONObject()
                // Single-use. Persist consumption before IO, never replay an uncertain exchange.
                val refresh = data.getString("refresh_token")
                data.remove("refresh_token")
                save()
                val (code, tokens) = post(AUTH + "token", JSONObject().put("client_id", clientId)
                    .put("refresh_token", refresh).put("grant_type", "refresh_token")
                    .put("redirect_uri", BuildConfig.TRAKT_REDIRECT))
                if (code != 200) return code to JSONObject()
                installTokens(tokens)
                currentCoroutineContext().ensureActive()
            }
            val builder = Request.Builder().url(endpoint)
            if (body != null) builder.post(body.toString().toRequestBody("application/json".toMediaType()))
            else builder.get()
            if (endpoint.startsWith(API)) {
                builder.header("trakt-api-version", "2").header("trakt-api-key", clientId)
                    .header("Authorization", "Bearer " + data.getString("access_token"))
            }
            client.newCall(builder.build()).execute().use { response ->
                if (response.code == 429) {
                    val attempts = data.optInt("failures")
                    val wait = retrySeconds(response.header("Retry-After"), attempts, kotlin.random.Random.nextInt(31))
                    data.put("failures", attempts + 1).put("retry", System.currentTimeMillis() + wait * 1000)
                    save()
                }
                val payload = if (response.isSuccessful) response.body?.charStream()?.use {
                    val buffer = CharArray(if (body == null) 262145 else 32769)
                    var used = 0
                    while (used < buffer.size) {
                        val n = it.read(buffer, used, buffer.size - used)
                        if (n <= 0) break
                        used += n
                    }
                    require(used < buffer.size)
                    String(buffer, 0, used)
                } else null
                return response.code to if (payload.isNullOrBlank()) JSONObject() else if (body == null)
                    JSONObject().put("items", org.json.JSONArray(payload)) else JSONObject(payload)
            }
        }

        suspend fun run(action: String, item: VideoWithMetadata? = null, prompt: (String) -> Unit = {}): String =
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    if (!current()) return@withLock "Profile unavailable"
                    data = JSONObject(store(context).getString(id, "{}") ?: "{}")
                    when (action) {
                        "status" -> if (data.has("access_token")) "Connected" else "Disconnected"
                        "connect" -> connect(prompt)
                        "retry" -> retry()
                        "discard" -> {
                            data.keys().asSequence().filter { it.startsWith("pending-") &&
                                !it.startsWith("pending-history-") }.toList().forEach { data.remove(it) }
                            save()
                            "Cleared retry queue"
                        }
                        "compare", "restore" -> compare(checkNotNull(item), action == "restore")
                        "disconnect" -> {
                            val token = data.optString("access_token")
                            erase(context, id)
                            data = JSONObject()
                            val revoked = try {
                                token.isNotEmpty() && post(AUTH + "revoke", JSONObject().put("token", token)
                                    .put("client_id", clientId)).first in 200..299
                            } catch (_: IOException) { false }
                            if (revoked) "Disconnected" else "Disconnected locally · revoke access in Trakt settings"
                        }
                        else -> sync(TraktChange.valueOf(action), checkNotNull(item))
                    }
                }
            }

        private suspend fun connect(prompt: (String) -> Unit): String {
            if (data.has("access_token")) return "Connected"
            val request = JSONObject().put("client_id", clientId)
            val (code, challenge) = post(AUTH + "device/code", request)
            if (code != 200) return "Authorization unavailable · retry later"
            val link = challenge.getString("verification_url")
            require(link in setOf("https://auth.trakt.tv/activate", "https://trakt.tv/activate"))
            val userCode = challenge.getString("user_code")
            require(userCode.matches(Regex("[A-Za-z0-9-]{4,24}")))
            val interval = challenge.getLong("interval")
            require(interval in 1..300)
            val end = android.os.SystemClock.elapsedRealtime() + challenge.getLong("expires_in").coerceIn(0, 1800) * 1000
            request.put("code", challenge.getString("device_code"))
            withContext(Dispatchers.Main) { prompt("Open $link and enter $userCode. Keep this screen open.") }
            while (current()) {
                delay(interval * 1000)
                if (android.os.SystemClock.elapsedRealtime() >= end) break
                val (status, result) = post(AUTH + "device/token", request)
                when (status) {
                    200 -> {
                        currentCoroutineContext().ensureActive()
                        data = JSONObject()
                        installTokens(result)
                        return "Connected"
                    }
                    400 -> continue
                    else -> return "Authorization declined or unavailable · retry later"
                }
            }
            return "Authorization expired"
        }

        private suspend fun retry(): String {
            if (!data.has("access_token")) return "Connect first"
            val rows = loadLibraryCache(context)?.videos ?: return "Library unavailable"
            val queued = data.keys().asSequence().filter { it.startsWith("pending-") }.toList()
            var sent = 0
            for (key in queued) {
                val mark = data.optString(key)
                val change = retryableChange(key, mark) ?: continue
                val tmdb = key.substringAfterLast('-').toIntOrNull() ?: continue
                val row = rows.singleOrNull { it.type == "movie" && it.tmdbId == tmdb } ?: continue
                if (change == TraktChange.PROGRESS && loadPlaybackPosition(context, row.video.path).toString() != mark) continue
                if (sync(change, row) != "Sent to Trakt") break
                if (++sent >= 5) break
            }
            return "Sent $sent updates · history with uncertain delivery is never retried"
        }

        // Read a bounded recent page. Missing rows are not proof of remote deletion.
        private suspend fun compare(item: VideoWithMetadata, restore: Boolean): String {
            if (!data.has("access_token")) return "Connect first"
            val path = item.video.path
            val tmdb = item.tmdbId ?: return "Movie ID unavailable"
            fun eligible() = current() && item.type == "movie" && !isRestrictedFolderItem(item) &&
                !isSecretItem(item, loadSecretVideoPaths(context), loadSecretFolderPaths(context))
            if (!eligible()) return "Private or unavailable movie"
            suspend fun recent(route: String): JSONObject? {
                val (status, result) = post(API + "sync/" + route + "/movies?limit=25", null)
                if (status != 200) throw IOException("Comparison unavailable")
                val rows = result.getJSONArray("items")
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    if (row.optJSONObject("movie")?.optJSONObject("ids")?.optInt("tmdb") == tmdb) return row
                }
                return null
            }
            val percent = recent("playback")?.optDouble("progress") ?: Double.NaN
            val duration = loadDuration(context, path)
            val progress = recoverProgress(percent, duration)
            if (restore) {
                if (progress == null || !eligible() || path in CompletedTitles.matches(context, listOf(path)))
                    return "No eligible remote checkpoint"
                val row = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
                if (row?.tmdbId != tmdb || row.type != "movie" || isRestrictedFolderItem(row) || !eligible())
                    return "Library changed"
                if (loadPlaybackPosition(context, path) > 0) return "Existing local checkpoint preserved"
                val db = PlaybackPositionDatabase.forProfile(context, id)
                var updated = false
                db.runInTransaction(Runnable {
                    val dao = db.playbackPositionDao()
                    if (current() && (dao.getPosition(path) ?: 0L) == 0L) {
                        dao.upsert(PlaybackPositionEntity(path, progress))
                        updated = true
                    }
                })
                if (updated) withContext(Dispatchers.Main) {
                    if (current() && PlaybackProgressCache.positions[path] == null)
                        PlaybackProgressCache.positions[path] = progress
                }
                return if (updated) "Restored missing checkpoint" else "Existing local checkpoint preserved"
            }
            val history = recent("history") != null
            val watchlist = recent("watchlist") != null
            if (!eligible()) return "Profile changed"
            return "Recent 25 per list · history ${if (history) "found" else "unseen"} · watchlist " +
                "${if (watchlist) "found" else "unseen"} · remote ${progress?.div(1000) ?: "unknown"} s · " +
                "local ${loadPlaybackPosition(context, path) / 1000} s"
        }

        private suspend fun sync(change: TraktChange, item: VideoWithMetadata): String {
            if (!data.has("access_token")) return "Connect Trakt in Network settings"
            val path = item.video.path
            val row = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
                ?: return "Movie unavailable"
            val tmdb = row.tmdbId ?: return "No movie ID"
            if (row.type != "movie" || tmdb <= 0 || tmdb != item.tmdbId || isRestrictedFolderItem(row) ||
                isSecretItem(row, loadSecretVideoPaths(context), loadSecretFolderPaths(context))) return "Private or unavailable movie"
            val movie = JSONObject().put("ids", JSONObject().put("tmdb", tmdb))
            val batch = JSONObject().put("movies", org.json.JSONArray().put(movie))
            val position = loadPlaybackPosition(context, path)
            val key = when (change) {
                TraktChange.HISTORY -> "history-$tmdb"
                TraktChange.PROGRESS -> "progress-$tmdb"
                else -> "watchlist-$tmdb"
            }
            val mark = if (change == TraktChange.PROGRESS) position.toString() else change.name
            if (data.optString(key) == mark && !data.has("pending-$key")) return "Already sent"
            val duration = if (change == TraktChange.PROGRESS) loadDuration(context, path) else 0L
            val endpoint = when (change) {
                TraktChange.HISTORY -> {
                    if (position > 0 || path !in CompletedTitles.matches(context, listOf(path))) return "No confirmed completion"
                    "sync/history"
                }
                TraktChange.PROGRESS -> {
                    if (traktProgress(position, duration) == null) return "No unfinished checkpoint"
                    "scrobble/pause"
                }
                TraktChange.WATCHLIST -> "sync/watchlist"
                TraktChange.REMOVE -> "sync/watchlist/remove"
            }
            val payload = if (change == TraktChange.PROGRESS)
                JSONObject().put("movie", movie).put("progress", traktProgress(position, duration))
            else batch
            val pending = "pending-$key"
            if (change == TraktChange.HISTORY && data.has(pending)) return "Previous delivery uncertain · check Trakt before retrying"
            if (!data.has(pending) && data.keys().asSequence().count { it.startsWith("pending-") } >= 100)
                return "Retry queue full · clear pending changes in Settings"
            data.put(pending, mark)
            save()
            val (status, result) = try { post(API + endpoint, payload) } catch (_: IOException) {
                return if (change == TraktChange.HISTORY) "Delivery uncertain · check Trakt" else "Queued · retry from Trakt settings"
            }
            if (status == 401) return "Session expired · disconnect and reconnect"
            if (status == 429) {
                if (change == TraktChange.HISTORY) data.remove(pending)
                save()
                return "Rate limited · retry later"
            }
            if (status !in 200..299 || (result.optJSONObject("not_found")?.optJSONArray("movies")?.length() ?: 0) > 0)
                return "Trakt did not confirm this change"
            data.remove(pending)
            data.put(key, mark)
            save()
            return "Sent to Trakt"
        }
    }
}
