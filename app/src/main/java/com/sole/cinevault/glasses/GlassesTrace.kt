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
    private val entries = ArrayDeque<String>()
    @Synchronized fun append(line: String) {
        if (entries.size == limit) entries.removeFirst()
        entries.addLast(line.take(512))
    }
    @Synchronized fun text() = entries.joinToString("\n")
    @Synchronized fun clear() = entries.clear()
}

/** Only fixed event vocabulary, opaque IDs, dimensions and counters. Never pass media names,
 * URLs, exception messages, device display names, pairing payloads or subtitle text here. */
internal object GlassesTrace {
    val session = UUID.randomUUID().toString().take(8)
    val build get() = "CineVault ${BuildConfig.VERSION_NAME} b${BuildConfig.VERSION_CODE} ${BuildConfig.BUILD_SHA} " +
        "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT} session=$session"
    private val buffer = DiagnosticBuffer()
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

    @Volatile private var paused = false
    val collecting get() = recording != null && !paused
    private var lastPoint = 0L
    fun pointer(x: Float, y: Float, pressed: Boolean, move: Boolean) {
        if (recording == null || paused) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (pressed && now - lastPoint < 150) return
        lastPoint = now
        recording?.append("+${now-started}ms halo x=${(x*1000).toInt()} y=${(y*1000).toInt()} pressed=$pressed move=$move")
    }
    fun pauseRecording(value: Boolean) {
        if (value) event("capture paused")
        paused = value
        if (!value) event("capture resumed")
    }
    fun startRecording() {
        paused = false
        started = android.os.SystemClock.elapsedRealtime()
        recording = DiagnosticBuffer(1200)
        event("trace started")
    }
    fun finishRecording(): String {
        paused = false
        event("trace stopped")
        val result = "$build\n${recording?.text().orEmpty()}"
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
        if (!paused) recording?.append("+${android.os.SystemClock.elapsedRealtime() - started}ms $line")
        directory?.let { updates.trySend(it) }
    }
}
