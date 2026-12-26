package com.sole.cinevault.picture.visual

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** Whether a title may be analysed, and why not. Pure, so the rules are testable. */
data class VisualEligibility(val allowed: Boolean, val reason: String)

object PictureVisualEligibility {
    fun check(
        path: String, isStream: Boolean, protected: Boolean, hdrSignalled: Boolean,
        width: Int, height: Int, durationMs: Long, lowRamDevice: Boolean = false,
    ): VisualEligibility = when {
        isStream || !(path.startsWith("/") || path.startsWith("content://")) ->
            VisualEligibility(false, "network or stream source")
        protected -> VisualEligibility(false, "protected content")
        hdrSignalled -> VisualEligibility(false, "HDR source")
        width > 4096 || height > 2160 -> VisualEligibility(false, "resolution above 4K")
        lowRamDevice -> VisualEligibility(false, "low-memory device")
        durationMs in 1 until 120_000L -> VisualEligibility(false, "clip too short")
        durationMs <= 0L -> VisualEligibility(false, "duration unknown")
        else -> VisualEligibility(true, "eligible")
    }

    /**
     * Checked before the decoder opens and between samples: a reason to stop when the title or
     * setting changed, the app is in the background, playback shows strain (dropped frames,
     * including glasses stereo output), or the device is warm or low on memory. Null = continue.
     */
    fun runtimeStop(
        sameTitle: Boolean, autoStillOn: Boolean, appVisible: Boolean,
        playbackUnderPressure: Boolean, devicePressure: String?,
    ): String? = when {
        !sameTitle -> "title changed"
        !autoStillOn -> "Auto or enhancement switched off"
        !appVisible -> "app in background"
        playbackUnderPressure -> "playback under pressure"
        devicePressure != null -> devicePressure
        else -> null
    }
}

/** The file facts a cached verdict belongs to; any change misses the cache. */
data class VisualIdentity(
    val path: String, val size: Long, val modified: Long, val layout: PictureFrameLayout, val durationSec: Long,
) {
    companion object {
        /** Reads file or SAF document facts. Must run off the UI thread. */
        fun read(context: Context, path: String, layout: PictureFrameLayout, durationMs: Long): VisualIdentity {
            var size = 0L
            var modified = 0L
            if (path.startsWith("/")) {
                val file = File(path)
                size = file.length()
                modified = file.lastModified()
            } else if (path.startsWith("content://")) {
                val uri = Uri.parse(path)
                // One column per query: providers reject unknown columns individually.
                for (column in listOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                        MediaStore.MediaColumns.DATE_MODIFIED)) {
                    try {
                        context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { c ->
                            if (c.moveToFirst() && !c.isNull(0)) when (column) {
                                OpenableColumns.SIZE -> size = c.getLong(0)
                                DocumentsContract.Document.COLUMN_LAST_MODIFIED -> modified = c.getLong(0)
                                else -> if (modified == 0L) modified = c.getLong(0) * 1000L
                            }
                        }
                    } catch (_: IllegalArgumentException) {
                        // Column not offered by this provider.
                    } catch (_: SecurityException) {
                        // Permission lapsed: the identity is weaker, never wrong.
                    } catch (_: UnsupportedOperationException) {
                        // Provider does not support queries.
                    }
                }
            }
            return VisualIdentity(path, size, modified, layout, durationMs / 1000L)
        }
    }
}

sealed interface VisualOutcome {
    data class Skipped(val reason: String) : VisualOutcome
    data class Done(val verdict: VisualVerdict, val durationMs: Long, val fromCache: Boolean) : VisualOutcome
}

/**
 * Runs one bounded, cancellable background analysis at a time across the whole app. Pixel
 * analysis runs on Dispatchers.Default, cache and file work on Dispatchers.IO, native frame
 * extraction on [PictureVisualWorker]; nothing heavy on the UI thread.
 */
object PictureVisualAnalysis {
    /** Bump when thresholds, rules or the cache key change: older results are recomputed. */
    // 3: half-packed stereo eyes are restored to their true shape before measuring (b8 audit).
    // A version change gives each film exactly one fresh analysis on its next play.
    const val CLASSIFIER_VERSION = 3
    private const val FRAME_WIDTH = 256
    private val single = Mutex()

    suspend fun run(
        context: Context, identity: VisualIdentity, durationMs: Long,
        source: PictureFrameSource, mayContinue: suspend () -> Boolean,
        bypassCache: Boolean = false,
    ): VisualOutcome {
        if (!bypassCache) withContext(Dispatchers.IO) { PictureVisualCache.load(context, identity) }
            ?.let { return VisualOutcome.Done(it, 0L, fromCache = true) }
        // Never queue behind another title's analysis.
        if (!single.tryLock()) return VisualOutcome.Skipped("another analysis is running")
        try {
            val started = SystemClock.elapsedRealtime()
            val look = withContext(Dispatchers.IO) { PictureVisualCache.nextLook(context, identity) }
            val times = PictureFrameAnalyzer.sampleTimesMs(durationMs, look = look)
            com.sole.cinevault.glasses.GlassesTrace.event("picture visual look=$look")
            if (times.isEmpty()) return VisualOutcome.Skipped("clip too short")
            val frames = source.frames(times, FRAME_WIDTH, identity.layout, mayContinue)
            if (frames.size < PictureVisualThresholds.MIN_ACCEPTED) {
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "picture visual frames classifier=$CLASSIFIER_VERSION read=${frames.size} of=${times.size} needed=${PictureVisualThresholds.MIN_ACCEPTED}")
                return VisualOutcome.Skipped(if (frames.isEmpty()) "no frames read" else "stopped early (${frames.size} of ${times.size} frames)")
            }
            val verdict = withContext(Dispatchers.Default) {
                val readings = frames.map { PictureFrameAnalyzer.read(it, identity.layout) }
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "picture visual frames classifier=$CLASSIFIER_VERSION layout=${identity.layout} " +
                        "halfPacked=${frames.firstOrNull()?.let { PictureFrameAnalyzer.halfPacked(it, identity.layout) }} " +
                        PictureFrameAnalyzer.summary(readings))
                PictureFrameAnalyzer.verdict(readings)
            }
            withContext(Dispatchers.IO) { PictureVisualCache.save(context, identity, verdict) }
            return VisualOutcome.Done(verdict, SystemClock.elapsedRealtime() - started, fromCache = false)
        } finally {
            single.unlock()
        }
    }
}

/**
 * Remembers each analysed film so it is never scanned twice. Keys are hashed (classifier
 * version, path, size, modification time, stereo packing, duration), so no file name is stored
 * and any change simply misses. Excluded from backups: it is regenerable. Call off the UI thread.
 */
object PictureVisualCache {
    private const val PREFS = "cinevault_picture_visual"
    private const val MAX_ENTRIES = 1_200 // two per film: the result and its look count
    private const val FORMAT = "2"

    internal fun key(identity: VisualIdentity, version: Int = PictureVisualAnalysis.CLASSIFIER_VERSION): String {
        val raw = "$version|${identity.path}|${identity.size}|${identity.modified}|${identity.layout}|${identity.durationSec}"
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(32)
    }

    /** Keeps content, confidence, counts, votes, reason and noise, so mixed/undecided results survive. */
    internal fun encode(v: VisualVerdict, savedAt: Long): String = listOf(
        FORMAT, v.content?.name ?: "-", v.confidence.name, v.accepted, v.rejected, v.medianNoise ?: "-",
        v.votes.entries.joinToString(";") { "${it.key.name}:${it.value}" }.ifEmpty { "-" },
        v.reason.replace('|', '/'), savedAt,
    ).joinToString("|")

    internal fun decode(text: String): VisualVerdict? {
        val p = text.split('|')
        if (p.size != 9 || p[0] != FORMAT) return null
        return runCatching {
            VisualVerdict(
                content = p[1].takeIf { it != "-" }?.let { PictureContent.valueOf(it) },
                confidence = PictureConfidence.valueOf(p[2]),
                accepted = p[3].toInt(), rejected = p[4].toInt(),
                votes = if (p[6] == "-") emptyMap() else p[6].split(';').associate {
                    val (k, n) = it.split(':')
                    PictureContent.valueOf(k) to n.toInt()
                },
                reason = p[7],
                medianNoise = p[5].takeIf { it != "-" }?.toFloat(),
            )
        }.getOrNull()
    }

    /** 0 for the first look at this film, then 1, 2, ... A plain number, dropped with the oldest entries. */
    fun nextLook(context: Context, identity: VisualIdentity): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val name = "look" + key(identity)
        // A result from before looks were counted means the first six moments were already used.
        val look = prefs.getInt(name, if (prefs.contains(key(identity))) 1 else 0)
        prefs.edit().putInt(name, look + 1).apply()
        return look
    }

    private fun savedAt(text: String): Long = text.substringAfterLast('|').toLongOrNull() ?: 0L

    /** Drops one film's remembered result so the next run looks again. */
    fun forget(context: Context, identity: VisualIdentity) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key(identity)).apply()
    }

    /**
     * B11-04: a reliable result (a category at MEDIUM or better) is kept; a weak or inconclusive
     * one expires after three days so the film gets another look (b10 T2 replayed `content=null`
     * eight times in one session). Look Again ignores both rules by bypassing the cache.
     */
    fun load(context: Context, identity: VisualIdentity, nowMs: Long = System.currentTimeMillis()): VisualVerdict? {
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(identity), null) ?: return null
        val verdict = decode(text) ?: return null
        return verdict.takeIf { cachedVerdictUsable(it, savedAt(text), nowMs) }
    }

    fun save(context: Context, identity: VisualIdentity, verdict: VisualVerdict) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val edit = prefs.edit()
        val all = prefs.all
        if (all.size >= MAX_ENTRIES) {
            // Drop the oldest tenth (older-format entries sort first) rather than growing without bound.
            all.entries.sortedBy { (it.value as? String)?.let(::savedAt) ?: 0L }
                .take(MAX_ENTRIES / 10).forEach { edit.remove(it.key) }
        }
        edit.putString(key(identity), encode(verdict, System.currentTimeMillis())).apply()
    }
}

/** Three days, for weak or inconclusive results only. */
internal const val WEAK_RESULT_TTL_MS = 3L * 24 * 60 * 60 * 1000

/** A reliable verdict is kept indefinitely; a weak one only for [WEAK_RESULT_TTL_MS]. */
internal fun cachedVerdictUsable(verdict: VisualVerdict, savedAtMs: Long, nowMs: Long): Boolean {
    val reliable = verdict.content != null && verdict.confidence >= PictureConfidence.MEDIUM
    return reliable || (savedAtMs > 0 && nowMs - savedAtMs in 0 until WEAK_RESULT_TTL_MS)
}

