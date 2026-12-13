package com.sole.cinevault.sync

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.WatchHistoryDatabase
import com.sole.cinevault.WatchHistoryEntity
import com.sole.cinevault.audiofx.soundTitleKey
import com.sole.cinevault.fileLeafName
import com.sole.cinevault.library.FavoritePathDatabase
import com.sole.cinevault.library.FavoritePathEntity
import com.sole.cinevault.library.PlaybackPositionDatabase
import com.sole.cinevault.library.PlaybackPositionEntity
import com.sole.cinevault.library.PlaybackProgressCache
import com.sole.cinevault.library.loadLibraryCache
import com.sole.cinevault.metadata.ArtworkPreference
import com.sole.cinevault.metadata.CachedVideoMetadataDatabase
import com.sole.cinevault.metadata.ManualMatch
import com.sole.cinevault.picture.PictureMemory
import com.sole.cinevault.profiles.MAIN_PROFILE_ID
import com.sole.cinevault.profiles.Profile
import com.sole.cinevault.profiles.ProfileLogic
import com.sole.cinevault.profiles.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads this device's shareable data into a [SyncPackage] and writes a merged package back.
 *
 * Files are matched by file name, not by folder, so a phone and a tablet with different folder
 * layouts line up. Data about a file this device does not have is kept in the package and
 * applied once the file appears.
 */
object SyncStores {
    private val gson = Gson()
    private const val HISTORY_SEP = '\u0001'
    private const val PIC_PREFS = "cinevault_picture_memory"
    private const val SND_PREFS = "cinevault_audio_fx_titles"
    private const val PAR_PREFS = "cinevault_parental"

    private fun leaf(path: String) = fileLeafName(path).lowercase()

    private fun prefsOf(context: Context, base: String, profileId: String): SharedPreferences =
        context.applicationContext.getSharedPreferences(ProfileLogic.scopedName(base, profileId), Context.MODE_PRIVATE)

    // ── per-space books (the remembered times) ──────────────────────────────────
    private fun bookFile(context: Context, space: String) =
        File(File(context.filesDir, "sync").apply { mkdirs() }, space.replace(Regex("[^A-Za-z0-9@_.-]"), "_") + ".json")

    private fun loadBook(context: Context, space: String): Map<String, SyncEntry> = runCatching {
        gson.fromJson<Map<String, SyncEntry>>(bookFile(context, space).readText(), object : TypeToken<Map<String, SyncEntry>>() {}.type)
    }.getOrNull().orEmpty()

    private fun saveBook(context: Context, space: String, book: Map<String, SyncEntry>) {
        runCatching { bookFile(context, space).writeText(gson.toJson(book)) }
    }

    // ── typed preference values ─────────────────────────────────────────────────
    private fun encodeAny(v: Any?): String? = when (v) {
        is Boolean -> "b:$v"
        is Int -> "i:$v"
        is Long -> "l:$v"
        is Float -> "f:$v"
        is String -> "s:$v"
        is Set<*> -> "t:" + gson.toJson(v.filterIsInstance<String>())
        else -> null
    }

    private fun putDecoded(editor: SharedPreferences.Editor, key: String, enc: String) {
        val body = enc.substring(2)
        when (enc.take(2)) {
            "b:" -> editor.putBoolean(key, body.toBoolean())
            "i:" -> editor.putInt(key, body.toIntOrNull() ?: 0)
            "l:" -> editor.putLong(key, body.toLongOrNull() ?: 0L)
            "f:" -> editor.putFloat(key, body.toFloatOrNull() ?: 0f)
            "s:" -> editor.putString(key, body)
            "t:" -> editor.putStringSet(key, gson.fromJson<List<String>>(body, object : TypeToken<List<String>>() {}.type).toSet())
        }
    }

    private class Library(val videos: List<VideoWithMetadata>) {
        val byLeaf: Map<String, List<String>> = videos.map { it.video.path }.groupBy { leaf(it) }
    }

    /** What the global (not per-profile) spaces hold. */
    private suspend fun loadLibrary(context: Context) = withContext(Dispatchers.IO) {
        Library(loadLibraryCache(context)?.videos.orEmpty())
    }

    suspend fun gather(context: Context): SyncPackage = withContext(Dispatchers.IO) {
        val lib = loadLibrary(context)
        val now = System.currentTimeMillis()
        val spaces = LinkedHashMap<String, Map<String, SyncEntry>>()

        fun add(space: String, current: Map<String, String>, mayTombstone: (String) -> Boolean, stampOf: ((String, String) -> Long)? = null) {
            val merged = SyncBook.refresh(loadBook(context, space), current, now, mayTombstone, stampOf)
            saveBook(context, space, merged)
            spaces[space] = merged
        }
        val onThisDevice: (String) -> Boolean = { it in lib.byLeaf }

        val profiles = ProfileStore.profiles(context)
        add("profiles", profiles.associate { it.id to gson.toJson(it) }, { true }) { _, v ->
            runCatching { gson.fromJson(v, Profile::class.java).updatedAt }.getOrDefault(0L)
        }

        for (p in profiles) {
            val id = p.id
            // History: newest watch per file; the watch time is the item's own time.
            val history = HashMap<String, WatchHistoryEntity>()
            WatchHistoryDatabase.forProfile(context, id).watchHistoryDao().getAll().forEach {
                val k = leaf(it.videoPath)
                if ((history[k]?.watchedAt ?: -1L) < it.watchedAt) history[k] = it
            }
            add("hist@$id", history.mapValues { "${it.value.watchedAt}$HISTORY_SEP${it.value.title}" }, onThisDevice) { _, v ->
                v.substringBefore(HISTORY_SEP).toLongOrNull() ?: 0L
            }

            add("fav@$id", FavoritePathDatabase.forProfile(context, id).favoritePathDao().getAll().associate { leaf(it) to "1" }, onThisDevice)

            val positions = HashMap<String, Long>()
            PlaybackPositionDatabase.forProfile(context, id).playbackPositionDao().getAll().forEach {
                val k = leaf(it.videoPath)
                if ((positions[k] ?: -1L) < it.positionMs) positions[k] = it.positionMs
            }
            add("pos@$id", positions.mapValues { it.value.toString() }, onThisDevice)

            val pic = prefsOf(context, PIC_PREFS, id)
            val picCurrent = HashMap<String, String>()
            lib.videos.forEach { v ->
                pic.getString(PictureMemory.key(v.video.path), null)?.let { picCurrent.putIfAbsent(leaf(v.video.path), it) }
            }
            add("pic@$id", picCurrent, onThisDevice)

            val snd = prefsOf(context, SND_PREFS, id)
            val sndAll = snd.all
            val sndCurrent = HashMap<String, String>()
            lib.videos.forEach { v ->
                val tk = soundTitleKey(v.video.path)
                val fields = sndAll.filterKeys { it.startsWith("$tk|") }
                    .mapNotNull { (k, value) -> encodeAny(value)?.let { k.substringAfter('|') to it } }.toMap()
                if (fields.isNotEmpty()) sndCurrent.putIfAbsent(leaf(v.video.path), gson.toJson(fields))
            }
            add("snd@$id", sndCurrent, onThisDevice)

            if (p.kind == com.sole.cinevault.profiles.ProfileKind.KIDS) {
                val par = prefsOf(context, PAR_PREFS, id).all.mapNotNull { (k, v) -> encodeAny(v)?.let { k to it } }.toMap()
                add("par@$id", par, { true })
            }
        }

        val matches = CachedVideoMetadataDatabase.getInstance(context).manualMatchDao().getAll()
        add("match", matches.associate { leaf(it.videoPath) to gson.toJson(it) }, onThisDevice)
        val art = CachedVideoMetadataDatabase.getInstance(context).artworkPreferenceDao().getAllManual()
        add("art", art.associate { leaf(it.videoPath) to gson.toJson(it) }, onThisDevice)

        SyncPackage(device = deviceId(context), created = now, spaces = spaces)
    }

    /** Writes the merged result into this device's stores and remembers it as the new baseline. */
    suspend fun apply(context: Context, merged: SyncPackage) = withContext(Dispatchers.IO) {
        val lib = loadLibrary(context)
        fun entries(space: String) = merged.spaces[space].orEmpty()

        // Profiles first, so every later space has somewhere to land.
        entries("profiles").forEach { (id, e) ->
            if (e.deleted) {
                if (id != MAIN_PROFILE_ID && id != ProfileStore.activeProfileId() &&
                    ProfileStore.profiles(context).any { it.id == id }
                ) {
                    ProfileStore.delete(context, id)
                }
            } else {
                runCatching { gson.fromJson(e.value, Profile::class.java) }.getOrNull()?.let { ProfileStore.upsertRaw(context, it) }
            }
        }
        val ids = ProfileStore.profiles(context).map { it.id }.toSet()

        for (id in ids) {
            val histDao = WatchHistoryDatabase.forProfile(context, id).watchHistoryDao()
            val localHist = histDao.getAll().associateBy { it.videoPath }
            entries("hist@$id").forEach { (k, e) ->
                if (e.deleted) return@forEach
                val at = e.value.substringBefore(HISTORY_SEP).toLongOrNull() ?: return@forEach
                val title = e.value.substringAfter(HISTORY_SEP, "")
                lib.byLeaf[k].orEmpty().forEach { path ->
                    if ((localHist[path]?.watchedAt ?: -1L) < at) histDao.upsert(WatchHistoryEntity(path, title, at))
                }
            }
            histDao.trimToMostRecent60()

            val favDao = FavoritePathDatabase.forProfile(context, id).favoritePathDao()
            val favs = favDao.getAll().toMutableSet()
            entries("fav@$id").forEach { (k, e) ->
                val paths = lib.byLeaf[k].orEmpty()
                if (e.deleted) favs.removeAll(paths.toSet()) else favs.addAll(paths)
            }
            favDao.clear()
            favDao.insertAll(favs.map { FavoritePathEntity(it) })

            val posDao = PlaybackPositionDatabase.forProfile(context, id).playbackPositionDao()
            entries("pos@$id").forEach { (k, e) ->
                lib.byLeaf[k].orEmpty().forEach { path ->
                    if (e.deleted) posDao.delete(path)
                    else e.value.toLongOrNull()?.takeIf { it > 0 }?.let { posDao.upsert(PlaybackPositionEntity(path, it)) }
                }
            }

            val pic = prefsOf(context, PIC_PREFS, id).edit()
            entries("pic@$id").forEach { (k, e) ->
                lib.byLeaf[k].orEmpty().forEach { path ->
                    if (e.deleted) pic.remove(PictureMemory.key(path)) else pic.putString(PictureMemory.key(path), e.value)
                }
            }
            pic.apply()

            val sndPrefs = prefsOf(context, SND_PREFS, id)
            val snd = sndPrefs.edit()
            val sndKeys = sndPrefs.all.keys
            entries("snd@$id").forEach { (k, e) ->
                lib.byLeaf[k].orEmpty().forEach { path ->
                    val tk = soundTitleKey(path)
                    sndKeys.filter { it.startsWith("$tk|") }.forEach { snd.remove(it) }
                    if (!e.deleted) {
                        val fields = runCatching {
                            gson.fromJson<Map<String, String>>(e.value, object : TypeToken<Map<String, String>>() {}.type)
                        }.getOrNull().orEmpty()
                        fields.forEach { (f, enc) -> putDecoded(snd, "$tk|$f", enc) }
                    }
                }
            }
            snd.apply()

            val parSpace = entries("par@$id")
            if (parSpace.isNotEmpty()) {
                val par = prefsOf(context, PAR_PREFS, id).edit()
                parSpace.forEach { (k, e) -> if (e.deleted) par.remove(k) else putDecoded(par, k, e.value) }
                par.apply()
            }
        }

        val db = CachedVideoMetadataDatabase.getInstance(context)
        entries("match").forEach { (k, e) ->
            val paths = lib.byLeaf[k].orEmpty()
            if (e.deleted) paths.forEach { db.manualMatchDao().deleteByPath(it) }
            else runCatching { gson.fromJson(e.value, ManualMatch::class.java) }.getOrNull()?.let { m ->
                paths.forEach { db.manualMatchDao().upsert(m.copy(videoPath = it)) }
            }
        }
        entries("art").forEach { (k, e) ->
            val paths = lib.byLeaf[k].orEmpty()
            if (e.deleted) paths.forEach { db.artworkPreferenceDao().deleteByPath(it) }
            else runCatching { gson.fromJson(e.value, ArtworkPreference::class.java) }.getOrNull()?.let { a ->
                paths.forEach { db.artworkPreferenceDao().upsert(a.copy(videoPath = it)) }
            }
        }

        merged.spaces.forEach { (space, book) -> saveBook(context, space, book) }
        PlaybackProgressCache.reset()
        com.sole.cinevault.profiles.ParentalPolicy.load(context)
    }

    internal fun deviceId(context: Context): String {
        val p = context.applicationContext.getSharedPreferences("cinevault_sync", Context.MODE_PRIVATE)
        return p.getString("device_id", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("device_id", it).apply() }
    }

}
