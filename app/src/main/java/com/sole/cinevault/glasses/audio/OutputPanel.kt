package com.sole.cinevault.glasses.audio

import com.sole.cinevault.LumenSky
import com.sole.cinevault.LumenShape
import com.sole.cinevault.lumenFrame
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
    LaunchedEffect(Unit) { com.sole.cinevault.glasses.GlassesTrace.event("audio selector shown local=${receiver == null}") }
    com.sole.cinevault.glasses.display.ProjectedDialog(onDismissRequest = close) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.widthIn(max = 290.dp).heightIn(max = 440.dp).lumenFrame(LumenSky)
                .verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Icon(Icons.Outlined.VolumeUp, null, tint = LumenSky)
                    Text("Audio Output", Modifier.weight(1f).padding(start = 6.dp), color = LumenSky)
                    TextButton(onClick = close) { Text("Done", color = Color.White) }
                }
                OutputChoices(controller)
            }
        }
    }
}

/** The devices sound can play through, in the player's Audio window and on the tablet pad alike. */
@Composable
internal fun OutputChoices(controller: CineAudioRouteController?, onInteraction: () -> Unit = {}) {
    val receiver = controller?.receiver
    val system = reportedOutput(receiver)
    val body = com.sole.cinevault.LumenType.body
    if (receiver != null) {
        Text(receiver, color = Color.White, fontSize = body)
        Text("Sound plays on the receiver with the film. Use Connect to control it; local effects and delay don't apply there.",
            color = Color.LightGray, fontSize = body)
        return
    }
    if (controller == null) {
        Text("Playing on ${system.name}. Start a film on this device to choose another.", color = Color.LightGray, fontSize = body)
        return
    }
    val asked = controller.requested?.let { outputDisplayName(it.name, it.kind.outputType(), "Connected device") }
    val routed = RoutedOutput.device?.let { outputDisplayName(it.productName?.toString().orEmpty(), actualOutputType(it.type), "Connected device") }
    // Never compared by name: the same device can carry two names.
    val same = RoutedOutput.device?.id == controller.requested?.id
    Text(routeStatus(if (same) routed else asked, routed), color = Color.LightGray, fontSize = body)
    com.sole.cinevault.LumenOptionRow("Automatic", controller.manual == null, LumenSky, "Best device") {
        onInteraction(); controller.choose(null)
    }
    controller.outputs.forEach { device ->
        val chosen = controller.manual == device
        val type = device.kind.outputType()
        com.sole.cinevault.LumenOptionRow(
            outputDisplayName(device.name, type, "Connected device"), chosen, LumenSky,
            when { device.id == RoutedOutput.device?.id -> "Playing"; chosen -> "Asked for"; else -> outputTypeWord(type) },
        ) { onInteraction(); controller.choose(device) }
    }
    if (controller.feedback.isNotBlank()) Text(controller.feedback, color = Color.LightGray, fontSize = body)
}

/** A kind of device in plain words, never the internal name. */
internal fun outputTypeWord(type: OutputType): String? = when (type) {
    OutputType.BLUETOOTH -> "Bluetooth"
    OutputType.WIRED -> "Cable"
    OutputType.HDMI -> "Display"
    OutputType.SPEAKER -> "Speaker"
    OutputType.UNKNOWN -> null
}

/** Short enough for half a pill; the window shows the full name. */
internal fun shortOutputName(name: String): String = when (name) {
    "External display / HDMI audio" -> "HDMI"
    "Device speaker" -> "Speaker"
    "Bluetooth audio" -> "Bluetooth"
    "Wired audio" -> "Cable"
    "Audio Output" -> "Output"
    else -> name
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
    val routedId = RoutedOutput.device?.id
    DisposableEffect(context, routedId) {
        var active = true
        var lastRaw: String? = null
        val router = try { MediaRouter2.getInstance(context) } catch (_: SecurityException) { null }
        fun update() {
            if (!active) return
            val route = try { router?.systemController?.selectedRoutes?.firstOrNull() }
                catch (_: SecurityException) { null }
            val raw = route?.name?.toString().orEmpty()
            val type = if (route == null || Build.VERSION.SDK_INT < 34) OutputType.UNKNOWN else when (route.type) {
                MediaRoute2Info.TYPE_BLUETOOTH_A2DP, MediaRoute2Info.TYPE_BLE_HEADSET -> OutputType.BLUETOOTH
                MediaRoute2Info.TYPE_USB_DEVICE, MediaRoute2Info.TYPE_USB_HEADSET,
                MediaRoute2Info.TYPE_WIRED_HEADSET, MediaRoute2Info.TYPE_WIRED_HEADPHONES -> OutputType.WIRED
                MediaRoute2Info.TYPE_HDMI -> OutputType.HDMI
                MediaRoute2Info.TYPE_BUILTIN_SPEAKER -> OutputType.SPEAKER
                else -> OutputType.UNKNOWN
            }
            // Where Android actually sends media now (Android 13+), which can differ from both
            // the requested device and the selected route: b9 requested HDMI on every open while
            // the system route stayed Tablet, and nothing measured where sound really played.
            val actual = RoutedOutput.device ?: actualMediaDevice(context)
            val actualType = actual?.let { actualOutputType(it.type) } ?: OutputType.UNKNOWN
            val actualName = actual?.productName?.toString().orEmpty()
            val evidence = if (RoutedOutput.device != null) "track" else "system"
            val summary = "selected=$type observed=$actualType source=$evidence"
            if (summary != lastRaw) {
                lastRaw = summary
                com.sole.cinevault.glasses.GlassesTrace.event("audio route $summary")
            }
            val shownName = when {
                actual == null -> outputDisplayName(raw, type, fallback.name)
                // The built-in speaker reports the device model as its name; the system's own
                // route name ("Tablet", "Phone") reads better.
                actualType == OutputType.SPEAKER -> outputDisplayName(if (type == OutputType.SPEAKER) raw else "", OutputType.SPEAKER, fallback.name)
                else -> outputDisplayName(actualName, actualType, fallback.name)
            }
            val shownType = if (actual != null) actualType else type
            observed = if (route == null && actual == null) fallback else OutputLabel(
                shownName,
                if (actual != null) iconFor(shownType) else
                if (Build.VERSION.SDK_INT < 34) Icons.Rounded.VolumeUp else when (route?.type) {
                    MediaRoute2Info.TYPE_BLUETOOTH_A2DP, MediaRoute2Info.TYPE_BLE_HEADSET -> Icons.Rounded.BluetoothAudio
                    MediaRoute2Info.TYPE_USB_DEVICE, MediaRoute2Info.TYPE_USB_HEADSET -> Icons.Rounded.Usb
                    MediaRoute2Info.TYPE_WIRED_HEADSET, MediaRoute2Info.TYPE_WIRED_HEADPHONES -> Icons.Rounded.Headphones
                    MediaRoute2Info.TYPE_HDMI -> Icons.Rounded.Tv
                    MediaRoute2Info.TYPE_BUILTIN_SPEAKER -> Icons.Rounded.Speaker
                    else -> Icons.Rounded.VolumeUp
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
        val audioManager = context.getSystemService(android.media.AudioManager::class.java)
        val devices = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>?) = update()
            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>?) = update()
        }
        audioManager?.registerAudioDeviceCallback(devices, null)
        update()
        onDispose {
            active = false
            if (registered) router?.unregisterControllerCallback(callback)
            audioManager?.unregisterAudioDeviceCallback(devices)
        }
    }
    return observed
}

internal enum class OutputType { BLUETOOTH, WIRED, HDMI, SPEAKER, UNKNOWN }

/**
 * The name shown in the audio pill. A device that reports its own RayNeo name keeps it; a
 * platform node name ("soc:qcom,msm-ext-disp…", anything with ':' or ',') is never shown and
 * becomes a plain route description. Bluetooth and wired devices keep their own names.
 */
internal fun outputDisplayName(raw: String, type: OutputType, fallback: String): String {
    val name = raw.trim().removePrefix("dontapplycevolume").trim()
    if (name.contains("rayneo", ignoreCase = true) && !looksLikePlatformNode(name)) return name
    if (name.isNotEmpty() && !looksLikePlatformNode(name) && type != OutputType.HDMI) return name
    return when {
        type == OutputType.HDMI || looksLikeExternalDisplay(name) -> "External display / HDMI audio"
        type == OutputType.BLUETOOTH -> "Bluetooth audio"
        type == OutputType.WIRED -> "Wired audio"
        type == OutputType.SPEAKER -> "Device speaker"
        else -> fallback
    }
}

private fun looksLikePlatformNode(name: String) =
    name.contains(':') || name.contains(',') || name.startsWith("soc", ignoreCase = true)

private fun looksLikeExternalDisplay(name: String) =
    name.contains("ext-disp", ignoreCase = true) || name.contains("hdmi", ignoreCase = true) ||
        name.contains("displayport", ignoreCase = true)

internal fun CineAudioRouteKind.outputType() = when (this) {
    CineAudioRouteKind.BLUETOOTH -> OutputType.BLUETOOTH
    CineAudioRouteKind.WIRED -> OutputType.WIRED
    CineAudioRouteKind.HDMI -> OutputType.HDMI
    CineAudioRouteKind.BUILTIN -> OutputType.SPEAKER
    else -> OutputType.UNKNOWN
}

/** The device Android routes media playback to right now, or null if it can't say. */
private fun actualMediaDevice(context: android.content.Context): android.media.AudioDeviceInfo? {
    if (Build.VERSION.SDK_INT < 33) return null
    return try {
        val attributes = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        context.getSystemService(android.media.AudioManager::class.java)
            ?.getAudioDevicesForAttributes(attributes)?.firstOrNull()
    } catch (_: RuntimeException) { null }
}

internal fun actualOutputType(deviceType: Int): OutputType = when (deviceType) {
    android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
    android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> OutputType.BLUETOOTH
    android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_DEVICE -> OutputType.WIRED
    android.media.AudioDeviceInfo.TYPE_HDMI, android.media.AudioDeviceInfo.TYPE_HDMI_ARC,
    android.media.AudioDeviceInfo.TYPE_HDMI_EARC, android.media.AudioDeviceInfo.TYPE_AUX_LINE -> OutputType.HDMI
    android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> OutputType.SPEAKER
    else -> OutputType.UNKNOWN
}

private fun iconFor(type: OutputType): ImageVector = when (type) {
    OutputType.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    OutputType.WIRED -> Icons.Rounded.Headphones
    OutputType.HDMI -> Icons.Rounded.Tv
    OutputType.SPEAKER -> Icons.Rounded.Speaker
    OutputType.UNKNOWN -> Icons.Rounded.VolumeUp
}
