package com.sole.cinevault.glasses.capture

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Independent of the panel lifetime. Only complete archives become shareable. */
internal object CaptureArchives {
    private val pending = mutableSetOf<File>()
    @Synchronized fun claim(output: File) = pending.add(output)
    @Synchronized fun done(output: File) { pending.remove(output) }

    fun pack(output: File, movie: File, trace: File) {
        // Completed captures and sidecars are immutable.
        if (output.isFile) return
        val temp = File.createTempFile("pack-", ".tmp", output.parentFile)
        try {
            ZipOutputStream(temp.outputStream().buffered()).use { out ->
                for (part in listOf(movie, trace)) {
                    out.putNextEntry(ZipEntry(part.name))
                    part.inputStream().use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
            if (!temp.renameTo(output)) throw IOException("Archive commit failed")
        } finally {
            temp.delete()
        }
    }
}

internal class EncoderLifetime {
    private var initialized = false
    private var closed = false
    fun initialized() {
        check(!closed)
        initialized = true
    }
    fun close(stop: () -> Unit, egl: () -> Unit, release: () -> Unit) {
        if (closed) return
        closed = true
        try {
            stop()
        } finally {
            try {
                if (initialized) egl()
            } finally {
                release()
            }
        }
    }
}

internal fun captureBase(input: String): String? = input.trim().takeIf {
    it.length in 1..64 && it.all { c -> c.isLetterOrDigit() || c in " _-()" }
}

/** Caller holds the original archive claim. Never overwrite a sibling or its trace. */
internal fun renameCapture(file: File, input: String): File {
    val base = captureBase(input) ?: throw IOException("Use 1–64 letters, numbers, spaces, _ or -")
    val dir = file.parentFile ?: throw IOException("Missing library")
    val destination = File(dir, "$base.${file.extension}")
    val archive = File(dir, "$base.zip")
    if (!CaptureArchives.claim(archive)) throw IOException("Name in use")
    try {
        if (listOf("png","mp4","txt","zip","part").any { File(dir,"$base.$it").exists() })
            throw IOException("Name in use")
        val trace = File(dir, "${file.nameWithoutExtension}.txt")
        val stale = File(dir, "${file.nameWithoutExtension}.zip")
        if (stale.exists() && !stale.delete()) throw IOException("Archive in use")
        if (!file.renameTo(destination)) throw IOException("Unable to rename")
        if (trace.exists() && !trace.renameTo(File(dir,"$base.txt"))) {
            if (!destination.renameTo(file)) throw IOException("Trace retained under original name")
            throw IOException("Unable to rename trace")
        }
        return destination
    } finally { CaptureArchives.done(archive) }
}

/** Never attach a cached diagnostic trace to a different movie with the same name. */
@Synchronized
internal fun migrateGallery(old: File, dir: File) {
    if (old.name != dir.name || !old.isDirectory || (!dir.mkdirs() && !dir.isDirectory)) return
    val types = setOf("png", "mp4", "txt")
    old.listFiles()?.filter { it.isFile && it.extension in types }
        ?.groupBy { it.nameWithoutExtension }?.forEach { (base, items) ->
            if (captureBase(base) == null) return@forEach
            val archive = File(dir, "$base.zip")
            if (!CaptureArchives.claim(archive)) return@forEach
            try {
                if (archive.exists() || types.any { File(dir, "$base.$it").exists() }) return@forEach
                val moved = mutableListOf<File>()
                for (item in items) {
                    if (!item.renameTo(File(dir, item.name))) {
                        moved.forEach { File(dir, it.name).renameTo(it) }
                        break
                    }
                    moved.add(item)
                }
            } finally {
                CaptureArchives.done(archive)
            }
        }
}

/** Stream the digest during the existing copy. Renaming a capture must not publish it twice. */
internal fun copyForGallery(file: File, out: java.io.OutputStream): Pair<Long, String> {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val bytes = java.security.DigestInputStream(file.inputStream(), digest).use { it.copyTo(out) }
    return bytes to digest.digest().joinToString("") { "%02x".format(it) }
}
