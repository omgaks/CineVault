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

        private suspend fun post(endpoint: String, body: JSONObject): Pair<Int, JSONObject> {
            currentCoroutineContext().ensureActive()
            check(current())
            if (data.optLong("retry") > System.currentTimeMillis()) return 429 to JSONObject()
            val builder = Request.Builder().url(endpoint).post(body.toString().toRequestBody("application/json".toMediaType()))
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
                    val buffer = CharArray(32769)
                    var used = 0
                    while (used < buffer.size) {
                        val n = it.read(buffer, used, buffer.size - used)
                        if (n <= 0) break
                        used += n
                    }
                    require(used < buffer.size)
                    String(buffer, 0, used)
                } else null
                return response.code to if (payload.isNullOrBlank()) JSONObject() else JSONObject(payload)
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
                        val token = result.getString("access_token")
                        require(token.isNotBlank())
                        data = JSONObject().put("access_token", token)
                        save()
                        return "Connected"
                    }
                    400 -> continue
                    else -> return "Authorization declined or unavailable · retry later"
                }
            }
            return "Authorization expired"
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
            if (data.optString(key) == mark) return "Already sent"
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
            data.put(pending, mark)
            save()
            val (status, result) = post(API + endpoint, payload)
            if (status == 401) return "Session expired · disconnect and reconnect"
            if (status == 429) {
                data.remove(pending)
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
