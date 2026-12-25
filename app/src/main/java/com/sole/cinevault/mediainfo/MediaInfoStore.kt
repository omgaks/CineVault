package com.sole.cinevault.mediainfo

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.sole.cinevault.VoicePlayerRegistry
import com.sole.cinevault.glasses.capture.GlassesCapture
import com.sole.cinevault.library.StereoFacts
import com.sole.cinevault.library.loadSecretVideoPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** B12-18: the records in memory, backed by [MediaInfoDatabase]. */
internal object MediaInfoStore {
    val records = mutableStateMapOf<String, MediaInfoRecord>()

    /** Bumped when stereo facts may have changed, so 3D Cinema updates without following every file. */
    var stereoRevision by mutableIntStateOf(0)
        private set

    private val gson = Gson()
    private val loading = Mutex()
    private var loaded = false

    /** Call from any dispatcher; the database runs on its own threads. */
    suspend fun ensureLoaded(context: Context) = loading.withLock {
        if (loaded) return@withLock
        try {
            MediaInfoDatabase.getInstance(context).mediaInfoDao().getAll().forEach { row ->
                val record = try { gson.fromJson(row.json, MediaInfoRecord::class.java) } catch (_: JsonSyntaxException) { null }
                if (record != null && records[row.videoPath] == null) records[row.videoPath] = record
            }
            loaded = true
            stereoRevision++
        } catch (_: SQLiteException) {
            // Storage unavailable: inspection still works, it just isn't remembered.
        }
    }

    suspend fun put(context: Context, path: String, record: MediaInfoRecord) {
        records[path] = record
        if (record.video?.stereo == "sbs" || record.video?.stereo == "tb") stereoRevision++
        try {
            MediaInfoDatabase.getInstance(context).mediaInfoDao().upsert(MediaInfoEntity(path, gson.toJson(record)))
        } catch (_: SQLiteException) {
        }
    }

    suspend fun forget(context: Context, path: String) {
        if (records.remove(path) != null) stereoRevision++
        MediaInfoDatabase.getInstance(context).mediaInfoDao().delete(path)
    }

    /** Files moved to Secret leave the media database, like their resume positions do. */
    fun forgetHidden(context: Context, paths: Collection<String>) {
        val app = context.applicationContext
        MediaInfoScanner.scope.launch {
            paths.forEach { path ->
                try { forget(app, path) } catch (_: SQLiteException) { }
            }
        }
    }

    fun scanFinished() { stereoRevision++ }

    fun stereoFacts(path: String): StereoFacts? =
        records[path]?.video?.let { StereoFacts(it.width, it.height, it.stereo) }
}

/** Headers are read only while nothing time-critical uses the disk or the decoder. */
internal fun scanMayRun(playerOpen: Boolean, capturing: Boolean, tracing: Boolean) = !playerOpen && !capturing && !tracing

internal fun needsInspection(record: MediaInfoRecord?, exists: Boolean, size: Long, modified: Long): Boolean = when {
    record == null -> true
    !exists -> record.outcome != InspectOutcome.MISSING
    else -> !record.matches(size, modified)
}

/**
 * One file at a time, off the main thread. It outlives the Studio page, waits while a film is
 * open or a capture or trace is running, and only reads files that are new or have changed.
 */
internal object MediaInfoScanner {
    var running by mutableStateOf(false)
        private set
    var waiting by mutableStateOf(false)
        private set
    var done by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun start(context: Context, paths: List<String>) {
        if (running) return
        val app = context.applicationContext
        running = true; done = 0; total = 0
        job = scope.launch {
            try {
                MediaInfoStore.ensureLoaded(app)
                val pending = paths.distinct().filter { path ->
                    val file = File(path)
                    path.startsWith("/") && !path.startsWith("//") &&
                        needsInspection(MediaInfoStore.records[path], file.isFile, file.length(), file.lastModified())
                }
                total = pending.size
                for (path in pending) {
                    while (!scanMayRun(VoicePlayerRegistry.current != null, GlassesCapture.active != null, GlassesCapture.tracing)) {
                        waiting = true
                        delay(1_500)
                    }
                    waiting = false
                    // Hidden while the scan was running: leave it alone.
                    if (path in loadSecretVideoPaths(app)) continue
                    MediaInfoStore.put(app, path, runInterruptible { MediaInspector.inspect(app, path) })
                    done++
                }
            } finally {
                waiting = false; running = false
                MediaInfoStore.scanFinished()
            }
        }
    }

    fun stop() { job?.cancel() }
}
