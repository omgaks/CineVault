package com.sole.cinevault.glasses.display

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.sole.cinevault.glasses.ExternalDisplayInfo

/**
 * Live owner for the shared external CineVault renderer.
 *
 * This activates the existing unified renderer/lifecycle stack. It creates no
 * second player, subtitle tree, FFmpeg path, studio, navigation stack, or
 * glasses-specific feature UI.
 */
@Composable
internal fun rememberSharedCineVaultExternalRuntime(
    session: com.sole.cinevault.glasses.AppGlassesSession,
    activity: Activity?,
    externalDisplay: ExternalDisplayInfo,
    enabled: Boolean,
): SharedCineVaultExternalRuntimeState {
    if (activity == null) {
        return SharedCineVaultExternalRuntimeState(
            active = false,
            displayId = null,
        )
    }

    val renderer = remember(activity, session) {
        CineVaultExternalComposeRenderer(activity, session)
    }
    val runtime = remember(renderer) {
        UnifiedGlassesDisplayRuntime(renderer)
    }

    // RayNeo-style session: a glasses window that is already showing stays while CineVault is
    // only in the background (minimised, a system folder picker, screen lock), so the paused
    // film and the glasses copy's screen, navigation and pending picker results survive. A new
    // window still opens only in the foreground; finishing the app releases it.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val appInForeground = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val showing = externalDisplay.displayId?.let(renderer::isAttachedTo) == true
    val kept = keepsGlassesSession(appInForeground, showing, activity.isFinishing)

    val modeState =
        externalDisplay.toGlassesDisplayModeState(
            enabled = enabled && kept,
        )

    // Window operations belong to committed compositions. A failed or lost
    // Presentation must never leave the host surface hidden.
    val lost = renderer.lostWindow
    val initialLossCount = remember(runtime, modeState) { lost }
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    androidx.compose.runtime.LaunchedEffect(runtime, modeState, lost, resumed) {
        if (modeState.active && lost != initialLossCount) {
            runtime.release()
            // At most one repair for an unsolicited dismissal on an unchanged display.
            if (lost - initialLossCount > 1) return@LaunchedEffect
            kotlinx.coroutines.delay(250)
        }
        val change = runtime.apply(modeState)
        com.sole.cinevault.glasses.GlassesTrace.log(activity,
            "route=${change.action} display=${modeState.externalDisplayId} connected=${modeState.externalDisplayConnected} foreground=$appInForeground kept=$kept enabled=$enabled lost=$lost")
        val id = runtime.snapshot.externalDisplayId
        if (id != null && !renderer.isAttachedTo(id)) {
            runtime.release()
            if (resumed && modeState.active) {
                kotlinx.coroutines.delay(350)
                runtime.apply(modeState)
                if (!renderer.isAttachedTo(id)) runtime.release()
            }
        }
    }

    DisposableEffect(runtime) {
        onDispose {
            runtime.release()
        }
    }

    return confirmedExternalSession(modeState, renderer::isAttachedTo)
}

/**
 * Whether the glasses window may exist right now. Only the foreground opens one; a window that
 * is already showing is kept while CineVault is merely in the background. Finishing releases it.
 */
internal fun keepsGlassesSession(foreground: Boolean, showing: Boolean, finishing: Boolean): Boolean =
    !finishing && (foreground || showing)

internal fun confirmedExternalSession(
    requested: GlassesDisplayModeState,
    isShowing: (Int) -> Boolean,
): SharedCineVaultExternalRuntimeState {
    val id = requested.externalDisplayId?.takeIf { requested.active && isShowing(it) }
    return SharedCineVaultExternalRuntimeState(active = id != null, displayId = id)
}

data class SharedCineVaultExternalRuntimeState(
    val active: Boolean,
    val displayId: Int?,
)
