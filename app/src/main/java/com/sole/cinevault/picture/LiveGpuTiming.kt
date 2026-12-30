package com.sole.cinevault.picture

/**
 * What the picture passes cost the graphics chip while a film really plays, by the driver's own clock. Off unless
 * the Test Lab asks ([start]); then one frame in twelve is timed and nothing ever waits for an answer.
 *
 * Each part is one pass alone. The decoder, the screen and the rest of the app aren't in it, the two parts must not
 * be added up as a frame time, and neither is comparable with the isolated test on a paused film.
 */
internal object LiveGpuTiming {
    enum class Part { REBUILD, PICTURE }
    data class Reading(val typicalMs: Float, val slowMs: Float, val samples: Int)

    private const val KEEP = 240
    private const val ENOUGH = 8
    private val times = Part.entries.associateWith { ArrayDeque<Float>() }

    @Volatile var wanted = false
        private set
    /** False once a driver said that it has no such clock; null until a frame was drawn while measuring. */
    @Volatile var supported: Boolean? = null

    @Synchronized fun start() { times.values.forEach { it.clear() }; supported = null; wanted = true }
    fun stop() { wanted = false }

    @Synchronized fun add(part: Part, ms: Float) {
        if (!wanted || !ms.isFinite() || ms <= 0f || ms > 1_000f) return
        times.getValue(part).run { if (size == KEEP) removeFirst(); addLast(ms) }
    }

    /** Null until enough frames were timed: a few samples aren't a measurement. */
    @Synchronized fun read(part: Part): Reading? = times.getValue(part).takeIf { it.size >= ENOUGH }?.sorted()?.let {
        Reading(it[it.size / 2], it[(it.size * 9 / 10).coerceAtMost(it.size - 1)], it.size) }

    fun report(): Map<String, String> {
        fun n(v: Float) = "%.2f".format(java.util.Locale.US, v)
        val none = if (supported == false) "no graphics clock on this device" else "not measured"
        return Part.entries.flatMap { p ->
            val r = read(p); val k = "live.${p.name.lowercase()}"
            listOf("$k.gpuTypicalMs" to (r?.let { n(it.typicalMs) } ?: none), "$k.gpuSlowMs" to (r?.let { n(it.slowMs) } ?: none), "$k.samples" to "${r?.samples ?: 0}")
        }.toMap()
    }
}
