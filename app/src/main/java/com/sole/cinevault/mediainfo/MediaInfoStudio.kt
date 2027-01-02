package com.sole.cinevault.mediainfo

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.glasses.display.ProjectedDialog
import com.sole.cinevault.glasses.stereo.StereoEvidenceKind
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.library.filmVersion
import com.sole.cinevault.library.formatFileSize
import com.sole.cinevault.library.versionResolution
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.CineButton
import com.sole.cinevault.ui.theme.CineButtonStyle
import com.sole.cinevault.ui.theme.CineChip
import com.sole.cinevault.ui.theme.CineCloseButton
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.GelMint
import com.sole.cinevault.ui.theme.GelRose
import com.sole.cinevault.ui.theme.GelSky
import com.sole.cinevault.ui.theme.GlassSurfaceFaint
import com.sole.cinevault.ui.theme.NewsreaderFamily
import com.sole.cinevault.ui.theme.SpaceBlack
import com.sole.cinevault.ui.theme.SpaceMid
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextFaint
import com.sole.cinevault.ui.theme.TextMuted
import com.sole.cinevault.ui.theme.cineCard
import com.sole.cinevault.ui.theme.glassPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException

internal enum class InfoFilter(val label: String) { ALL("All"), UHD("4K"), HDR("HDR"), STEREO("3D"), PROBLEM("Couldn't read"), PENDING("Not read yet") }

/** [marked3d]: the library already sees this file as native 3D, or as a 3D file with an unknown layout. */
internal fun passesInfoFilter(filter: InfoFilter, record: MediaInfoRecord?, marked3d: Boolean = false): Boolean {
    val video = record?.video
    return when (filter) {
        InfoFilter.ALL -> true
        InfoFilter.UHD -> versionResolution(video?.width, video?.height) == "4K"
        InfoFilter.HDR -> video != null && rangeLabel(video) != null
        InfoFilter.STEREO -> marked3d || video?.stereo == "sbs" || video?.stereo == "tb"
        InfoFilter.PROBLEM -> record?.outcome == InspectOutcome.UNREADABLE || record?.outcome == InspectOutcome.MISSING
        InfoFilter.PENDING -> record == null || record.outcome == InspectOutcome.NOT_CHECKED
    }
}

/** Folders in the list with the files in each: (path, "Movies 214"). Two with the same name also show their parent. */
internal fun folderChoices(paths: List<String>): List<Pair<String, String>> {
    val counts = paths.map { it.substringBeforeLast('/', "") }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
    fun name(path: String) = path.substringAfterLast('/')
    val shared = counts.keys.groupingBy(::name).eachCount()
    return counts.keys.sortedBy { name(it).lowercase() }.map { path ->
        val label = if (shared.getValue(name(path)) > 1) name(path.substringBeforeLast('/')) + "/" + name(path) else name(path)
        path to "$label ${counts[path]}"
    }
}

/** B13-08: where the person was in the studio, kept while a film plays or another screen is open. */
internal class MediaInfoStudioPlace {
    var filter by mutableStateOf(InfoFilter.ALL)
    var query by mutableStateOf("")
    var folder by mutableStateOf<String?>(null)
    var picked by mutableStateOf<Set<String>>(emptySet())
    var row = 0
    var rowOffset = 0

    companion object {
        private var owner: String? = null
        private var place = MediaInfoStudioPlace()

        /** One place per profile and app session; another profile starts fresh. */
        fun forProfile(profile: String): MediaInfoStudioPlace {
            if (owner != profile) { owner = profile; place = MediaInfoStudioPlace() }
            return place
        }
    }
}

/**
 * B12-17: Media Information Studio, opened from Library tools. [videos] must already exclude
 * Secret and restricted items, so neither the scan nor an export can include them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaInfoStudioScreen(videos: List<VideoWithMetadata>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scanner = MediaInfoScanner
    LaunchedEffect(Unit) { MediaInfoStore.ensureLoaded(context) }
    val place = MediaInfoStudioPlace.forProfile(com.sole.cinevault.profiles.ProfileStore.activeProfileId())
    val list = androidx.compose.foundation.lazy.rememberLazyListState(place.row, place.rowOffset)
    androidx.compose.runtime.DisposableEffect(place) {
        onDispose { place.row = list.firstVisibleItemIndex; place.rowOffset = list.firstVisibleItemScrollOffset }
    }
    var filter by place::filter
    var query by place::query
    val folders = remember(videos) { folderChoices(videos.map { it.video.path }) }
    var folder by place::folder
    // Files, not films: a film with a 2D and a 3D copy has two rows with their own ticks.
    var picked by place::picked
    val confirmedRevision = StereoModePrefs.confirmedRevision
    val marked3d = remember(videos, confirmedRevision) {
        val confirmed = StereoModePrefs.confirmedLookup(context)
        videos.filter { v -> filmVersion(v, confirmed(v.video.path)).let { it.native3d || it.evidence.kind == StereoEvidenceKind.UNKNOWN_PACKING } }
            .map { it.video.path }.toSet()
    }
    var opened by remember { mutableStateOf<VideoWithMetadata?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val stats by remember(videos) {
        derivedStateOf { libraryStats(videos.mapNotNull { MediaInfoStore.records[it.video.path] }) }
    }
    val shown by remember(videos, filter, query, folder, marked3d) {
        derivedStateOf {
            videos.filter {
                passesInfoFilter(filter, MediaInfoStore.records[it.video.path], it.video.path in marked3d) &&
                    (folder == null || it.video.path.substringBeforeLast('/', "") == folder) &&
                    (query.isBlank() || it.title.contains(query.trim(), true) || it.video.name.contains(query.trim(), true))
            }
        }
    }
    val chosen = remember(videos, picked) { videos.filter { it.video.path in picked } }
    // Selection can survive a rescan or a visibility change. Never broaden a stale selection.
    val selectionChanged = picked.size != chosen.size

    fun export(format: MediaInfoFormat) {
        if (exporting || selectionChanged) return
        val access = InfoAccess()
        val targets = if (picked.isEmpty()) shown else chosen
        val paths = targets.map { it.video.path }
        val entries = targets.mapNotNull { v -> MediaInfoStore.records[v.video.path]?.let { v to it } }
        if (entries.isEmpty()) { message = "Nothing to export yet. Read your files first."; return }
        if (Build.VERSION.SDK_INT < 29) { message = "Saving to Downloads needs Android 10 or later."; return }
        exporting = true
        scope.launch {
            message = try {
                val exportJob = coroutineContext[kotlinx.coroutines.Job]
                val name = withContext(Dispatchers.IO) {
                    val lookup = com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedLookup(context)
                    val resolved = entries.map { (v, record) ->
                        if (!access.valid() || exportJob?.isActive != true) throw IOException()
                        if (record.localRevision != null && record.localRevision != MediaInspector.revision(v.video.path))
                            throw IOException()
                        resolveExport(v, record, lookup(v.video.path))
                    }
                    saveMediaInfo(context, format, resolved, System.currentTimeMillis()) {
                    exportJob?.isActive == true && access.valid() && visibleForInfo(context, paths)
                } }
                "Saved $name (${entries.size} files) in Downloads/CineVault/MediaInfo"
            } catch (_: IOException) {
                "Not saved: Downloads isn't available."
            } catch (_: RuntimeException) {
                "Not saved: Android refused the file."
            }
            exporting = false
        }
    }

    Box(Modifier.fillMaxSize().background(SpaceBlack), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextBright)
                    }
                    Column(Modifier.padding(start = 8.dp)) {
                        Text("Media information", color = TextBright, fontFamily = NewsreaderFamily, fontSize = CineType.Section)
                        Text("What your files really contain, read on this device", color = TextMuted, fontSize = CineType.Label)
                    }
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().cineCard(radius = 24.dp, gel = GelSky).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("${stats.read} of ${videos.size} files read · ${formatFileSize(stats.bytes)}", color = TextBright,
                        fontSize = CineType.Title, fontWeight = FontWeight.Bold)
                    if (stats.read > 0) Text(
                        listOf("4K" to stats.uhd, "HDR" to stats.hdr, "Dolby Vision" to stats.dolbyVision, "10-bit" to stats.tenBit,
                            "3D signalled" to stats.native3d, "Surround" to stats.surround, "Couldn't read" to stats.unreadable)
                            .filter { it.second > 0 }.joinToString("  ·  ") { "${it.first} ${it.second}" },
                        color = TextMuted, fontSize = CineType.Label
                    )
                    val jobs = scanner.jobs.values.groupingBy { it }.eachCount()
                    val finished = (jobs[InfoJob.DONE] ?: 0) + (jobs[InfoJob.FAILED] ?: 0)
                    if (scanner.running) {
                        LinearProgressIndicator(
                            progress = { if (scanner.jobs.isEmpty()) 0f else finished.toFloat() / scanner.jobs.size },
                            modifier = Modifier.fillMaxWidth(), color = AmberCore
                        )
                        Text(
                            when {
                                scanner.paused -> "Paused at $finished of ${scanner.jobs.size}"
                                scanner.waiting -> "Waiting until your film or capture is finished"
                                else -> "Reading: $finished of ${scanner.jobs.size} done. You can leave this page."
                            },
                            color = TextMuted, fontSize = CineType.Label
                        )
                    } else if (scanner.jobs.isNotEmpty()) Text(
                        listOf(InfoJob.DONE, InfoJob.FAILED, InfoJob.CANCELLED).mapNotNull { j -> jobs[j]?.let { "${j.label} $it" } }.joinToString("  ·  "),
                        color = TextMuted, fontSize = CineType.Label
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (scanner.running) {
                            if (scanner.paused) CineButton("Resume", onClick = scanner::resume)
                            else CineButton("Pause", onClick = scanner::pause)
                            CineButton("Stop", onClick = scanner::stop, style = CineButtonStyle.Secondary)
                        } else {
                            if (chosen.isNotEmpty()) CineButton("Read ${chosen.size} selected",
                                onClick = { message = null; scanner.start(context, chosen.map { it.video.path }, again = true, rows = chosen) })
                            CineButton("Read new and changed files",
                                onClick = { message = null; scanner.start(context, videos.map { it.video.path }, rows = videos) },
                                style = if (chosen.isEmpty()) CineButtonStyle.Primary else CineButtonStyle.Secondary)
                            if ((jobs[InfoJob.FAILED] ?: 0) > 0) CineButton("Retry failed",
                                onClick = { scanner.retryFailed(context) }, style = CineButtonStyle.Secondary)
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search title or file name", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextBright, unfocusedTextColor = TextBright,
                        focusedBorderColor = AmberCore, cursorColor = AmberCore)
                )
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoFilter.entries.forEach { f -> CineChip(f.label, filter == f, { filter = f }, gel = GelSky) }
                }
            }
            if (folders.size > 1) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { CineChip("All folders", folder == null, { folder = null }, gel = GelSky) }
                    items(folders, key = { it.first }) { (path, label) ->
                        CineChip(label, folder == path, { folder = if (folder == path) null else path }, gel = GelSky)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val visible = shown.map { it.video.path }
                    val all = visible.isNotEmpty() && picked.containsAll(visible)
                    CineChip(if (all) "Deselect these ${visible.size}" else "Select these ${visible.size}", all,
                        { picked = if (all) picked - visible.toSet() else picked + visible })
                    if (picked.isNotEmpty()) CineChip("Clear", false, { picked = emptySet() })
                    Text("${chosen.size} selected", color = TextMuted, fontSize = CineType.Label)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (selectionChanged) "Selection changed. Clear and select again." else if (chosen.isEmpty()) "Export this list (${shown.size})" else "Export selected (${chosen.size})", color = TextMuted, fontSize = CineType.Label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaInfoFormat.entries.forEach { f ->
                            CineButton(f.name, onClick = { export(f) }, style = CineButtonStyle.Quiet, enabled = !exporting && !selectionChanged)
                        }
                    }
                    message?.let { Text(it, color = GelMint, fontSize = CineType.Label) }
                }
            }
            items(shown, key = { it.video.path }) { video ->
                val path = video.video.path
                val ticked = path in picked
                Row(
                    Modifier.fillMaxWidth().glassPanel(cornerRadius = 16.dp, fill = GlassSurfaceFaint).padding(end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = ticked, onCheckedChange = { picked = if (it) picked + path else picked - path },
                        colors = CheckboxDefaults.colors(checkedColor = AmberCore, checkmarkColor = SpaceBlack),
                        modifier = Modifier.semantics { contentDescription = "Select ${video.video.name}" }
                    )
                    Column(
                        Modifier.weight(1f).clickable(role = Role.Button) { opened = video }.padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(video.title, color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(video.video.name, color = TextFaint, fontSize = CineType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(MediaInfoStore.records[path]?.let(::summaryLine) ?: "Not read yet", color = TextMuted, fontSize = CineType.Label)
                    }
                    scanner.jobs[path]?.takeIf { it != InfoJob.DONE }?.let {
                        Text(it.label, color = if (it == InfoJob.FAILED) GelRose else AmberCore, fontSize = CineType.Caption)
                    }
                }
            }
        }
    }
    opened?.let { video -> MediaInfoDialog(video.title, video.video.path, store = true, item = video) { opened = null } }
}

/**
 * Everything known about one file. [store] is false for Secret and restricted files: they
 * can be looked at from their own page, but nothing about them is stored or exported.
 */
@Composable
internal fun MediaInfoDialog(title: String, path: String, store: Boolean, item: VideoWithMetadata? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    var record by remember(path) { mutableStateOf<MediaInfoRecord?>(null) }
    LaunchedEffect(path) {
        val access = InfoAccess()
        val fresh = runInterruptible(Dispatchers.IO) {
            com.sole.cinevault.picture.rememberStyleEvidence(path, item, MediaInspector.inspect(context, path))
        }
        if (store && !access.valid()) return@LaunchedEffect
        record = fresh
        if (store) withContext(Dispatchers.IO) { MediaInfoStore.put(context, path, fresh, access) }
    }
    ProjectedDialog(onDismissRequest = onClose) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().cineCard(radius = 26.dp, gel = GelSky)
                .background(SpaceMid.copy(alpha = 0.96f)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = TextBright, fontFamily = NewsreaderFamily, fontSize = CineType.Title,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                CineCloseButton(onClick = onClose)
            }
            val known = record
            if (known == null) Text("Reading the file…", color = TextMuted, fontSize = CineType.Body)
            else Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (store && item != null && item.video.path == path) {
                    val revision = com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedRevision
                    val snapshot = remember(item, known, revision) {
                        com.sole.cinevault.picture.contentSnapshot(path, item.video.name, item, known,
                            com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedLookup(context)(path))
                    }
                    val style = snapshot.editorial
                    val choice = remember(path, known) { com.sole.cinevault.picture.PictureMemory.load(context, path)?.content }
                    Text("Library estimate · ${style.content.label} · ${style.confidence.name.lowercase()} confidence\n" +
                        "${style.source.label} · ${style.reason}\nSource layout · ${snapshot.layout?.status ?: "Unknown"}",
                        color = TextBright, fontSize = CineType.Body)
                    if (choice != null && choice != com.sole.cinevault.picture.PictureContent.AUTO)
                        Text("Saved picture choice · ${choice.label}", color = TextMuted, fontSize = CineType.Body)
                }
                infoSections(known).forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(section.title, color = GelSky, fontSize = CineType.Label, fontWeight = FontWeight.Bold)
                        section.rows.forEach { (label, value) ->
                            Row {
                                Text(label, color = TextMuted, fontSize = CineType.Label, modifier = Modifier.weight(0.4f))
                                Text(value, color = TextBright, fontSize = CineType.Label, modifier = Modifier.weight(0.6f))
                            }
                        }
                    }
                }
                if (known.outcome == InspectOutcome.NOT_CHECKED) Text(
                    "CineVault reads details only from files stored on this device.", color = TextMuted, fontSize = CineType.Label)
            }
        }
    }
}
