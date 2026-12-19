package com.sole.cinevault.casting

import android.content.Context
import android.os.Looper
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Main-thread scoped observer. Does not take ownership of local playback. */
class CastSessionRuntime {
    enum class Phase { UNAVAILABLE, DISCONNECTED, CONNECTING, CONNECTED, SUSPENDED, DISCONNECTING, FAILED }
    data class State(val phase: Phase, val deviceName: String? = null, val errorCode: Int? = null)
    private val mutableState = MutableStateFlow(State(Phase.UNAVAILABLE))
    val state = mutableState.asStateFlow()
    private var manager: SessionManager? = null

    private fun publish(phase: Phase, session: CastSession? = null, error: Int? = null) {
        mutableState.value = State(phase, session?.castDevice?.friendlyName, error)
    }

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) = publish(Phase.CONNECTING, session)
        override fun onSessionStarted(session: CastSession, sessionId: String) = publish(Phase.CONNECTED, session)
        override fun onSessionStartFailed(session: CastSession, error: Int) = publish(Phase.FAILED, error = error)
        override fun onSessionEnding(session: CastSession) = publish(Phase.DISCONNECTING, session)
        override fun onSessionEnded(session: CastSession, error: Int) =
            publish(if (error == 0) Phase.DISCONNECTED else Phase.FAILED, error = error.takeIf { it != 0 })
        override fun onSessionResuming(session: CastSession, sessionId: String) = publish(Phase.CONNECTING, session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = publish(Phase.CONNECTED, session)
        override fun onSessionResumeFailed(session: CastSession, error: Int) = publish(Phase.FAILED, error = error)
        override fun onSessionSuspended(session: CastSession, reason: Int) = publish(Phase.SUSPENDED, session, reason)
    }

    @Suppress("DEPRECATION")
    fun start(context: Context) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (manager != null || !com.sole.cinevault.DeviceCapabilities.googleServices(context)) return
        try {
            val candidate = CastContext.getSharedInstance(context.applicationContext).sessionManager
            candidate.addSessionManagerListener(listener, CastSession::class.java)
            manager = candidate
            val session = candidate.currentCastSession
            publish(when {
                session?.isConnected == true -> Phase.CONNECTED
                session?.isConnecting == true -> Phase.CONNECTING
                else -> Phase.DISCONNECTED
            }, session)
        } catch (_: Exception) {
            stop()
        } catch (_: LinkageError) {
            stop()
        }
    }

    /** Snapshot the actual connected receiver, never infer it from the device label. */
    fun connectedSession(): CastSession? {
        check(Looper.myLooper() == Looper.getMainLooper())
        return manager?.currentCastSession?.takeIf { it.isConnected }
    }

    fun stop() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val previous = manager
        manager = null
        try {
            previous?.removeSessionManagerListener(listener, CastSession::class.java)
        } finally {
            publish(Phase.UNAVAILABLE)
        }
    }
}
