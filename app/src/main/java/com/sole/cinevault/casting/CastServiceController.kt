package com.sole.cinevault.casting

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat

/** One controller per Cast session owner, not per transient player window. */
class CastServiceController(context: Context) : AutoCloseable {
    private companion object {
        // All access is confined to the main thread.
        var activeController: CastServiceController? = null
    }
    private val app = context.applicationContext
    private var connection: ServiceConnection? = null
    private var runtime: CastStreamingRuntime? = null
    private fun mainThread() = check(Looper.myLooper() == Looper.getMainLooper())
    private fun intent() = Intent(app, CastStreamingService::class.java)

    /** Call from visible UI. Callback reports binding, not receiver playback. */
    fun connect(onReady: (CastStreamingRuntime) -> Unit, onFailure: () -> Unit) {
        mainThread()
        check(connection == null)
        if (activeController != null) {
            onFailure()
            return
        }
        activeController = this
        val candidate = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (connection !== this) return
                val ready = runCatching {
                    (service as CastStreamingService.LocalBinder).streamingRuntime()
                }.getOrNull()
                if (ready == null) {
                    close()
                    onFailure()
                    return
                }
                runtime = ready
                onReady(ready)
            }
            override fun onServiceDisconnected(name: ComponentName) = failed()
            override fun onBindingDied(name: ComponentName) = failed()
            override fun onNullBinding(name: ComponentName) = failed()
            private fun failed() {
                if (connection !== this) return
                close()
                onFailure()
            }
        }
        try {
            ContextCompat.startForegroundService(app, intent().setAction(CastStreamingService.ACTION_START))
            if (!app.bindService(intent(), candidate, Context.BIND_AUTO_CREATE)) {
                close()
                onFailure()
                return
            }
            connection = candidate
        } catch (_: Exception) {
            close()
            onFailure()
        }
    }

    override fun close() {
        mainThread()
        if (activeController !== this) return
        val previous = connection
        connection = null
        try {
            runtime?.close()
        } finally {
            runtime = null
            if (previous != null) runCatching { app.unbindService(previous) }
            runCatching { app.stopService(intent()) }
            activeController = null
        }
    }
}
