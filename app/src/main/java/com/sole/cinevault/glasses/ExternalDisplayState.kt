package com.sole.cinevault.glasses

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Canonical external-display discovery.
 *
 * D7 removed the legacy external presentation. D8 begins by making display
 * discovery a clean standalone capability with no Player, PlayerView, or
 * presentation compatibility API attached to it.
 */
data class ExternalDisplayInfo(
    val isConnected: Boolean,
    val displayId: Int?,
    val displayName: String?,
)

@Composable
fun rememberExternalDisplayState(): State<ExternalDisplayInfo> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(currentExternalDisplay(context)) }

    DisposableEffect(context) {
        val manager =
            context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

        // B12-01 Continuity: classify each physical switch from public callbacks only.
        val continuity = com.sole.cinevault.glasses.continuity.DisplayContinuityTracker()
        fun snapshot(id: Int): com.sole.cinevault.glasses.continuity.DisplaySnapshot? {
            val d = manager.getDisplay(id) ?: return null
            if (id == Display.DEFAULT_DISPLAY) return null
            val hash = if (android.os.Build.VERSION.SDK_INT >= 31) {
                val info = d.deviceProductInfo
                com.sole.cinevault.glasses.continuity.productHash(info?.manufacturerPnpId, info?.productId, info?.modelYear ?: -1)
            } else "-"
            val mode = d.mode
            return com.sole.cinevault.glasses.continuity.DisplaySnapshot(id, hash, mode.physicalWidth, mode.physicalHeight, mode.refreshRate)
        }
        fun continuityLine(kind: Any?, s: com.sole.cinevault.glasses.continuity.DisplaySnapshot?, id: Int) {
            if (kind == null) return
            val d = manager.getDisplay(id)
            GlassesTrace.log(context, "continuity $kind id=$id product=${s?.productHash ?: "-"} " +
                "mode=${s?.width ?: 0}x${s?.height ?: 0}@${"%.2f".format(java.util.Locale.ROOT, s?.refreshHz ?: 0f)} " +
                "flags=0x${Integer.toHexString(d?.flags ?: 0)} state=${d?.state ?: -1} presentation=${d != null && (d.flags and Display.FLAG_PRESENTATION) != 0}")
        }

        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                GlassesTrace.log(context, "Android display added id=$displayId")
                snapshot(displayId)?.let { s ->
                    continuityLine(continuity.added(s, android.os.SystemClock.elapsedRealtime()), s, displayId)
                }
                state.value = currentExternalDisplay(context)
            }

            override fun onDisplayRemoved(displayId: Int) {
                GlassesTrace.log(context, "Android display removed id=$displayId")
                continuityLine(continuity.removed(displayId, android.os.SystemClock.elapsedRealtime()), null, displayId)
                state.value = currentExternalDisplay(context)
            }

            private var lastHostMode: String? = null
            private var hostChanges = 0

            override fun onDisplayChanged(displayId: Int) {
                if (displayId == state.value.displayId) {
                    GlassesTrace.log(context, "Android display changed id=$displayId")
                    snapshot(displayId)?.let { s -> continuityLine(continuity.changed(s), s, displayId) }
                }
                // B11-01: the tablet's own screen (mode, size, refresh) was never logged; a
                // mirror mode switching it back and forth would be invisible otherwise.
                if (displayId == Display.DEFAULT_DISPLAY) {
                    hostChanges++
                    val host = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(displayId)
                    val mode = host?.mode
                    val line = if (mode == null) "unknown" else
                        "mode=${mode.modeId} ${mode.physicalWidth}x${mode.physicalHeight}@${"%.2f".format(java.util.Locale.ROOT, mode.refreshRate)}"
                    if (line != lastHostMode) {
                        lastHostMode = line
                        GlassesTrace.log(context, "tablet display changed $line count=$hostChanges")
                    }
                }
                state.value = currentExternalDisplay(context)
            }
        }

        manager.registerDisplayListener(listener, android.os.Handler(android.os.Looper.getMainLooper()))
        state.value = currentExternalDisplay(context)

        onDispose {
            manager.unregisterDisplayListener(listener)
        }
    }

    return state
}

private fun currentExternalDisplay(context: Context): ExternalDisplayInfo {
    val manager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    val display = manager
        .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        .firstOrNull {
            it.displayId != Display.DEFAULT_DISPLAY && it.isValid
        }

    return ExternalDisplayInfo(
        isConnected = display != null,
        displayId = display?.displayId,
        displayName = display?.name,
    )
}
