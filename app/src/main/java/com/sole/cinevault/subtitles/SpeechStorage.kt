package com.sole.cinevault.subtitles

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal fun recommendTiny(compact: Boolean, availableBytes: Long, process64: Boolean): Boolean =
    compact || availableBytes in 1L..(if (process64) 768L else 1024L) * 1024 * 1024

internal fun hasModelSpace(usable: Long, required: Long): Boolean =
    required > 0 && usable - 16L * 1024 * 1024 >= required

internal fun matchesSpeechFile(file: File, size: Long, hash: String, check: () -> Unit = {}): Boolean {
    if (!file.isFile || file.length() != size) return false
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            check()
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }.equals(hash, true)
}

/** Caller serializes writers. Publish only fully verified siblings via same-filesystem rename. */
internal fun installSpeechFile(
    target: File, input: InputStream, size: Long, hash: String,
    checkActive: () -> Unit, progress: (Long) -> Unit,
) {
    val part = File(target.parentFile, target.name + ".part")
    try {
        val buffer = ByteArray(64 * 1024)
        var written = 0L
        part.outputStream().use { output ->
            while (true) {
                checkActive()
                val read = input.read(buffer)
                if (read < 0) break
                if (read > size - written) throw IOException("Unexpected model size")
                output.write(buffer, 0, read)
                written += read
                progress(written)
            }
            output.fd.sync()
        }
        if (!matchesSpeechFile(part, size, hash, checkActive)) throw IOException("Invalid model data")
        checkActive()
        if (!part.renameTo(target)) throw IOException("Cannot install model")
    } finally {
        part.delete()
    }
}
