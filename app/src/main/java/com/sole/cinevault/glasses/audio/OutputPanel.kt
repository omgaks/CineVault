package com.sole.cinevault.glasses.audio

import android.content.Intent
import android.media.AudioManager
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
import kotlinx.coroutines.delay

@Composable
internal fun AudioOutputButton() {
    val session = LocalAppGlassesSession.current ?: return
    OutlinedButton(onClick = { session.audioOpen = true }, modifier = Modifier.heightIn(min = 56.dp)) {
        Icon(Icons.Outlined.VolumeUp, null, tint = Color.White)
        Text(" Audio Output", color = Color.White)
    }
}

@Composable
internal fun OutputPanel(controller: CineAudioRouteController?, close: () -> Unit) {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    val receiver = controller?.receiver
    val system by produceState<String?>(null, receiver, context) {
        if (receiver == null && Build.VERSION.SDK_INT >= 30) {
            try {
                val router = android.media.MediaRouter2.getInstance(context)
                while (true) {
                    value = router.systemController.selectedRoutes.joinToString { it.name.toString() }.ifBlank { null }
                    delay(1500)
                }
            } catch (_: SecurityException) { value = null }
        }
    }
    var unavailable by remember { mutableStateOf(false) }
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
                        Text("Android system route · " + (system ?: "Not reported"))
                        Text("The system route may differ from the player. Media3 preferences are requests, not confirmation.")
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
                            Text("Audio sync · ${controller.syncMs} ms")
                            Row {
                                for (delta in listOf(-50, 0, 50)) TextButton(onClick = {
                                    if (controller.receiver == null) controller.adjust(if (delta == 0) 0 else
                                        (controller.syncMs + delta).coerceIn(-2000, 2000))
                                }) { Text(if (delta == 0) "Reset" else "$delta ms", color = Color.White) }
                            }
                            Text("Audio FX depend on the active decoder and output. Passthrough may bypass processing.")
                        } else Text("Start local playback to request a specific device.")
                        if (audio != null && !audio.isVolumeFixed) Row {
                            for (step in listOf(AudioManager.ADJUST_LOWER, AudioManager.ADJUST_RAISE)) {
                                TextButton(onClick = {
                                    if (controller?.receiver == null) try {
                                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, step, AudioManager.FLAG_SHOW_UI)
                                    } catch (_: SecurityException) { unavailable = true }
                                }) { Text(if (step < 0) "Volume −" else "Volume +", color = Color.White) }
                            }
                        }
                        TextButton(onClick = {
                            try { context.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) }
                            catch (_: android.content.ActivityNotFoundException) { unavailable = true }
                            catch (_: SecurityException) { unavailable = true }
                        }) { Text("Android sound settings", color = Color.White) }
                        if (unavailable) Text("System control unavailable")
                    }
                }
            }
        })
}
