package com.sole.cinevault.glasses.capture

import android.util.AtomicFile
import com.sole.cinevault.glasses.GlassesTrace
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal enum class CaptureResult { STARTED, STOPPED, INTERRUPTED, SAVED, FAILED }

internal data class CaptureEvent(
    val timestamp: Long,
    val kind: CaptureKind,
    val result: CaptureResult,
    val seconds: Int,
    val packed: Boolean,
    val reference: String = "",
) {
    fun encode() = listOf(timestamp, kind.name, result.name, seconds, packed, reference).joinToString("|")

    companion object {
        fun decode(line: String): CaptureEvent? {
            val parts = line.split('|')
            if (parts.size != 6) return null
            val time = parts[0].toLongOrNull()?.takeIf { it >= 0 } ?: return null
            val kind = CaptureKind.entries.find { it.name == parts[1] } ?: return null
            val result = CaptureResult.entries.find { it.name == parts[2] } ?: return null
            val duration = parts[3].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val packed = parts[4].toBooleanStrictOrNull() ?: return null
            val ref = parts[5]
            if (ref.isNotEmpty() && (result != CaptureResult.SAVED ||
                !ref.endsWith("."+kind.suffix) || captureBase(ref.substringBeforeLast('.')) == null)) return null
            return CaptureEvent(time, kind, result, duration, packed, ref)
        }
    }
}

internal fun historyRows(rows: Sequence<String>) = rows.mapNotNull(CaptureEvent::decode).take(200).toList()

/** Small private journal. No title, media URI, device name or free-form error string. */
internal object CaptureHistory {
    private val lock = Any()
    private fun file(dir: File) = AtomicFile(File(dir, ".events"))

    fun read(dir: File): List<CaptureEvent> = synchronized(lock) {
        try {
            file(dir).openRead().bufferedReader().useLines(::historyRows)
        } catch (_: IOException) { emptyList() }
    }

    private fun edit(dir: File, transform: (List<CaptureEvent>) -> List<CaptureEvent>): Boolean = synchronized(lock) {
        val store = file(dir)
        try {
            val data = transform(read(dir)).take(200).joinToString("\n") { it.encode() }
            val stream = store.startWrite()
            try {
                stream.write(data.toByteArray())
                store.finishWrite(stream)
            } catch (error: IOException) {
                store.failWrite(stream)
                throw error
            }
            true
        } catch (_: IOException) {
            GlassesTrace.event("capture history unavailable")
            false
        }
    }

    suspend fun append(dir: File, event: CaptureEvent) = withContext(NonCancellable + Dispatchers.IO) {
        edit(dir) { listOf(event) + it }
    }

    fun changeReference(file: File, newBase: String?) {
        val parent = file.parentFile ?: return
        edit(parent) { rows ->
            rows.map { row ->
                val relatedTrace = newBase != null && row.reference == file.nameWithoutExtension + ".txt"
                if (row.reference != file.name && !relatedTrace) row
                else row.copy(reference = newBase?.let { "$it.${row.kind.suffix}" }.orEmpty())
            }
        }
    }
}

internal fun CaptureEvent.matches(filter: CaptureKind?, since: Long) =
    (filter == null || kind == filter) && timestamp >= since

internal fun CaptureEvent.savedFile(dir: File): File? {
    if (result != CaptureResult.SAVED || reference.isBlank() || CaptureEvent.decode(encode()) != this) return null
    return try {
        File(dir, reference).takeIf { it.isFile && it.canonicalFile.parentFile == dir.canonicalFile }
    } catch (_: IOException) { null }
}
