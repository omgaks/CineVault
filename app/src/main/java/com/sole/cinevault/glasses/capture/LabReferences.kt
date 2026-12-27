package com.sole.cinevault.glasses.capture

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** A hint for an already authorized film, never a path to open or a grant. */
internal object LabReferences {
    private fun digest(name: String, size: Long, modified: Long): String =
        MessageDigest.getInstance("SHA-256").digest("$size:$modified:$name".toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 255) }

    fun matches(file: File, keys: Set<String>) =
        digest(file.name, file.length(), file.lastModified()) in keys

    fun read(input: InputStream): Set<String> {
        val bytes = ByteArray(256 * 1024)
        var n = 0
        while (n < bytes.size) {
            val count = input.read(bytes, n, bytes.size - n)
            if (count < 0) break
            require(count > 0)
            n += count
        }
        require(n < bytes.size)
        val r = JsonReader(bytes.decodeToString(0, n, throwOnInvalidSequence = true).reader())
        val fields = mutableSetOf<String>()
        val keys = mutableSetOf<String>()
        r.beginObject()
        while (r.hasNext()) {
            val name = r.nextName()
            require(fields.add(name))
            when (name) {
                "schema" -> require(r.nextString() == "cv-reference-register-v1")
                "records" -> {
                    r.beginArray()
                    while (r.hasNext()) {
                        require(keys.size < 128)
                        var basename = ""
                        var size = -1L
                        var modified = -1L
                        val seen = mutableSetOf<String>()
                        r.beginObject()
                        while (r.hasNext()) {
                            val field = r.nextName()
                            require(seen.add(field))
                            when (field) {
                                "file_basename" -> basename = r.nextString()
                                "size_bytes" -> size = r.nextLong()
                                "modified_at_ms" -> modified = r.nextLong()
                                else -> r.skipValue()
                            }
                        }
                        r.endObject()
                        require(basename.isNotBlank() && basename.length <= 512 && '/' !in basename &&
                            '\\' !in basename && size > 0 && modified > 0)
                        require(keys.add(digest(basename, size, modified)))
                    }
                    r.endArray()
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        require(r.peek() == JsonToken.END_DOCUMENT && "schema" in fields && keys.isNotEmpty())
        return keys
    }
}
