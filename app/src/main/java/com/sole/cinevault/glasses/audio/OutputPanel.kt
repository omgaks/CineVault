package com.sole.cinevault.glasses.audio

import android.media.MediaRouter2
import android.media.MediaRoute2Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sole.cinevault.glasses.LocalAppGlassesSession


@Composable
internal fun AudioOutputButton() {
    val session = LocalAppGlassesSession.current ?: return
    OutlinedButton(onClick = { session.openOutput() }, modifier = Modifier.heightIn(min = 56.dp)) {
        Icon(Icons.Outlined.VolumeUp, null, tint = Color.White)
        Text(" Audio Output", color = Color.White)
    }
}

@Composable
internal fun OutputPanel(controller: CineAudioRouteController?, close: () -> Unit) {
    val receiver = controller?.receiver
    val system = reportedOutput(receiver)
    AlertDialog(onDismissRequest = close, containerColor = Color(0xff161619),
        title = { Text("Audio Output", color = Color.White) },
        confirmButton = { TextButton(onClick = close) { Text("Done", color = Color.White) } },
        text = {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (receiver != null) {
                        Text(receiver)
                        Text("Receiver audio follows video. Use CONNECT for supported controls. Local effects and delay do not apply.")
                    } else {
                        Text("Android system route · " + system.name)
                        Text("Player preferences can differ from the system route.")
                        if (controller != null) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text("Automatic", Modifier.weight(1f))
                                RadioButton(controller.manual == null, onClick = { controller.choose(null) })
                            }
                            controller.outputs.forEach { device ->
                                val chosen = controller.manual == device
                                OutlinedButton(onClick = { controller.choose(device) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = if (chosen) Color.DarkGray else Color.Transparent)) {
                                    Text((if (chosen) "Requested · " else "") + device.kind.name + " · " +
                                        device.name.ifBlank { "Connected device" }, color = Color.White)
                                }
                            }
                            if (controller.feedback.isNotBlank()) Text(controller.feedback)
                        } else Text("Start local playback to choose a device.")
                    }
                }
            }
        })
}

internal data class OutputLabel(val name: String, val icon: ImageVector)

// A preference can be rejected by the device. Never present it as an observed route.
@Composable
internal fun reportedOutput(receiver: String?): OutputLabel {
    if (receiver != null) return OutputLabel(receiver, Icons.Rounded.CastConnected)
    val fallback = OutputLabel("Audio Output", Icons.Rounded.VolumeUp)
    if (Build.VERSION.SDK_INT < 30) return fallback
    val context = LocalContext.current.applicationContext
    var observed by remember(context) { mutableStateOf(fallback) }
    DisposableEffect(context) {
        var active = true
        val router = try { MediaRouter2.getInstance(context) } catch (_: SecurityException) { null }
        fun update() {
            if (!active) return
            val route = try { router?.systemController?.selectedRoutes?.firstOrNull() }
                catch (_: SecurityException) { null }
            observed = if (route == null) fallback else OutputLabel(
                route.name.toString().ifBlank { fallback.name },
                when (route.type) {
                    MediaRoute2Info.TYPE_BLUETOOTH_A2DP -> Icons.Rounded.BluetoothAudio
                    MediaRoute2Info.TYPE_USB_DEVICE, MediaRoute2Info.TYPE_USB_HEADSET -> Icons.Rounded.Usb
                    MediaRoute2Info.TYPE_WIRED_HEADSET, MediaRoute2Info.TYPE_WIRED_HEADPHONES -> Icons.Rounded.Headphones
                    MediaRoute2Info.TYPE_HDMI -> Icons.Rounded.Tv
                    MediaRoute2Info.TYPE_BUILTIN_SPEAKER -> Icons.Rounded.Speaker
                    else -> if (Build.VERSION.SDK_INT >= 31 && route.type == MediaRoute2Info.TYPE_BLE_HEADSET)
                        Icons.Rounded.BluetoothAudio else Icons.Rounded.VolumeUp
                }
            )
        }
        val callback = object : MediaRouter2.ControllerCallback() {
            override fun onControllerUpdated(controller: MediaRouter2.RoutingController) = update()
        }
        val registered = try {
            router?.registerControllerCallback(context.mainExecutor, callback)
            router != null
        } catch (_: SecurityException) { false }
        update()
        onDispose {
            active = false
            if (registered) router?.unregisterControllerCallback(callback)
        }
    }
    return observed
}
