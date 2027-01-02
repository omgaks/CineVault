package com.sole.cinevault.glasses.capture

import android.content.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.core.content.FileProvider
import com.sole.cinevault.profiles.ParentalPolicy
import com.sole.cinevault.ui.theme.*
import kotlinx.coroutines.*
import java.io.File
import java.util.Date

@Composable
internal fun CaptureButton() {
    val session = com.sole.cinevault.glasses.LocalAppGlassesSession.current
    if (!ParentalPolicy.isKids) CineChip("Glasses Capture · tablet", false, { session?.openCapture() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CapturePanel(connected: Boolean) {
    val state = GlassesCapture
    if (!state.open || ParentalPolicy.isKids) return
    val context = LocalContext.current
    val source = state.source
    val local = !connected && source?.localScreen == true
    var logs by remember { mutableStateOf(false) }
    var sizes by remember(source) { mutableStateOf(emptyList<FrameSize>()) }
    var selected by remember(source) { mutableStateOf<FrameSize?>(null) }
    var ready by remember(source) { mutableStateOf(false) }
    var access by remember(source) { mutableStateOf<FilmAccess?>(null) }
    var limit by remember(source) { mutableStateOf(PictureLimit.NONE) }
    LaunchedEffect(source, connected, state.active, state.view, state.eye) {
        ready = false
        if (state.active != null || (!connected && !local) || source == null) return@LaunchedEffect
        try {
            access = source.access(context.applicationContext)
            if (access != FilmAccess.ALLOWED) return@LaunchedEffect
            var last: FrameSize? = null
            while (isActive) {
                val full = !local && state.view == CaptureView.FULL && Build.VERSION.SDK_INT >= 26
                limit = source.pictureLimit()
                ready = source === state.source && (if (full) source.fullValid() else source.valid())
                val window = state.window
                val size = if (!ready) null else if (full && window != null) {
                    val region = fullCaptureRegion(window.decorView.width, window.decorView.height,
                        com.sole.cinevault.glasses.display.GlassesDisplay3d.active, state.eye)
                    FrameSize(region.width, region.height)
                } else source.size
                if (last != size) {
                    last = size
                    sizes = if (size != null && Build.VERSION.SDK_INT >= 29)
                        withContext(Dispatchers.Default) { supportedSizes(size) } else emptyList()
                    selected = selected?.takeIf { it in sizes } ?: sizes.firstOrNull()
                }
                delay(750)
            }
        } catch (failure: RuntimeException) {
            if (failure is CancellationException) throw failure
            state.status = "Capture capability check failed · ${failure.javaClass.simpleName}"
        }
    }
    val directory = state.directory(context)
    var section by remember(directory, state.page) {
        mutableStateOf(if (state.page == CapturePage.LAB) "Test Lab" else "Capture Studio")
    }
    // B12-06: finish any trace a dead process left behind, and show the latest one.
    LaunchedEffect(directory) { state.recoverInterruptedTraces(context) }
    val opening = state.opening
    val close = { if (opening == state.opening) state.open = false }
    val back: () -> Unit = { if (section == "Capture Studio") close() else section = "Capture Studio" }
    androidx.compose.ui.window.Dialog(onDismissRequest = back,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        if (connected) {
            val host = androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider
            val level = com.sole.cinevault.glasses.rememberPadLevel()
            DisposableEffect(host, level.value) {
                val w = host?.window
                val saved = w?.attributes?.screenBrightness
                if (w != null) w.attributes = w.attributes.apply { screenBrightness = level.value }
                onDispose { if (w != null && saved != null) w.attributes = w.attributes.apply { screenBrightness = saved } }
            }
        }
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = back, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(if (section == "Capture Studio") "Close" else "Back", color = Color.White)
                    }
                    Text(if (local) "On device · movie surface" else if (!connected) "Disconnected" else if (com.sole.cinevault.glasses.display.GlassesDisplay3d.active)
                        "Glasses · 3D" else "Glasses · 2D")
                    if (state.active != null || state.tracing) Text(state.indicator, color = Color(0xFFFF8080))
                }
                Text(section, style = MaterialTheme.typography.headlineMedium)
                // B12-15: one reserved status line; it never pushes the tiles around.
                Text(state.status.ifBlank { " " }, color = Color.LightGray, maxLines = 2,
                    modifier = Modifier.heightIn(min = 40.dp))
                key(section, directory) {
                    Column(Modifier.weight(1f).widthIn(max = 1040.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (section) {
                            "Test Lab" -> TestLab()
                            "Gallery" -> Gallery()
                            "History" -> History(directory)
                            "Settings" -> CaptureSettings(state, directory, connected, ready, sizes, selected, { selected = it }, logs, { logs = it })
                            else -> {
                                Text(captureModeLine(!local && state.view == CaptureView.FULL && Build.VERSION.SDK_INT >= 26, state.eye,
                                    com.sole.cinevault.glasses.display.GlassesDisplay3d.active), color = Color.LightGray)
                                val free = state.active == null
                                // B12-15: three fixed tiles; recording controls live inside their own tile.
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                                    StudioTile("Screenshot", Icons.Outlined.CameraAlt, Color(0xFFFFD899), (free && ready) || (state.active == CaptureKind.Clip && !state.paused && !state.snapshotBusy),
                                        note = if (state.active == CaptureKind.Clip) "At recording resolution" else null) {
                                        if (state.active == CaptureKind.Clip) state.requestVideoFrame()
                                        else state.start(context, CaptureKind.Frame, logs = logs)
                                    }
                                    val clip = state.active == CaptureKind.Clip
                                    StudioTile("Record Video", Icons.Outlined.Videocam, Color(0xFFFF5366),
                                        clip || (free && ready && selected != null),
                                        live = if (clip) RecordingTile(captureClock(state.seconds), state.paused, red = true,
                                            onPause = { state.paused = !state.paused }, onStop = { state.stop("user") }) else null) {
                                        state.start(context, CaptureKind.Clip, selected, logs)
                                    }
                                    StudioTile("Record Trace", Icons.Outlined.CenterFocusStrong, Color(0xFF9FE7F5),
                                        true,
                                        live = if (state.tracing) RecordingTile(captureClock(state.traceSeconds), state.tracePaused, red = false,
                                            onPause = { state.tracePaused = !state.tracePaused }, onStop = { state.stopTrace("user") }) else null) {
                                        state.start(context, CaptureKind.Trace)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                                    CaptureAction("Gallery", false) { section = "Gallery" }
                                    CaptureAction("History", false) { section = "History" }
                                    CaptureAction("Settings", false) { section = "Settings" }
                                }
                                CaptureAction("Test Lab", false) { section = "Test Lab" }
                                Text(captureNote(connected || local, source != null, access, !local && state.view == CaptureView.FULL && Build.VERSION.SDK_INT >= 26,
                                    limit, ready).takeIf { free } ?: " ", color = Color.LightGray)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** B12-15: what an active Video or Trace tile shows inside itself. */
internal class RecordingTile(val clock: String, val paused: Boolean, val red: Boolean,
                             val onPause: () -> Unit, val onStop: () -> Unit)

internal fun captureClock(seconds: Int): String = "%02d:%02d".format(seconds.coerceAtLeast(0) / 60, seconds.coerceAtLeast(0) % 60)

/** Truthful one-line summary of the selected capture mode (B12-15 copy audit). */
internal fun captureModeLine(full: Boolean, eye: StereoView, stereo: Boolean): String {
    val mode = if (full) "Full Experience · controls, Studios, Halo, subtitles and notices as sent to the glasses"
        else "Clean Movie · film surface only"
    val eyes = if (!stereo) "" else " · " + when (eye) {
        StereoView.PACKED -> "both eyes"; StereoView.LEFT -> "left eye"; StereoView.RIGHT -> "right eye"
    }
    return mode + eyes
}

@Composable
private fun StudioTile(label: String, icon: ImageVector, tint: Color, available: Boolean,
                       note: String? = null, live: RecordingTile? = null, action: () -> Unit) {
    val accent = if (available) tint else Color.Gray
    // Fixed size in every state: starting, recording, paused, saved or failed never moves it.
    Surface(onClick = action, enabled = available && live == null, modifier = Modifier.width(198.dp).height(150.dp),
        color = Color.Transparent, shape = RoundedCornerShape(28.dp), border = BorderStroke(1.dp, accent)) {
        Column(Modifier.background(Brush.verticalGradient(listOf(Color(0xff353537), Color(0xff080809), accent.copy(alpha = .17f))))
            .padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (live == null) {
                Icon(icon, null, Modifier.size(40.dp), tint = accent)
                Spacer(Modifier.height(8.dp))
                Text(label, color = if (available) Color.White else Color.LightGray, style = MaterialTheme.typography.titleMedium)
                Text(note ?: " ", color = Color.LightGray, fontSize = 11.sp, maxLines = 1)
            } else {
                val dot = if (live.red) Color(0xFFFF4D5E) else Color(0xFF9FE7F5)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (live.red) "●" else "◆", color = dot.copy(alpha = if (live.paused) .45f else 1f))
                    Text((if (live.red) " REC " else " TRACE ") + live.clock + if (live.paused) " · paused" else "",
                        color = Color.White, style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = live.onPause, contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)) { Text(if (live.paused) "Resume" else "Pause", color = Color.White) }
                    OutlinedButton(onClick = live.onStop, contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop", color = Color.White) }
                }
            }
        }
    }
}

/**
 * B12-15: infrequent options moved off the main face: capture mode and eye, saving, trace export,
 * resolution, attach trace, the latest trace actions and the help text. Nothing removed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptureSettings(state: GlassesCapture, directory: File, connected: Boolean, ready: Boolean,
                            sizes: List<FrameSize>, selected: FrameSize?, onSize: (FrameSize) -> Unit,
                            logs: Boolean, onLogs: (Boolean) -> Unit) {
    val context = LocalContext.current
    val idle = state.active == null
    if (connected && Build.VERSION.SDK_INT >= 26) {
        Text("Capture mode" + if (!idle) " · locked while recording" else "")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaptureAction("Full Experience", state.view == CaptureView.FULL) { if (idle) state.view = CaptureView.FULL }
            CaptureAction("Clean Movie", state.view == CaptureView.CLEAN) { if (idle) state.view = CaptureView.CLEAN }
            if (com.sole.cinevault.glasses.display.GlassesDisplay3d.active) StereoView.entries.forEach { option ->
                CaptureAction(when (option) {
                    StereoView.PACKED -> "Packed 3D"; StereoView.LEFT -> "Left eye"; StereoView.RIGHT -> "Right eye"
                }, state.view == CaptureView.FULL && state.eye == option) {
                    // Picking an eye switches to Full Experience, the view that can crop one.
                    if (idle) { state.view = CaptureView.FULL; state.eye = option }
                }
            }
        }
    }
    if (connected) com.sole.cinevault.glasses.PadBrightnessSetting()
    val options = remember(directory) { gallerySettings(context) }
    var extended by remember(directory) { mutableStateOf(options.getBoolean("extended", false)) }
    CaptureAction("Extended recording · 180 s (default 90 s)", extended) {
        if (idle) {
            extended = !extended
            options.edit().putBoolean("extended", extended).apply()
        }
    }
    Text("Private Gallery and History · always saved")
    if (Build.VERSION.SDK_INT >= 29 && !ParentalPolicy.isKids) {
        val settings = remember(directory) { gallerySettings(context) }
        var enabled by remember(directory) { mutableStateOf(settings.getBoolean("auto", true)) }
        CaptureAction("Auto-save to device Gallery", enabled) {
            enabled = !enabled
            settings.edit().putBoolean("auto", enabled).apply()
        }
        Text(if (enabled) "Eligible photos and videos are also visible outside CineVault."
            else "Device Gallery off · traces stay private")
        if (idle) {
            CaptureAction("Keep failed video for diagnosis · next clip", GlassesCapture.diagnosticOwner == directory) {
                if (GlassesCapture.diagnosticOwner == directory) GlassesCapture.diagnosticOwner = null
                else GlassesCapture.diagnosticOwner = directory
            }
            Text("One silent intermediate in private cache only · up to 256 MB. Never shared.")
            CaptureAction("Erase cached failure", false) { GlassesCapture.eraseDiagnostic(context, directory) }
        }
        val traceSettings = remember(directory) { traceDownloadsSettings(context) }
        var traceAuto by remember(directory) { mutableStateOf(traceDownloadsEnabled(context)) }
        CaptureAction("Auto-save traces to Downloads", traceAuto) {
            traceAuto = !traceAuto
            traceSettings.edit().putBoolean("auto", traceAuto).apply()
        }
        Text(if (traceAuto) "Stopped traces are also saved as text in Downloads/CineVault/Traces."
            else "Traces stay private in History")
    }
    if (!state.tracing) LatestTraceActions(state)
    if (idle && ready) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!state.tracing) CaptureAction("Attach trace", logs) { onLogs(!logs) }
            sizes.forEach { size -> CaptureAction("${size.width} × ${size.height}", selected == size) { onSize(size) } }
        }
        if (selected == null) Text("No compatible hardware AVC recording size detected.")
    }
    Text(CAPTURE_HELP)
}

/** B12-15 copy audit: matches the source (both kinds use the Full Experience compositor). */
internal const val CAPTURE_HELP = "Full Experience screenshots and video include controls, Studios, Halo, subtitles and notices " +
    "exactly as CineVault sends them to the glasses (the digital frame, not what the optics show). Clean Movie keeps the " +
    "film surface only. Video requires unprotected SDR, 1× and decoded PCM16 including software effects, or one original mono or stereo AAC track. Hardware effects are excluded. Records up to 90 seconds (180 when extended) at up to 30 fps, and stops on " +
    "display loss or backgrounding. A trace can start before playback, includes the events just before Start, keeps running " +
    "through minimize and reconnect until Stop (up to 20 minutes) and runs alongside screenshots and video; each capture is " +
    "noted in it by file name. During recording, screenshots use the next video frame. Closing Capture Studio stops nothing."

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun History(dir: File) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf<CaptureKind?>(null) }
    var today by remember { mutableStateOf(false) }
    val rows by produceState(emptyList<Pair<CaptureEvent, File?>>(), dir, GlassesCapture.active, GlassesCapture.tracing, GlassesCapture.status) {
        value = withContext(Dispatchers.IO) {
            CaptureHistory.read(dir).map { entry ->
                entry to entry.savedFile(dir)
            }
        }
    }
    val midnight = remember(today) { java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis }
    FlowRow {
        CaptureAction("All", filter == null) { filter = null }
        CaptureKind.entries.forEach { kind -> CaptureAction(kind.title(), filter == kind) { filter = kind } }
        CaptureAction("Today", today) { today = !today }
    }
    val visible = rows.filter { (e, _) -> e.matches(filter, if (today) midnight else 0L) }
    Text("Last 200 events · ${visible.size} shown")
    visible.forEach { (event, file) ->
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Text("${event.kind.title()} · ${event.result.name} · ${if (event.packed) "3D" else "2D"} · ${event.seconds}s")
            Text(Date(event.timestamp).toString(), color = Color.LightGray)
            if (file != null) CaptureAction("Open ${file.name}", false) { openFile(context, file, false) }
            else if (event.result == CaptureResult.SAVED) Text("File removed or unavailable")
        }
    }
}

private fun CaptureKind.title() = when (this) {
    CaptureKind.Frame -> "Screenshot"
    CaptureKind.Clip -> "Video"
    CaptureKind.Trace -> "Trace"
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
    val files by produceState(emptyList<GalleryItem>(), dir, revision, GlassesCapture.active, GlassesCapture.tracing, GlassesCapture.preview) {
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
                            GlassesCapture.preview = withContext(Dispatchers.IO) {
                                renameCapture(file, requested).also { CaptureHistory.changeReference(file, it.nameWithoutExtension) }
                            }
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
                        else {
                            if (GlassesCapture.preview == file) GlassesCapture.preview = null
                            scope.launch(Dispatchers.IO) { CaptureHistory.changeReference(file, null) }
                        }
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
    if (!file.isFile) { GlassesCapture.status = "File unavailable"; return }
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
    OutlinedButton(colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White), onClick = onClick, modifier = Modifier.heightIn(min = 56.dp)) {
        Text(if (selected) "✓ $label" else label, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * B12-06: the latest manual trace with its exact location, and the infrequent actions for it.
 * Shared by Capture Studio and Settings › Diagnostics so the file is never hunted for.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LatestTraceActions(state: GlassesCapture = GlassesCapture) {
    val context = LocalContext.current
    val latest = state.latestTrace ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(latest.publicPath?.let { "Latest trace · $it" }
            ?: "Latest trace · private only (${latest.privateName}.txt)", color = Color.LightGray)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            latest.asSaved()?.let { saved ->
                CaptureAction("Open trace", false) {
                    if (!openTrace(context, saved, share = false)) state.status = "No app can open text files"
                }
                CaptureAction("Share latest trace", false) {
                    if (!openTrace(context, saved, share = true)) state.status = "No app can share text files"
                }
                CaptureAction("Open Traces folder", false) {
                    if (!openTracesFolder(context)) state.status = "Open Files › Downloads › CineVault › Traces"
                }
            } ?: CaptureAction("Retry saving to Downloads", false) { state.retryTraceExport(context) }
        }
    }
}

/**
 * B13-02: start and stop a trace from anywhere, with or without glasses. The same trace keeps
 * running through connect, disconnect, background and other films until Stop.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TraceControls(modifier: Modifier = Modifier, state: GlassesCapture = GlassesCapture) {
    if (ParentalPolicy.isKids) return
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.tracing) {
                CaptureAction("Stop trace · " + captureClock(state.traceSeconds), true) { state.stopTrace("user") }
                CaptureAction(if (state.tracePaused) "Resume trace" else "Pause trace", false) { state.tracePaused = !state.tracePaused }
            } else CaptureAction("Record trace", false) { state.start(context, CaptureKind.Trace) }
        }
        Text(traceStatusLine(state.tracing, state.tracePaused, state.traceDropped, state.status), color = Color.LightGray)
    }
}

internal fun traceStatusLine(tracing: Boolean, paused: Boolean, dropped: Int, last: String): String = when {
    tracing && dropped > 0 -> "Trace is full · the oldest $dropped lines were dropped. Stop to save it now."
    tracing && paused -> "Trace paused · Resume or Stop"
    tracing -> "Recording · keeps going when glasses connect or disconnect. Stops by itself after 20 minutes."
    last.contains("race") -> last
    else -> "Start before connecting glasses to record the whole connection. No film names are saved."
}
