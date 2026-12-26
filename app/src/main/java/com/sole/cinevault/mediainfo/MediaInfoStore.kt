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
import com.sole.cinevault.glasses.stereo.StereoPlaybackMode
import com.sole.cinevault.library.StereoFacts
import com.sole.cinevault.library.loadSecretFolderPaths
import com.sole.cinevault.library.loadSecretVideoPaths
import com.sole.cinevault.library.videoIsInsideSecretFolder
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

    suspend fun put(context: Context, path: String, fresh: MediaInfoRecord) {
        val record = keepBetter(records[path], fresh)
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

    /**
     * Whatever is Secret leaves the media database, one file or a whole folder. The Secret lists
     * call this themselves whenever they are saved, so no screen can forget to.
     */
    fun forgetHidden(context: Context) {
        val app = context.applicationContext
        MediaInfoScanner.scope.launch {
            ensureLoaded(app)
            hiddenRecords(records.keys.toList(), loadSecretVideoPaths(app), loadSecretFolderPaths(app)).forEach { path ->
                try { forget(app, path) } catch (_: SQLiteException) { }
            }
        }
    }

    fun scanFinished() { stereoRevision++ }

    /**
     * Layout this file states about itself, for the player when Media3 reports none. Only used when
     * the stored frame size is the one playing now, so a replaced file can't inherit an old layout.
     */
    fun signalledLayout(path: String?, width: Int, height: Int): StereoPlaybackMode? =
        path?.let { signalledLayout(records[it]?.video, width, height) }

    fun runtimeMs(path: String): Long? = records[path]?.durationMs

    fun stereoFacts(path: String): StereoFacts? =
        records[path]?.video?.let { StereoFacts(it.width, it.height, it.stereo) }
}

internal fun signalledLayout(video: MediaTrack?, width: Int, height: Int): StereoPlaybackMode? =
    if (video == null || video.width != width || video.height != height) null else when (video.stereo) {
        "sbs" -> StereoPlaybackMode.SIDE_BY_SIDE
        "tb" -> StereoPlaybackMode.TOP_BOTTOM
        else -> null
    }

internal fun hiddenRecords(paths: Collection<String>, hidden: Set<String>, folders: Set<String>): List<String> =
    paths.filter { it in hidden || videoIsInsideSecretFolder(it, folders) }

/** A failed second read of the same unchanged file never replaces what was read before. */
internal fun keepBetter(old: MediaInfoRecord?, fresh: MediaInfoRecord): MediaInfoRecord =
    if (old != null && fresh.outcome == InspectOutcome.UNREADABLE && jobResult(old.outcome) == InfoJob.DONE &&
        old.sizeBytes == fresh.sizeBytes && old.modifiedAt == fresh.modifiedAt) old else fresh

/** Headers are read only while nothing time-critical uses the disk or the decoder. */
internal fun scanMayRun(playerOpen: Boolean, capturing: Boolean, tracing: Boolean) = !playerOpen && !capturing && !tracing

internal fun needsInspection(record: MediaInfoRecord?, exists: Boolean, size: Long, modified: Long): Boolean = when {
    record == null -> true
    !exists -> record.outcome != InspectOutcome.MISSING
    else -> !record.matches(size, modified)
}

internal enum class InfoJob(val label: String) {
    QUEUED("Queued"), RUNNING("Reading"), DONE("Done"), FAILED("Couldn't read"), CANCELLED("Stopped")
}

internal fun jobResult(outcome: InspectOutcome?): InfoJob =
    if (outcome == InspectOutcome.READ || outcome == InspectOutcome.PARTIAL) InfoJob.DONE else InfoJob.FAILED

/**
 * One job, one file at a time, off the main thread. It outlives the Studio page and waits while a
 * film is open or a capture or trace is running. Each result is saved as it arrives, so after a
 * stop or a restart the next run continues with the files that are still missing or have changed.
 */
internal object MediaInfoScanner {
    var running by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    /** Held back by playback, capture or a trace, not by the user. */
    var waiting by mutableStateOf(false)
        private set
    /** This run's files and where each one is. Kept after the run so failures can be retried. */
    val jobs = mutableStateMapOf<String, InfoJob>()

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** [again] reads the files even when nothing changed: the user picked them. */
    fun start(context: Context, paths: List<String>, again: Boolean = false) {
        if (running) return
        val app = context.applicationContext
        running = true; paused = false
        jobs.clear()
        job = scope.launch {
            try {
                MediaInfoStore.ensureLoaded(app)
                val pending = paths.distinct().filter { path ->
                    val file = File(path)
                    path.startsWith("/") && !path.startsWith("//") && (again ||
                        needsInspection(MediaInfoStore.records[path], file.isFile, file.length(), file.lastModified()))
                }
                pending.forEach { jobs[it] = InfoJob.QUEUED }
                for (path in pending) {
                    while (paused || !scanMayRun(VoicePlayerRegistry.current != null, GlassesCapture.active != null, GlassesCapture.tracing)) {
                        waiting = !paused
                        delay(500)
                    }
                    waiting = false
                    // Hidden while the scan was running: leave it alone.
                    if (hiddenRecords(listOf(path), loadSecretVideoPaths(app), loadSecretFolderPaths(app)).isNotEmpty()) { jobs.remove(path); continue }
                    jobs[path] = InfoJob.RUNNING
                    val record = runInterruptible { MediaInspector.inspect(app, path) }
                    MediaInfoStore.put(app, path, record)
                    jobs[path] = jobResult(record.outcome)
                }
            } finally {
                jobs.filterValues { it == InfoJob.QUEUED || it == InfoJob.RUNNING }.keys.toList().forEach { jobs[it] = InfoJob.CANCELLED }
                waiting = false; paused = false; running = false
                MediaInfoStore.scanFinished()
            }
        }
    }

    fun pause() { if (running) paused = true }
    fun resume() { paused = false }
    fun stop() { job?.cancel() }
    fun retryFailed(context: Context) =
        start(context, jobs.filterValues { it == InfoJob.FAILED }.keys.toList(), again = true)
}
