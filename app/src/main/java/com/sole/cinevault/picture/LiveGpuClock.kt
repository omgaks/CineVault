package com.sole.cinevault.picture

import android.opengl.GLES20
import android.opengl.GLES30

/**
 * Times one pass with EXT_disjoint_timer_query on the film's own graphics thread, for [LiveGpuTiming]. While nobody
 * measures it makes no graphics call at all. Answers are fetched frames later, when the driver has them ready.
 */
internal class LiveGpuClock(private val part: LiveGpuTiming.Part) {
    private var ids: IntArray? = null
    private var refused = false
    private val begun = IntArray(QUERIES) { FREE }
    private var open = -1
    private var frame = 0
    private val value = IntArray(1)

    fun begin() {
        if (!LiveGpuTiming.wanted || refused) return
        val q = ids ?: create() ?: return
        collect(q)
        if (frame++ % EVERY != 0) return
        open = begun.indexOf(FREE)
        if (open >= 0) GLES30.glBeginQuery(ELAPSED, q[open])
    }

    fun end() {
        if (open < 0) return
        GLES30.glEndQuery(ELAPSED)
        begun[open] = disturbances
        open = -1
    }

    fun release() {
        ids?.let { GLES30.glDeleteQueries(it.size, it, 0) }
        ids = null
        begun.fill(FREE)
    }

    private fun create(): IntArray? {
        val fits = GLES20.glGetString(GLES20.GL_VERSION).orEmpty().startsWith("OpenGL ES 3") &&
            "GL_EXT_disjoint_timer_query" in GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()
        val made = if (fits) IntArray(QUERIES).also { GLES30.glGenQueries(QUERIES, it, 0) }.takeIf { it.none { id -> id == 0 } } else null
        refused = made == null
        LiveGpuTiming.supported = made != null
        ids = made
        return made
    }

    private fun collect(q: IntArray) {
        // The chip changed its speed or was taken away: every time still open is worthless, in both passes.
        GLES20.glGetIntegerv(DISJOINT, value, 0)
        if (value[0] != 0) disturbances++
        for (i in begun.indices) if (begun[i] != FREE) {
            GLES30.glGetQueryObjectuiv(q[i], GLES30.GL_QUERY_RESULT_AVAILABLE, value, 0)
            if (value[0] == 0) continue
            GLES30.glGetQueryObjectuiv(q[i], GLES30.GL_QUERY_RESULT, value, 0)
            if (begun[i] == disturbances) LiveGpuTiming.add(part, (value[0].toLong() and 0xffffffffL) / 1_000_000f)
            begun[i] = FREE
        }
    }

    private companion object {
        const val ELAPSED = 0x88BF
        const val DISJOINT = 0x8FBB
        const val QUERIES = 4
        const val EVERY = 12
        const val FREE = -1
        /** Both passes run on the film's one graphics thread, so a plain count is enough. */
        var disturbances = 0
    }
}
