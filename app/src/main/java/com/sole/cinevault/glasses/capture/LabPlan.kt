package com.sole.cinevault.glasses.capture

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal data class LabPlan(val id: String, val steps: List<String>,
    val reference: String? = null, val setup: String = "local", val positionMs: Long = 0,
    val timeoutMs: Long = 5000, val minFrames: Int = 1,
) {
    val version get() = when {
        reference != null -> 2
        steps.any { it in checks } -> 3
        else -> 1
    }
    fun json(): String = com.google.gson.JsonObject().apply {
        addProperty("schemaVersion", version)
        addProperty("planId", id)
        reference?.let {
            addProperty("reference", it)
            addProperty("setup", setup)
            addProperty("positionMs", positionMs)
            addProperty("timeoutMs", timeoutMs)
            addProperty("minFrames", minFrames)
        }
        add("steps", com.google.gson.JsonArray().apply {
            steps.forEach { action -> add(com.google.gson.JsonObject().apply { addProperty("action", action) }) }
        })
    }.toString()
    fun fingerprint(): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(copy(id = "anonymous").json().toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    companion object {
        val actions = listOf("session.preflight", "player.ready", "player.advance", "video.frames",
            "display.external", "picture.active", "picture.rebuild", "capture.eligible", "checkpoint.manual")
        val checks = listOf("playback.cycle", "audio.route", "subtitle.tracks", "picture.compare")
        val quick = LabPlan("local", actions)
        val presets = linkedMapOf(
            "Playback & Glasses" to listOf("player.advance", "video.frames", "display.external"),
            "Picture Quality" to listOf("video.frames", "picture.active", "picture.compare", "picture.rebuild"),
            "Audio Studio" to listOf("player.advance", "audio.route"),
            "Subtitle Studio" to listOf("player.advance", "subtitle.tracks"),
            "Capture Studio" to listOf("video.frames", "capture.eligible"),
            "Complete System" to (actions.drop(2).dropLast(1) + checks.filterNot { it == "playback.cycle" }),
        ).entries.mapIndexed { index, entry ->
            entry.key to LabPlan("preset-$index", listOf("session.preflight", "player.ready") + entry.value + "checkpoint.manual")
        }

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
            var version = ""
            var reference = ""
            var setup = ""
            var position = -1L
            var timeout = -1L
            var frames = -1L
            fun numeric(): Long {
                require(reader.peek() == JsonToken.NUMBER)
                return reader.nextString().toLong()
            }
            var id = ""
            val steps = mutableListOf<String>()
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                require(fields.add(name))
                when (name) {
                    "schemaVersion" -> version = numeric().toString()
                    "reference" -> reference = reader.nextString()
                    "setup" -> setup = reader.nextString()
                    "positionMs" -> position = numeric()
                    "timeoutMs" -> timeout = numeric()
                    "minFrames" -> frames = numeric()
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
                            require(action in (actions + checks + "stereo.format") && action !in steps)
                            steps += action
                            reader.endObject()
                        }
                        reader.endArray()
                    }
                    else -> error("Unsupported field")
                }
            }
            reader.endObject()
            require(reader.peek() == JsonToken.END_DOCUMENT &&
                steps.firstOrNull() == actions.first() && steps.last() == actions.last())
            require(id.isNotEmpty())
            if (version == "3") {
                require(fields.size == 3 && steps == presets.firstOrNull { it.second.steps == steps }?.second?.steps)
                return LabPlan(id, steps)
            }
            if (version == "1") {
                require(fields.size == 3 && steps.all { it in actions || it == "stereo.format" })
                return LabPlan(id, steps)
            }
            require("stereo.format" !in steps)
            require(version == "2" && fields.size == 8 && reference.matches(Regex("R(0[1-9]|1[0-4])")))
            require(setup in setOf("local", "external2d", "external3d"))
            require(position in 0..43_200_000L && timeout in 1500..10000L && frames in 1L..120L)
            return LabPlan(id, steps, reference, setup, position, timeout, frames.toInt())
        }
    }
}

internal fun ZipOutputStream.labReport(run: String, results: Map<String, String>, verdict: String, commit: String = "unknown",
    plan: LabPlan = LabPlan.quick, offsets: Map<String, Long> = emptyMap(), trace: List<LabSample> = emptyList(),
    build: String = "unknown", startedAt: Long = 0, restoration: String = "not observed", recorded: Boolean = false,
    picture: Map<String, Map<String, String>> = emptyMap(), packed: Boolean = false) {
    val overall = when {
        verdict == "FAIL" || results.values.any { it.startsWith("FAIL") } -> "FAIL"
        results.values.any { it.startsWith("CANCELLED") } -> "CANCELLED"
        results.values.any { it.startsWith("BLOCKED") } -> "BLOCKED"
        plan.steps.dropLast(1).any { results[it]?.startsWith("PASS") != true } -> "INCOMPLETE"
        verdict != "PASS" -> "MANUAL_PENDING"
        else -> "PASS_LISTED_STEPS"
    }
    val manifest = com.google.gson.JsonObject().apply {
        addProperty("build", build)
        addProperty("commit", commit)
        addProperty("run", run)
        addProperty("startedUtcMs", startedAt)
        addProperty("planVersion", plan.version)
        addProperty("result", overall)
        addProperty("positionRestoration", restoration)
        addProperty("source", "player observations")
        addProperty("recorded", recorded)
        addProperty("missing", buildList {
            if (picture["comparison"]?.get("valid") != "true") add("immutable frame comparison")
            if (!packed) add("packed/eye stills")
            if (!recorded) add("recording")
            add("optical measurements")
        }.joinToString(", "))
    }
    val rows = results.entries.joinToString("\n") { "${it.key}  ${it.value}" }
    val json = com.google.gson.JsonObject().apply {
        addProperty("schemaVersion", 2)
        addProperty("run", run)
        addProperty("commit", commit)
        addProperty("orderedActionsSha256", plan.fingerprint())
        add("elapsedMs", com.google.gson.JsonObject().apply {
            offsets.forEach { (step, offset) -> addProperty(step, offset) }
        })
        addProperty("overall", overall)
        addProperty("human", verdict)
        // Trusted controller snapshots only. No imported fields, user strings or file paths.
        add("picture", com.google.gson.JsonObject().apply {
            picture.forEach { (phase, values) ->
                add(phase, com.google.gson.JsonObject().apply {
                    values.forEach { (key, value) -> addProperty(key, value) }
                })
            }
        })
        add("machine", com.google.gson.JsonObject().apply {
            results.forEach { (step, result) -> addProperty(step, result) }
        })
    }
    val samples = trace.take(240).joinToString("\n", prefix = LabSample.header + "\n") { it.row() }
    for ((name, body) in listOf("plan.cvtest" to plan.copy(id = "anonymous").json(),
        "telemetry.tsv" to samples, "steps.tsv" to offsets.entries.joinToString("\n") { "${it.value}\t${it.key}" }, "report.json" to json.toString(), "summary.txt" to
        "CineVault Test Lab · $run · $overall\n$rows\nHuman · $verdict\nDecoder output does not prove optical alignment or sync.",
        "manifest.json" to manifest.toString())) {
        putNextEntry(ZipEntry(name))
        write(body.toByteArray())
        closeEntry()
    }
}

/** Local summary only. Never persist filenames, diagnostic text or imported labels. */
internal fun labHistory(previous: String, timeMs: Long, fingerprint: String,
    width: Int, height: Int, results: Collection<String>): String {
    require(fingerprint.matches(Regex("[a-f0-9]{64}")))
    val passed = results.count { it.substringBefore(" ") == "PASS" }
    val row = "$timeMs · ${width}×$height · $passed/${results.size} PASS · ${fingerprint.take(12)}"
    return (listOf(row) + previous.lineSequence().filter { it.isNotEmpty() }.take(9)).joinToString("\n")
}

/** Allowlisted numerical fields only. Decoder totals belong to the indicated generation. */
internal data class LabSample(
    val elapsed: Long, val position: Long, val state: Int, val playing: Boolean,
    val decoder: Int, val rendered: Int?, val dropped: Int?, val thermal: Int?,
    val width: Int, val height: Int, val picture: Boolean?, val requested: Boolean?,
    val effective: Boolean?, val generation: Int?, val reconstructed: Long?, val ptsUs: Long?,
    val gpuMs: Float?,
    val tier: String? = null, val benchmark: String? = null, val temporary: Boolean? = null,
    val selected: String? = null, val fallback: String? = null,
) {
    fun row() = listOf(elapsed, position, state, playing, decoder, rendered, dropped, thermal, width,
        height, picture, requested, effective, generation, reconstructed, ptsUs, gpuMs, tier, benchmark, temporary, selected, fallback).joinToString("\t") { it?.toString() ?: "" }
    companion object {
        const val header = "elapsedMs\tpositionMs\tstate\tplaying\tdecoderEpoch\trendered\tdropped\tthermalStatus\twidth\theight\tpictureControllerActive\trebuildRequested\trebuildEffective\trebuildEpoch\treconstructed\tlastRebuiltPtsUs\tgpuProbeMs\teffectiveTier\tbenchmarkTier\ttemporary\trequestedTier\trebuildReason"
    }
}

internal val labObservations = linkedMapOf(
    "alignment" to "Eye alignment and natural depth",
    "comfort" to "Comfort · no double image or flicker",
    "motion" to "Stable motion",
    "sync" to "Audible sound in sync",
    "subtitles" to "Subtitles readable above controls",
)

internal fun humanVerdict(observations: Map<String, String>): String {
    val values = labObservations.keys.map { observations[it] }
    return when {
        "FAIL" in values -> "FAIL"
        values.any { it !in setOf("PASS", "SKIP") } -> "PENDING"
        "SKIP" in values -> "SKIP"
        else -> "PASS"
    }
}
