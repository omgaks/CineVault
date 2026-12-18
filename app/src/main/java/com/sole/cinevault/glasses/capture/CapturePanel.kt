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
        confirmButton = { TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = close) { Text("Close panel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Both eyes in packed mode. External video surface only. Silent, up to 30 fps. No single-eye, Halo, menus, tablet or 60 fps. Trace includes pointer positions and display events.")
                if (state.active != null) {
                    Text(state.indicator, color = AmberCore)
                    FlowRow {
                        if (state.active != CaptureKind.Frame)
                            TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = { state.paused = !state.paused }) { Text(if (state.paused) "Resume" else "Pause") }
                        TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = { state.stop("user") }) { Text("Stop") }
                    }
                } else if (connected) {
                    Text("Up to 90 seconds. Stops on display loss or backgrounding.")
                    if (ready && source != null) {
                        CaptureAction("Attach diagnostic trace", logs, { logs = !logs })
                        CaptureAction("Screenshot", false, { state.start(context, CaptureKind.Frame, logs = logs) })
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            sizes.forEach { size ->
                                CaptureAction("${size.width} × ${size.height}", selected == size, { selected = size })
                            }
                        }
                        if (selected != null) CaptureAction("Record video · up to 30 fps", false,
                            { state.start(context, CaptureKind.Clip, selected, logs) })
                        else Text("No compatible hardware AVC recording size detected.")
                    } else Text("Video requires an eligible local SDR library movie on a non-secure external surface.")
                    CaptureAction("Record trace only", false, { state.start(context, CaptureKind.Trace) })
                } else Text("Connect glasses to capture.")
                if (state.status.isNotBlank()) Text(state.status)
                key(GlassesCapture.directory(context)) { Gallery() }
            }
        },
    )
}

private data class GalleryItem(val file: File, val modified: Long, val bytes: Long)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun Gallery() {
    val context = LocalContext.current
    val dir = GlassesCapture.directory(context)
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<File?>(null) }
    val files by produceState(emptyList<GalleryItem>(), dir, revision, GlassesCapture.active, GlassesCapture.preview) {
        value = withContext(Dispatchers.IO) {
            GlassesCapture.migrate(context, dir)
            dir.listFiles()?.filter { it.extension in setOf("png", "mp4", "txt") }
                ?.map { GalleryItem(it, it.lastModified(), it.length()) }
                ?.sortedByDescending { it.modified }.orEmpty()
        }
    }
    Text("Gallery · Automatically saved privately on this device", color = AmberCore)
    var rename by remember(dir) { mutableStateOf<File?>(null) }
    var input by remember(dir) { mutableStateOf("") }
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
        if (file.extension != "txt") {
            fun change(save: Boolean) {
                if (!CaptureArchives.claim(zip)) return
                busy[zip] = true
                val requested = input
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        if (ParentalPolicy.isKids || dir != GlassesCapture.directory(context)) return@launch
                        if (save && Build.VERSION.SDK_INT >= 29) {
                            withContext(Dispatchers.IO) { publishCapture(context, file) }
                            GlassesCapture.status = "Saved to Gallery"
                        } else if (!save) {
                            GlassesCapture.preview = withContext(Dispatchers.IO) { renameCapture(file, requested) }
                            rename = null
                            revision++
                            GlassesCapture.status = "Renamed"
                        }
                    } catch (e: java.io.IOException) {
                        GlassesCapture.status = if (save) "Save failed. Check available storage." else "Check name and available storage."
                    } catch (_: SecurityException) {
                        GlassesCapture.status = "Storage access unavailable"
                    } finally {
                        busy.remove(zip)
                        CaptureArchives.done(zip)
                    }
                }
            }
            FlowRow {
                TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = { rename = file; input = file.nameWithoutExtension }) { Text("Rename") }
                if (Build.VERSION.SDK_INT >= 29)
                    TextButton(modifier = Modifier.heightIn(min = 56.dp), enabled = busy[zip] != true, onClick = { change(true) }) { Text("Save to Gallery") }
            }
            if (rename == file) {
                OutlinedTextField(value = input, onValueChange = { input = it.take(64) }, singleLine = true)
                FlowRow {
                    TextButton(modifier = Modifier.heightIn(min = 56.dp), enabled = captureBase(input) != null && busy[zip] != true, onClick = { change(false) }) { Text("Apply") }
                    TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = { rename = null }) { Text("Cancel") }
                }
            }
        }
        FlowRow {
            TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = { openFile(context, file, false) }) { Text("View") }
            TextButton(modifier = Modifier.heightIn(min = 56.dp), onClick = { openFile(context, file, true) }) { Text("Share") }
            if (trace != null && file != trace) TextButton(modifier = Modifier.heightIn(min = 56.dp), enabled = busy[zip] != true, onClick = {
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
            TextButton(modifier = Modifier.heightIn(min = 56.dp), enabled = busy[zip] != true, onClick = {
                if (confirm == file) {
                    if (ParentalPolicy.isKids || dir != GlassesCapture.directory(context)) return@TextButton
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

@Composable
private fun CaptureAction(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 56.dp)) {
        Text(if (selected) "✓ $label" else label, style = MaterialTheme.typography.titleMedium)
    }
}
