package com.sole.cinevault.glasses.capture

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal data class LabPlan(val id: String, val steps: List<String>) {
    fun fingerprint(): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(("v1:" + steps.joinToString(",")).toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    companion object {
        val actions = listOf("session.preflight", "player.ready", "player.advance", "video.frames",
            "display.external", "picture.active", "picture.rebuild", "capture.eligible", "checkpoint.manual")
        val quick = LabPlan("local", actions)

        // V1 passive subset. No user-provided code, nested payload, path, free text or external action.
        fun read(stream: InputStream): LabPlan {
            val bytes = ByteArray(8193)
            var n = 0
            while (n < bytes.size) {
                val count = stream.read(bytes, n, bytes.size - n)
                if (count < 0) break
                require(count > 0)
                n += count
            }
            require(n < bytes.size)
            val reader = JsonReader(bytes.decodeToString(0, n, throwOnInvalidSequence = true).reader())
            val fields = mutableSetOf<String>()
            var id = ""
            val steps = mutableListOf<String>()
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                require(fields.add(name))
                when (name) {
                    "schemaVersion" -> require(reader.peek() == JsonToken.NUMBER && reader.nextString() == "1")
                    "planId" -> {
                        require(reader.peek() == JsonToken.STRING)
                        id = reader.nextString()
                        require(id.matches(Regex("[a-zA-Z0-9_-]{1,32}")))
                    }
                    "steps" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            reader.beginObject()
                            require(reader.nextName() == "action" && reader.peek() == JsonToken.STRING)
                            val action = reader.nextString()
                            require(action in actions && action !in steps)
                            steps += action
                            reader.endObject()
                        }
                        reader.endArray()
                    }
                    else -> error("Unsupported field")
                }
            }
            reader.endObject()
            require(reader.peek() == JsonToken.END_DOCUMENT && fields.size == 3 &&
                steps.firstOrNull() == actions.first() && steps.last() == actions.last())
            return LabPlan(id, steps)
        }
    }
}

internal fun ZipOutputStream.labReport(run: String, results: Map<String, String>, verdict: String, commit: String = "unknown",
    plan: LabPlan = LabPlan.quick, offsets: Map<String, Long> = emptyMap()) {
    val rows = results.entries.joinToString("\n") { "${it.key}  ${it.value}" }
    val json = com.google.gson.JsonObject().apply {
        addProperty("schemaVersion", 1)
        addProperty("run", run)
        addProperty("commit", commit)
        addProperty("orderedActionsSha256", plan.fingerprint())
        add("elapsedMs", com.google.gson.JsonObject().apply {
            offsets.forEach { (step, offset) -> addProperty(step, offset) }
        })
        addProperty("human", verdict)
        add("machine", com.google.gson.JsonObject().apply {
            results.forEach { (step, result) -> addProperty(step, result) }
        })
    }
    for ((name, body) in listOf("report.json" to json.toString(), "summary.txt" to
        "CineVault Test Lab · $run\n$rows\nHuman · $verdict\nDecoder output does not prove optical alignment or sync.")) {
        putNextEntry(ZipEntry(name))
        write(body.toByteArray())
        closeEntry()
    }
}
