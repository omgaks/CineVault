package com.sole.cinevault.glasses.capture

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Public folder for readable diagnostic traces, under the device's Downloads. */
internal const val TRACE_DOWNLOADS_FOLDER = "Download/CineVault/Traces/"

/** "CineVault_b8_Trace_20261222_183025.txt": build number, kind and local time only. */
internal fun traceFileName(buildNumber: Int, kind: String, atMillis: Long, locale: Locale = Locale.ROOT): String =
    "CineVault_b${buildNumber}_${kind}_" + SimpleDateFormat("yyyyMMdd_HHmmss", locale).format(Date(atMillis)) + ".txt"

/** Shown to the user after a save: what was written and where to find it. */
internal data class TraceSaved(val name: String, val uri: Uri) {
    val location get() = "Downloads/CineVault/Traces"
}

/** Auto-export of manual traces to Downloads: on by default only in private test builds. */
internal fun traceDownloadsSettings(context: Context) =
    context.getSharedPreferences("cinevault_trace_export", Context.MODE_PRIVATE)

internal fun traceDownloadsEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val prefs = traceDownloadsSettings(context)
    val (value, clear) = traceExportPreference(
        stored = if (prefs.contains("auto")) prefs.getBoolean("auto", false) else null,
        restored = prefs.getBoolean(TRACE_DEFAULT_RESTORED_KEY, false),
        privateTest = com.sole.cinevault.glasses.GlassesTrace.privateTestBuild,
    )
    if (com.sole.cinevault.glasses.GlassesTrace.privateTestBuild && !prefs.getBoolean(TRACE_DEFAULT_RESTORED_KEY, false)) {
        prefs.edit().apply { if (clear) remove("auto") }.putBoolean(TRACE_DEFAULT_RESTORED_KEY, true).apply()
    }
    return value
}

/**
 * Writes [text] as a new file in Downloads/CineVault/Traces through MediaStore. No storage
 * permission is involved; the file stays pending (invisible) until it is complete.
 */
@RequiresApi(29)
internal fun exportTraceToDownloads(context: Context, name: String, text: String): TraceSaved =
    writePendingDownload(context, name, "text/plain", TRACE_DOWNLOADS_FOLDER) { it.write(text.toByteArray(Charsets.UTF_8)) }

@RequiresApi(29)
internal fun writePendingDownload(context: Context, name: String, mime: String, folder: String,
    write: (java.io.OutputStream) -> Unit): TraceSaved {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Downloads unavailable")
    var done = false
    try {
        resolver.openOutputStream(uri)?.use(write) ?: throw IOException("Downloads unavailable")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        done = resolver.update(uri, values, null, null) == 1
        if (!done) throw IOException("Downloads unavailable")
        return TraceSaved(name, uri)
    } finally {
        if (!done) resolver.delete(uri, null, null)
    }
}

/** Opens or shares a saved trace with the user's own apps. */
internal fun openTrace(context: Context, saved: TraceSaved, share: Boolean): Boolean {
    val intent = if (share) android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_STREAM, saved.uri)
        clipData = android.content.ClipData.newRawUri(saved.name, saved.uri)
    } else android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(saved.uri, "text/plain")
    intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(android.content.Intent.createChooser(intent, if (share) "Share trace" else "Open trace")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: android.content.ActivityNotFoundException) {
        false
    }
}
