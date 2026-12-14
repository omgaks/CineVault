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
