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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.glasses.display.ProjectedDialog
import com.sole.cinevault.library.formatFileSize
import com.sole.cinevault.library.versionResolution
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.CineButton
import com.sole.cinevault.ui.theme.CineButtonStyle
import com.sole.cinevault.ui.theme.CineChip
import com.sole.cinevault.ui.theme.CineCloseButton
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.GelMint
import com.sole.cinevault.ui.theme.GelSky
import com.sole.cinevault.ui.theme.GlassSurfaceFaint
import com.sole.cinevault.ui.theme.NewsreaderFamily
import com.sole.cinevault.ui.theme.SpaceBlack
import com.sole.cinevault.ui.theme.SpaceMid
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted
import com.sole.cinevault.ui.theme.cineCard
import com.sole.cinevault.ui.theme.glassPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException

internal enum class InfoFilter(val label: String) { ALL("All"), UHD("4K"), HDR("HDR"), STEREO("3D signalled"), PROBLEM("Couldn't read"), PENDING("Not read yet") }

internal fun passesInfoFilter(filter: InfoFilter, record: MediaInfoRecord?): Boolean {
    val video = record?.video
    return when (filter) {
        InfoFilter.ALL -> true
        InfoFilter.UHD -> versionResolution(video?.width, video?.height) == "4K"
        InfoFilter.HDR -> video != null && rangeLabel(video) != null
        InfoFilter.STEREO -> video?.stereo == "sbs" || video?.stereo == "tb"
        InfoFilter.PROBLEM -> record?.outcome == InspectOutcome.UNREADABLE || record?.outcome == InspectOutcome.MISSING
        InfoFilter.PENDING -> record == null || record.outcome == InspectOutcome.NOT_CHECKED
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
    var filter by remember { mutableStateOf(InfoFilter.ALL) }
    var opened by remember { mutableStateOf<VideoWithMetadata?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val stats by remember(videos) {
        derivedStateOf { libraryStats(videos.mapNotNull { MediaInfoStore.records[it.video.path] }) }
    }
    val shown by remember(videos, filter) {
        derivedStateOf { videos.filter { passesInfoFilter(filter, MediaInfoStore.records[it.video.path]) } }
    }

    fun export(format: MediaInfoFormat) {
        if (exporting) return
        val entries = shown.mapNotNull { v -> MediaInfoStore.records[v.video.path]?.let { ExportEntry(v.title, it) } }
        if (entries.isEmpty()) { message = "Nothing to export yet. Read your files first."; return }
        if (Build.VERSION.SDK_INT < 29) { message = "Saving to Downloads needs Android 10 or later."; return }
        exporting = true
        scope.launch {
            message = try {
                val name = withContext(Dispatchers.IO) { saveMediaInfo(context, format, entries, System.currentTimeMillis()) }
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
                    if (scanner.running) {
                        LinearProgressIndicator(
                            progress = { if (scanner.total == 0) 0f else scanner.done.toFloat() / scanner.total },
                            modifier = Modifier.fillMaxWidth(), color = AmberCore
                        )
                        Text(
                            if (scanner.waiting) "Waiting until your film or capture is finished"
                            else "Reading ${scanner.done} of ${scanner.total}. You can leave this page.",
                            color = TextMuted, fontSize = CineType.Label
                        )
                        CineButton("Stop", onClick = scanner::stop, style = CineButtonStyle.Secondary)
                    } else {
                        CineButton("Read new and changed files", onClick = { message = null; scanner.start(context, videos.map { it.video.path }) })
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoFilter.entries.forEach { f -> CineChip(f.label, filter == f, { filter = f }, gel = GelSky) }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export this list", color = TextMuted, fontSize = CineType.Label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaInfoFormat.entries.forEach { f ->
                            CineButton(f.name, onClick = { export(f) }, style = CineButtonStyle.Quiet, enabled = !exporting)
                        }
                    }
                    message?.let { Text(it, color = GelMint, fontSize = CineType.Label) }
                }
            }
            items(shown, key = { it.video.path }) { video ->
                Column(
                    Modifier.fillMaxWidth().glassPanel(cornerRadius = 16.dp, fill = GlassSurfaceFaint)
                        .clickable(role = Role.Button) { opened = video }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(video.title, color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(MediaInfoStore.records[video.video.path]?.let(::summaryLine) ?: "Not read yet", color = TextMuted, fontSize = CineType.Label)
                }
            }
        }
    }
    opened?.let { video -> MediaInfoDialog(video.title, video.video.path, store = true) { opened = null } }
}

/**
 * Everything known about one file. [store] is false for Secret and restricted files: they
 * can be looked at from their own page, but nothing about them is stored or exported.
 */
@Composable
internal fun MediaInfoDialog(title: String, path: String, store: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var record by remember(path) { mutableStateOf<MediaInfoRecord?>(null) }
    LaunchedEffect(path) {
        val fresh = runInterruptible(Dispatchers.IO) { MediaInspector.inspect(context, path) }
        record = fresh
        if (store) MediaInfoStore.put(context, path, fresh)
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
