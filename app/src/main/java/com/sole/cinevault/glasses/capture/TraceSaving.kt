package com.sole.cinevault.glasses.capture

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * B12-06: reliable saving of manually recorded traces.
 *
 * - Private test builds are recognised by channel or by a `.test…` package (b4 onward ships as
 *   `com.sole.cinevault.testb4`, which the b11 `endsWith(".test")` check missed).
 * - The Downloads default is restored once for private test builds that stored "off" before b12;
 *   an opt-out chosen after that is kept.
 * - While a trace records, a bounded private checkpoint is replaced atomically every few seconds
 *   by one writer. A checkpoint left by a process that died is turned into a normal private trace
 *   on the next launch for the same profile and exported like any other.
 * - The latest saved trace (private name, Downloads name and outcome) survives restarts so
 *   History and Diagnostics can open it without searching.
 */
internal fun isPrivateTestIdentity(applicationId: String, channel: String): Boolean =
    channel == "Private test" || Regex("""\.test[a-z0-9]*$""").containsMatchIn(applicationId)

internal const val TRACE_DEFAULT_RESTORED_KEY = "auto_default_restored_b12"

/**
 * Applies the one-time b12 restore to a stored preference map. Returns the value to use and
 * whether the stored "auto" entry must be cleared. Pure so the migration rules are testable.
 */
internal fun traceExportPreference(stored: Boolean?, restored: Boolean, privateTest: Boolean): Pair<Boolean, Boolean> {
    if (privateTest && !restored) return true to (stored != null)
    return (stored ?: privateTest) to false
}

/** Checkpoint files for traces still recording (or interrupted), inside the profile's capture folder. */
internal class TraceCheckpoints(private val dir: File) {
    fun file(name: String) = File(dir, "$name$SUFFIX")

    /** Atomic replacement: a reader sees the previous checkpoint or the new one, never half. */
    fun write(name: String, text: String) {
        dir.mkdirs()
        val tmp = File(dir, "$name$SUFFIX.tmp")
        tmp.writeText(text)
        val target = file(name)
        if (!tmp.renameTo(target)) {
            target.delete()
            check(tmp.renameTo(target))
        }
    }

    fun clear(name: String) {
        file(name).delete()
        File(dir, "$name$SUFFIX.tmp").delete()
    }

    fun pending(): List<String> = dir.listFiles()
        ?.filter { it.name.endsWith(SUFFIX) }
        ?.map { it.name.removeSuffix(SUFFIX) }
        ?.sorted().orEmpty()

    /**
     * Turns an interrupted checkpoint into "<name>.txt". Never overwrites a trace that was already
     * saved (the checkpoint is then just removed). Returns the recovered text, or null.
     */
    fun recover(name: String, note: String): String? {
        val source = file(name)
        File(dir, "$name$SUFFIX.tmp").delete()
        val final = File(dir, "$name.txt")
        if (final.exists()) {
            source.delete()
            return null
        }
        val text = runCatching { source.readText() }.getOrNull() ?: return null.also { source.delete() }
        val recovered = text.trimEnd() + "\n$note\n"
        val part = File(dir, "$name.trace.part")
        part.writeText(recovered)
        check(part.renameTo(final))
        source.delete()
        return recovered
    }

    companion object {
        const val SUFFIX = ".trace.ckpt"
        const val INTERVAL_MS = 4_000L
    }
}

/** What happened to the latest manual trace, kept across restarts per profile. */
internal data class LatestTrace(
    val privateName: String,
    val downloadsName: String?,
    val uri: String?,
    val savedAt: Long,
    val recovered: Boolean,
) {
    val inDownloads get() = downloadsName != null && uri != null
    val publicPath get() = downloadsName?.let { "Downloads/CineVault/Traces/$it" }
    fun asSaved(): TraceSaved? = if (inDownloads) TraceSaved(downloadsName!!, Uri.parse(uri)) else null
}

internal object LatestTraceStore {
    private fun prefs(context: Context, profile: String) = context.applicationContext
        .getSharedPreferences("cinevault_latest_trace_" + Uri.encode(profile).replace(".", "_"), Context.MODE_PRIVATE)

    fun save(context: Context, profile: String, latest: LatestTrace) {
        prefs(context, profile).edit()
            .putString("private", latest.privateName)
            .putString("downloads", latest.downloadsName)
            .putString("uri", latest.uri)
            .putLong("at", latest.savedAt)
            .putBoolean("recovered", latest.recovered)
            .apply()
    }

    fun read(context: Context, profile: String): LatestTrace? {
        val p = prefs(context, profile)
        val name = p.getString("private", null) ?: return null
        return LatestTrace(name, p.getString("downloads", null), p.getString("uri", null),
            p.getLong("at", 0L), p.getBoolean("recovered", false))
    }
}

/** Opens Downloads/CineVault/Traces in the device's file manager, or Downloads as a fallback. */
internal fun openTracesFolder(context: Context): Boolean {
    val flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
    val folder = runCatching {
        android.provider.DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:Download/CineVault/Traces")
    }.getOrNull()
    val attempts = listOfNotNull(
        folder?.let {
            android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(it, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
        },
        android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS),
    )
    for (intent in attempts) {
        try {
            context.startActivity(intent.addFlags(flags))
            return true
        } catch (_: android.content.ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    return false
}
