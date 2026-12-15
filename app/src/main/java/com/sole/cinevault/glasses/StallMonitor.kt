package com.sole.cinevault.glasses

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*

internal class StallWindow {
    private var reported = false
    fun sample(pendingMs: Long): Boolean {
        if (pendingMs < 2000 || reported) return false
        reported = true
        return true
    }
}

/** One pending main queue probe at most. A delayed callback is evidence of a
 * stall, not proof that the OS declared an ANR. Never collect arguments or paths. */
internal fun monitorForeground(): Job = CoroutineScope(Dispatchers.Default).launch {
    val main = Looper.getMainLooper()
    val handler = Handler(main)
    while (isActive) {
        delay(1000)
        val responded = AtomicBoolean()
        val started = SystemClock.uptimeMillis()
        val window = StallWindow()
        val probe = Runnable { responded.set(true) }
        if (!handler.post(probe)) break
        try {
            while (!responded.get()) {
                delay(500)
                val elapsed = SystemClock.uptimeMillis() - started
                if (!responded.get() && window.sample(elapsed)) {
                    val frames = main.thread.stackTrace.take(5).joinToString(" ") {
                        "${it.className}.${it.methodName}:${it.lineNumber}"
                    }
                    GlassesTrace.event("main queue stalledMs=$elapsed $frames")
                    while (!responded.get()) delay(500)
                    GlassesTrace.event("main queue recoveredMs=${SystemClock.uptimeMillis() - started}")
                }
            }
        } finally {
            handler.removeCallbacks(probe)
        }
    }
}
