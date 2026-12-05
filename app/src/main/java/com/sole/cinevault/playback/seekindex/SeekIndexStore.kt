package com.sole.cinevault.playback.seekindex

import android.content.Context
import android.net.Uri
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Keeps each film's seek index on the device so it is built once and reused. One small file per
 * film (a few KB to a few hundred KB), saved while the scan runs, so a film closed halfway
 * carries on from there next time. A saved index is only used while the file still has the same
 * size and last-changed time, and it is removed when the film is deleted.
 */
internal object SeekIndexStore {
    private const val MAGIC = 0x43565849 // "CVXI"
    private const val VERSION = 1

    @Volatile private var dir: File? = null
    private var purged = false

    class Saved(
        val durationUs: Long,
        val complete: Boolean,
        val resumeAt: Long,
        val times: LongArray,
        val offsets: LongArray,
    )

    /** Sets up the folder and, once per app run, drops indexes whose file is gone from the device. */
    @Synchronized
    fun init(context: Context) {
        if (dir == null) {
            dir = File(context.applicationContext.filesDir, "seek_index").also { it.mkdirs() }
        }
        if (!purged) {
            purged = true
            Thread({ purgeMissing() }, "seek-index-purge").apply { isDaemon = true; start() }
        }
    }

    /** Tests point the store at a temporary folder instead of the app's own. */
    internal fun useDirectory(folder: File) {
        folder.mkdirs()
        dir = folder
    }

    /** The same address always gives the same key: a plain path and its file:// form are one film. */
    fun keyFor(path: String): String =
        if (path.startsWith("/")) Uri.fromFile(File(path)).toString() else path

    fun modifiedOf(uri: Uri): Long =
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { File(it).lastModified() } ?: 0L
        } else {
            0L
        }

    private fun fileFor(key: String): File? {
        val folder = dir ?: return null
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8))
        return File(folder, digest.joinToString("") { "%02x".format(it) } + ".idx")
    }

    fun load(key: String, fileLength: Long, modifiedMs: Long): Saved? {
        val file = fileFor(key) ?: return null
        if (!file.isFile) return null
        return try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                if (input.readInt() != MAGIC || input.readInt() != VERSION) return null
                if (input.readUTF() != key) return null
                if (input.readLong() != fileLength || input.readLong() != modifiedMs) {
                    // The file was replaced or edited: the old index no longer fits.
                    file.delete()
                    return null
                }
                val duration = input.readLong()
                val complete = input.readBoolean()
                val resumeAt = input.readLong()
                val count = input.readInt()
                if (count < 0 || count > 5_000_000) return null
                val times = LongArray(count) { input.readLong() }
                val offsets = LongArray(count) { input.readLong() }
                Saved(duration, complete, resumeAt, times, offsets)
            }
        } catch (_: IOException) {
            null
        }
    }

    @Synchronized
    fun save(key: String, fileLength: Long, modifiedMs: Long, live: LiveIndex) {
        val file = fileFor(key) ?: return
        val times = live.snapshotTimes()
        if (times.isEmpty()) return
        val offsets = live.snapshotOffsets()
        val temp = File(file.parentFile, file.name + ".tmp")
        try {
            DataOutputStream(temp.outputStream().buffered()).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(VERSION)
                out.writeUTF(key)
                out.writeLong(fileLength)
                out.writeLong(modifiedMs)
                out.writeLong(live.durationUs)
                out.writeBoolean(live.complete)
                out.writeLong(live.resumeAt)
                out.writeInt(times.size)
                times.forEach { out.writeLong(it) }
                offsets.forEach { out.writeLong(it) }
            }
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (_: IOException) {
            temp.delete()
        }
    }

    /** Removes a film's saved index (called when the film is deleted). */
    @Synchronized
    fun delete(path: String) {
        fileFor(keyFor(path))?.delete()
    }

    /**
     * Drops saved indexes whose film is no longer on the device. Films on a network share cannot
     * be checked cheaply, so those stay until the film is deleted from the app.
     */
    @Synchronized
    fun purgeMissing(): Int {
        val folder = dir ?: return 0
        var removed = 0
        folder.listFiles { f -> f.name.endsWith(".idx") }?.forEach { file ->
            val key = try {
                DataInputStream(file.inputStream().buffered()).use { input ->
                    if (input.readInt() != MAGIC || input.readInt() != VERSION) null else input.readUTF()
                }
            } catch (_: IOException) {
                null
            }
            val gone = key == null || localFileMissing(key)
            if (gone && file.delete()) removed++
        }
        folder.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
        return removed
    }

    private fun localFileMissing(key: String): Boolean {
        val uri = Uri.parse(key)
        if (!uri.scheme.equals("file", ignoreCase = true)) return false
        val path = uri.path ?: return false
        return !File(path).exists()
    }
}
