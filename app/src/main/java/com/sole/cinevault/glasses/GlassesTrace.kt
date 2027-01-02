package com.sole.cinevault.glasses

import android.content.Context
import android.os.Build
import com.sole.cinevault.BuildConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

internal class DiagnosticBuffer(private val limit: Int = 250) {
    /** The newest [count] lines, oldest first. */
    @Synchronized fun tail(count: Int): List<String> = entries.toList().takeLast(count)
    private val entries = ArrayDeque<String>()
    /** Oldest lines given up because the buffer was full. */
    @get:Synchronized var dropped = 0
        private set
    @Synchronized fun append(line: String) {
        if (entries.size == limit) { entries.removeFirst(); dropped++ }
        entries.addLast(line.take(512))
    }
    @Synchronized fun text() = entries.joinToString("\n")
    @Synchronized fun clear() { entries.clear(); dropped = 0 }
}

/**
 * App-wide session diagnostics (the name predates its use outside glasses mode). A bounded
 * rolling log from app start, persisted privately for the last few sessions, plus the manual
 * Record Trace buffer, which also carries the events just before Start.
 *
 * Only fixed event vocabulary, opaque IDs, dimensions and counters. Never pass media names,
 * URLs, exception messages, device display names, pairing payloads or subtitle text here. */
internal object GlassesTrace {
    /** Session lines kept in memory and in each persisted session file. */
    const val SESSION_LINES = 600
    /** Upper bound for one manual trace (about 4 MB at the 512-character line cap). */
    const val TRACE_LINES = 8000
    /** Session lines copied into a manual trace so it shows what led up to Start. */
    const val PRE_ROLL_LINES = 150
    val privateTestBuild get() = com.sole.cinevault.glasses.capture.isPrivateTestIdentity(
        BuildConfig.APPLICATION_ID, BuildConfig.BUILD_CHANNEL)
    val session = UUID.randomUUID().toString().take(8)
    val build get() = "CineVault ${BuildConfig.VERSION_NAME} b${BuildConfig.VERSION_CODE} ${BuildConfig.BUILD_SHA} " +
        "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT} session=$session"
    private val buffer = DiagnosticBuffer(SESSION_LINES)
    private val updates = Channel<File>(Channel.CONFLATED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var directory: File? = null
    @Volatile var playback = "-"
    @Volatile var presentation = "-"
    @Volatile private var recording: DiagnosticBuffer? = null
    @Volatile private var started = 0L

    init {
        scope.launch {
            for (dir in updates) {
                try {
                    dir.mkdirs()
                    val current = File(dir, "$session.txt")
                    dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)
                        ?.filter { it != current }?.forEach { it.delete() }
                    current.writeText(currentText())
                } catch (_: java.io.IOException) {
                    android.util.Log.w("GlassesTrace", "Could not persist diagnostics")
                }
                delay(750)
            }
        }
    }

    fun currentText() = "$build\n${buffer.text()}"
    fun history(context: Context): String = File(context.noBackupFilesDir, "display-events").listFiles()
        ?.filter { it.name != "$session.txt" }?.sortedByDescending { it.lastModified() }
        ?.take(3)?.joinToString("\n") {
            try { it.readText() } catch (_: java.io.IOException) { "Session unavailable" }
        }.orEmpty()

    fun clear() {
        buffer.clear()
        directory?.let { updates.trySend(it) }
    }

    /** Deletes the persisted earlier sessions (Settings › About › History › Clear). */
    fun clearHistory(context: Context) {
        scope.launch {
            File(context.applicationContext.noBackupFilesDir, "display-events").listFiles()
                ?.filter { it.name != "$session.txt" }?.forEach { it.delete() }
        }
    }

    /** Called once from app start so the session log is saved from launch, not first glasses use. */
    fun attach(context: Context) {
        if (directory != null) return
        log(context, "app start channel=${BuildConfig.BUILD_CHANNEL}")
    }

    /** A handled failure: where it happened and the exception type only, never its message. */
    fun nonFatal(where: String, failure: Throwable) {
        event("non-fatal where=$where type=${failure.javaClass.simpleName}")
    }

    @Volatile private var paused = false
    private class Attached(val start: Long, val lines: DiagnosticBuffer, @Volatile var held: Boolean = false)
    @Volatile private var attached: Attached? = null
    fun startAttached() {
        check(attached == null)
        attached = Attached(android.os.SystemClock.elapsedRealtime(), DiagnosticBuffer(TRACE_LINES).also { trace ->
            preRoll(buffer.tail(PRE_ROLL_LINES)).forEach(trace::append)
        })
        event("attached trace started")
    }
    fun pauseAttached(value: Boolean) { attached?.held = value }
    fun finishAttached(): String {
        val session = attached
        attached = null
        return session?.let { recordingText(it.lines) } ?: "$build\n"
    }
    private fun appendAttached(line: String) {
        val session = attached ?: return
        if (!session.held) session.lines.append("+${android.os.SystemClock.elapsedRealtime() - session.start}ms $line")
    }
    val collecting get() = (recording != null && !paused) || attached?.held == false
    private var lastPoint = 0L
    fun pointer(x: Float, y: Float, pressed: Boolean, move: Boolean) {
        if (!collecting) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (pressed && now - lastPoint < 150) return
        lastPoint = now
        val point = "halo x=${(x*1000).toInt()} y=${(y*1000).toInt()} pressed=$pressed move=$move"
        appendAttached(point)
        if (!paused) recording?.append("+${now-started}ms $point")
    }
    fun pauseRecording(value: Boolean) {
        if (value) event("capture paused")
        paused = value
        if (!value) event("capture resumed")
    }
    fun startRecording() {
        paused = false
        started = android.os.SystemClock.elapsedRealtime()
        recording = DiagnosticBuffer(TRACE_LINES).also { trace ->
            preRoll(buffer.tail(PRE_ROLL_LINES)).forEach(trace::append)
        }
        event("trace started")
    }
    /** The manual trace so far, for crash checkpoints; null when none is recording. */
    fun recordingSnapshot(): String? = recording?.let(::recordingText)
    /** Lines the running trace had to give up; 0 while it is complete. */
    val recordingDropped: Int get() = recording?.dropped ?: 0
    private fun recordingText(trace: DiagnosticBuffer) = build + "\n" + droppedNote(trace.dropped) + trace.text()
    fun finishRecording(): String {
        paused = false
        event("trace stopped")
        val result = recording?.let(::recordingText) ?: "$build\n"
        recording = null
        return result
    }

    fun log(context: Context, message: String) {
        directory = File(context.applicationContext.noBackupFilesDir, "display-events")
        event(message)
    }

    fun event(message: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.ROOT).format(Date())
        val line = "$stamp player=$playback window=$presentation $message"
        buffer.append(line)
        appendAttached(line)
        if (!paused) recording?.append("+${android.os.SystemClock.elapsedRealtime() - started}ms $line")
        directory?.let { updates.trySend(it) }
    }
}

/** B13-02: a trace that lost its oldest lines says so on top; a complete one says nothing. */
internal fun droppedNote(dropped: Int) = if (dropped <= 0) "" else "--- oldest $dropped lines dropped: trace reached its size limit ---\n"

/** Session lines placed ahead of a manual trace, marked so they are not read as recorded. */
internal fun preRoll(lines: List<String>): List<String> =
    if (lines.isEmpty()) emptyList() else listOf("--- before trace start (${lines.size} session events) ---") +
        lines.map { "[before] $it" } + "--- trace ---"
