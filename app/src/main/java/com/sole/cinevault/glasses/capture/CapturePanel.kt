package com.sole.cinevault.glasses.capture

import android.content.*
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sole.cinevault.profiles.ParentalPolicy
import com.sole.cinevault.ui.theme.*
import kotlinx.coroutines.*
import java.io.File
import java.util.Date

@Composable
internal fun CaptureButton() {
    if (!ParentalPolicy.isKids) CineChip("Glasses Capture · tablet", false, { GlassesCapture.open = true })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CapturePanel(connected: Boolean) {
    val state = GlassesCapture
    if (!state.open || ParentalPolicy.isKids) return
    val context = LocalContext.current
    val source = state.source
    var logs by remember { mutableStateOf(false) }
    var sizes by remember(source) { mutableStateOf(emptyList<FrameSize>()) }
    var selected by remember(source) { mutableStateOf<FrameSize?>(null) }
    var ready by remember(source) { mutableStateOf(false) }
    LaunchedEffect(source, connected, state.active) {
        ready = false
        if (state.active != null || !connected || source == null) return@LaunchedEffect
        try {
            if (!source.allowed(context.applicationContext)) return@LaunchedEffect
            var last: FrameSize? = null
            while (isActive) {
                ready = source === state.source && source.valid()
                val size = if (ready) source.size else null
                if (last != size) {
                    last = size
                    sizes = if (size != null && Build.VERSION.SDK_INT >= 29)
                        withContext(Dispatchers.Default) { supportedSizes(size) } else emptyList()
                    selected = sizes.firstOrNull()
                }
                delay(750)
            }
        } catch (failure: RuntimeException) {
            if (failure is CancellationException) throw failure
            state.status = "Capture capability check failed · ${failure.javaClass.simpleName}"
        }
    }
    val close = { state.open = false }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Glasses Capture", color = AmberCore) },
        confirmButton = { TextButton(onClick = close) { Text("Close panel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Both eyes in packed mode. External video surface only. Silent, up to 30 fps. No single-eye, Halo, menus, tablet or 60 fps. Trace includes pointer positions and display events.")
                if (state.active != null) {
                    Text(state.indicator, color = AmberCore)
                    Row {
                        if (state.active != CaptureKind.Frame)
                            TextButton(onClick = { state.paused = !state.paused }) { Text(if (state.paused) "Resume" else "Pause") }
                        TextButton(onClick = { state.stop("user") }) { Text("Stop") }
                    }
                } else if (connected) {
                    Text("Up to 90 seconds. Stops on display loss or backgrounding.")
                    if (ready && source != null) {
                        CineChip("Attach diagnostic trace", logs, { logs = !logs })
                        CineChip("Save external frame", false, { state.start(context, CaptureKind.Frame, logs = logs) })
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            sizes.forEach { size ->
                                CineChip("${size.width} × ${size.height}", selected == size, { selected = size })
                            }
                        }
                        if (selected != null) CineChip("Record video · up to 30 fps", false,
                            { state.start(context, CaptureKind.Clip, selected, logs) })
                        else Text("No compatible hardware AVC recording size detected.")
                    } else Text("Video requires an eligible local SDR library movie on a non-secure external surface.")
                    CineChip("Record trace only", false, { state.start(context, CaptureKind.Trace) })
                } else Text("Connect glasses to capture.")
                if (state.status.isNotBlank()) Text(state.status)
                Gallery()
            }
        },
    )
}

private data class GalleryItem(val file: File, val modified: Long, val bytes: Long)

@Composable
private fun Gallery() {
    val context = LocalContext.current
    val dir = GlassesCapture.directory(context)
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<File?>(null) }
    val files by produceState(emptyList<GalleryItem>(), dir, revision, GlassesCapture.active) {
        value = withContext(Dispatchers.IO) {
            dir.listFiles()?.filter { it.extension in setOf("png", "mp4", "txt") }
                ?.map { GalleryItem(it, it.lastModified(), it.length()) }
                ?.sortedByDescending { it.modified }.orEmpty()
        }
    }
    Text("Private cache · Android may reclaim space", color = AmberCore)
    val busy = remember { mutableStateMapOf<File, Boolean>() }
    val traces = remember(files) {
        files.filter { it.file.extension == "txt" }.associate { it.file.nameWithoutExtension to it.file }
    }
    files.forEach { (file, modified, bytes) ->
        val zip = File(dir, "${file.nameWithoutExtension}.zip")
        val trace = traces[file.nameWithoutExtension]
        Text("${Date(modified)} · ${file.extension} · ${bytes / 1024} KB")
        Row {
            TextButton(onClick = { openFile(context, file, false) }) { Text("View") }
            TextButton(onClick = { openFile(context, file, true) }) { Text("Share") }
            if (trace != null && file != trace) TextButton(enabled = busy[zip] != true, onClick = {
                scope.launch {
                    if (!CaptureArchives.claim(zip)) return@launch
                    busy[zip] = true
                    try {
                        withContext(Dispatchers.IO) { CaptureArchives.pack(zip, file, trace) }
                        openFile(context, zip, true)
                    } catch (_: java.io.IOException) {
                        GlassesCapture.status = "Could not package capture"
                    } finally {
                        busy.remove(zip)
                        CaptureArchives.done(zip)
                    }
                }
            }) { Text(if (busy[zip] == true) "Saving…" else "ZIP") }
            TextButton(enabled = busy[zip] != true, onClick = {
                if (confirm == file) {
                    if (!CaptureArchives.claim(zip)) return@TextButton
                    try {
                        zip.delete()
                        if (!file.delete()) GlassesCapture.status = "Delete failed"
                    } finally { CaptureArchives.done(zip) }
                    confirm = null
                    revision++
                } else confirm = file
            }) { Text(if (confirm == file) "Confirm" else "Delete") }
        }
    }
}

private fun openFile(context: Context, file: File, share: Boolean) {
    if (ParentalPolicy.isKids || file.parentFile != GlassesCapture.directory(context)) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.shareprovider", file)
    val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "application/octet-stream"
    val intent = if (share) Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("Glasses", uri)
    } else Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(intent, if (share) "Share capture" else "Open capture"))
    } catch (_: ActivityNotFoundException) {
        GlassesCapture.status = "No compatible viewer installed"
    }
}
