package com.sole.cinevault.glasses.capture

import android.content.*
import androidx.compose.ui.graphics.asImageBitmap
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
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
        title = { Text("Capture Studio", color = AmberCore) },
        confirmButton = { TextButton(onClick = close) { Text("Close panel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Both eyes in packed mode. External video surface only. Silent, up to 30 fps. No single-eye, Halo, menus, tablet or 60 fps. Trace includes pointer positions and display events.")
                var showGallery by remember { mutableStateOf(false) }
                val recording = state.active
                val available = connected && ready && source != null && recording == null
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CaptureTile("Screenshot", "Capture & save", available, Modifier.weight(1f)) {
                        state.start(context, CaptureKind.Frame)
                    }
                    CaptureTile("Record Video", "Start recording", available && selected != null, Modifier.weight(1f)) {
                        state.start(context, CaptureKind.Clip, selected)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CaptureTile("Record Trace", "Start diagnostics", connected && recording == null, Modifier.weight(1f)) {
                        state.start(context, CaptureKind.Trace)
                    }
                    CaptureTile("Gallery", "View captures", true, Modifier.weight(1f)) {
                        showGallery = !showGallery
                    }
                }
                if (recording != null) {
                    Text(state.indicator, color = AmberCore)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (recording != CaptureKind.Frame)
                            Button(onClick = { state.paused = !state.paused }, modifier = Modifier.heightIn(min = 56.dp)) {
                                Text(if (state.paused) "Resume" else "Pause")
                            }
                        Button(onClick = { state.stop("user") }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Stop & save") }
                    }
                } else if (!connected) Text("Connect glasses to capture.")
                else if (!available) Text("Screenshot and video require an eligible local SDR movie and a non-secure external surface. Trace is available before playback.")
                else if (selected == null) Text("No compatible hardware AVC recording size detected.")
                Text("Automatic saving · no rename required. Video and trace stop after up to 90 seconds.")
                if (state.status.isNotBlank()) Text(state.status)
                if (showGallery) Gallery()
            }
        },
    )
}

@Composable
private fun CaptureTile(title: String, subtitle: String, enabled: Boolean, modifier: Modifier, action: () -> Unit) {
    Button(onClick = action, enabled = enabled, modifier = modifier.heightIn(min = 100.dp),
        shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

private data class GalleryItem(val file: File, val modified: Long, val bytes: Long)

@Composable
private fun Gallery() {
    val context = LocalContext.current
    val dir = GlassesCapture.directory(context)
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<File?>(null) }
    val files by produceState(emptyList<GalleryItem>(), dir, revision, GlassesCapture.active, GlassesCapture.preview) {
        value = withContext(Dispatchers.IO) {
            dir.listFiles()?.filter { it.extension in setOf("png", "mp4", "txt") }
                ?.map { GalleryItem(it, it.lastModified(), it.length()) }
                ?.sortedByDescending { it.modified }.orEmpty()
        }
    }
    Text("Capture library · private cache · Android may reclaim space", color = AmberCore)
    val preview = GlassesCapture.preview
    if (preview != null && preview.parentFile == dir && GlassesCapture.active == null) {
        CapturePreview(preview)
    }
    val busy = remember { mutableStateMapOf<File, Boolean>() }
    val traces = remember(files) {
        files.filter { it.file.extension == "txt" }.associate { it.file.nameWithoutExtension to it.file }
    }
    files.sortedByDescending { it.file == preview }.forEach { (file, modified, bytes) ->
        val zip = File(dir, "${file.nameWithoutExtension}.zip")
        val trace = traces[file.nameWithoutExtension]
        Text(file.name)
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
                        else if (GlassesCapture.preview == file) GlassesCapture.preview = null
                    } finally { CaptureArchives.done(zip) }
                    confirm = null
                    revision++
                } else confirm = file
            }) { Text(if (confirm == file) "Confirm" else if (preview == file) "Discard" else "Delete") }
        }
    }
}

@Composable
private fun CapturePreview(file: File) {
    val image by produceState<android.graphics.Bitmap?>(null, file) {
        value = null
        value = withContext(Dispatchers.IO) {
            if (file.extension == "png") android.graphics.BitmapFactory.decodeFile(file.path,
                android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })
            else if (Build.VERSION.SDK_INT >= 29) {
                try {
                    android.media.ThumbnailUtils.createVideoThumbnail(file, android.util.Size(640,360), null)
                } catch (_: java.io.IOException) { null }
            } else null
        }
    }
    image?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "Latest capture", Modifier.fillMaxWidth().heightIn(max = 180.dp)) }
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
