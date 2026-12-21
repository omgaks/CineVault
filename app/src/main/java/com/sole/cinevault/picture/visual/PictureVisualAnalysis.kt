package com.sole.cinevault.picture.visual

import android.content.Context
import android.os.SystemClock
import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Whether a title may be analysed, and why not. Pure, so the rules are testable. */
data class VisualEligibility(val allowed: Boolean, val reason: String)

object PictureVisualEligibility {
    fun check(
        path: String, isStream: Boolean, protected: Boolean, hdrSignalled: Boolean,
        width: Int, height: Int, durationMs: Long,
    ): VisualEligibility = when {
        isStream || !(path.startsWith("/") || path.startsWith("content://")) ->
            VisualEligibility(false, "network or stream source")
        protected -> VisualEligibility(false, "protected content")
        hdrSignalled -> VisualEligibility(false, "HDR source")
        width > 4096 || height > 2160 -> VisualEligibility(false, "resolution above 4K")
        durationMs in 1 until 120_000L -> VisualEligibility(false, "clip too short")
        durationMs <= 0L -> VisualEligibility(false, "duration unknown")
        else -> VisualEligibility(true, "eligible")
    }
}

sealed interface VisualOutcome {
    data class Skipped(val reason: String) : VisualOutcome
    data class Done(val verdict: VisualVerdict, val durationMs: Long, val fromCache: Boolean) : VisualOutcome
}

/**
 * Runs one bounded, cancellable background analysis at a time across the whole app.
 * The caller (a composition-scoped effect) cancels it when the film, profile or setting changes.
 */
object PictureVisualAnalysis {
    /** Bump when thresholds or rules change: cached results from older rules are recomputed. */
    const val CLASSIFIER_VERSION = 1
    private const val FRAME_WIDTH = 256
    private val single = Mutex()

    suspend fun run(
        context: Context, path: String, durationMs: Long, layout: PictureFrameLayout,
        source: PictureFrameSource, mayContinue: suspend () -> Boolean,
    ): VisualOutcome {
        PictureVisualCache.load(context, path)?.let { return VisualOutcome.Done(it, 0L, fromCache = true) }
        // tryLock: never queue behind another title's analysis; this one simply waits its turn
        // next time rather than piling up work.
        if (!single.tryLock()) return VisualOutcome.Skipped("another analysis is running")
        try {
            val started = SystemClock.elapsedRealtime()
            val times = PictureFrameAnalyzer.sampleTimesMs(durationMs)
            if (times.isEmpty()) return VisualOutcome.Skipped("clip too short")
            val frames = source.frames(times, FRAME_WIDTH, layout, mayContinue)
            if (frames.size < PictureVisualThresholds.MIN_ACCEPTED) {
                return VisualOutcome.Skipped(if (frames.isEmpty()) "no frames read" else "stopped early")
            }
            val verdict = PictureFrameAnalyzer.verdict(frames.map { PictureFrameAnalyzer.read(it, layout) })
            PictureVisualCache.save(context, path, verdict)
            return VisualOutcome.Done(verdict, SystemClock.elapsedRealtime() - started, fromCache = false)
        } finally {
            single.unlock()
        }
    }
}

/**
 * Remembers each analysed film so it is never scanned twice. Keys are hashed (path, size,
 * modification time, classifier version), so no file name is stored, and a changed file or
 * newer rules simply miss the cache. Excluded from backups: it is regenerable.
 */
object PictureVisualCache {
    private const val PREFS = "cinevault_picture_visual"
    private const val MAX_ENTRIES = 600

    internal fun key(path: String, size: Long, modified: Long, version: Int = PictureVisualAnalysis.CLASSIFIER_VERSION): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$version|$path|$size|$modified".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun keyFor(path: String): String {
        val file = if (path.startsWith("/")) File(path) else null
        return key(path, file?.length() ?: 0L, file?.lastModified() ?: 0L)
    }

    internal fun encode(v: VisualVerdict, savedAt: Long): String =
        listOf(v.content?.name ?: "-", v.confidence.name, v.accepted, v.rejected, v.medianNoise ?: "-", savedAt)
            .joinToString(",")

    internal fun decode(text: String): VisualVerdict? {
        val p = text.split(',')
        if (p.size != 6) return null
        return runCatching {
            VisualVerdict(
                content = p[0].takeIf { it != "-" }?.let { PictureContent.valueOf(it) },
                confidence = PictureConfidence.valueOf(p[1]),
                accepted = p[2].toInt(), rejected = p[3].toInt(), votes = emptyMap(),
                reason = "remembered from an earlier analysis",
                medianNoise = p[4].takeIf { it != "-" }?.toFloat(),
            )
        }.getOrNull()
    }

    fun load(context: Context, path: String): VisualVerdict? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(keyFor(path), null)?.let(::decode)

    fun save(context: Context, path: String, verdict: VisualVerdict) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val edit = prefs.edit()
        val all = prefs.all
        if (all.size >= MAX_ENTRIES) {
            // Drop the oldest tenth rather than growing without bound.
            all.entries.sortedBy { (it.value as? String)?.substringAfterLast(',')?.toLongOrNull() ?: 0L }
                .take(MAX_ENTRIES / 10).forEach { edit.remove(it.key) }
        }
        edit.putString(keyFor(path), encode(verdict, System.currentTimeMillis())).apply()
    }
}
