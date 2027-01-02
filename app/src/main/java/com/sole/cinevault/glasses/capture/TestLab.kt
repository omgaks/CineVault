package com.sole.cinevault.glasses.capture

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import com.sole.cinevault.CineVaultPlayerHolder
import com.sole.cinevault.library.*
import com.sole.cinevault.mediainfo.MediaInspector
import com.sole.cinevault.picture.PictureEnhanceRegistry
import com.sole.cinevault.profiles.*
import kotlinx.coroutines.*
import java.util.UUID
import java.util.zip.ZipOutputStream

private suspend fun publicRevision(context: Context, path: String) = withContext(Dispatchers.IO) {
    val item = loadLibraryCache(context)?.videos?.singleOrNull { it.video.path == path }
    if (item == null || isRestrictedFolderItem(item) ||
        isSecretItem(item, loadSecretVideoPaths(context), loadSecretFolderPaths(context))) null
    else MediaInspector.revision(path)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun TestLab() {
    if (ParentalPolicy.isKids) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var probing by remember { mutableStateOf(false) }
    var trialTier by remember { mutableStateOf<com.sole.cinevault.picture.stereo.StereoTier?>(null) }
    var trial by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf(LabPlan.presets.first().second) }
    var consent by remember(plan) { mutableStateOf(false) }
    var evidence by remember { mutableStateOf<LabEvidence?>(null) }
    var allowComparison by remember(plan) { mutableStateOf(false) }
    var comparison by remember { mutableStateOf<LabComparison?>(null) }
    DisposableEffect(comparison) {
        val owned = comparison
        onDispose { owned?.discard() }
    }
    var sustained by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var sampleNow by remember { mutableStateOf<LabSample?>(null) }
    var runTime by remember { mutableStateOf(0L) }
    var restoration by remember { mutableStateOf("not requested") }
    var run by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Choose a test, then press Start.") }
    var paused by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf<Job?>(null) }
    val observations = remember { mutableStateMapOf<String, String>() }
    var verdict by remember { mutableStateOf("PENDING") }
    val results = remember { mutableStateMapOf<String, String>() }
    val picture = remember { linkedMapOf<String, Map<String, String>>() }
    val telemetry = remember { mutableListOf<LabSample>() }
    val offsets = remember { mutableMapOf<String, Long>() }
    var valid by remember { mutableStateOf({ false }) }
    val owner = ProfileStore.activeProfileId()
    val prefs = remember(owner) { context.getSharedPreferences("private_lab_refs", Context.MODE_PRIVATE) }
    val historyKey = "runs:$owner:${plan.reference}"
    var history by remember(historyKey) { mutableStateOf(prefs.getString(historyKey, "").orEmpty()) }
    var keys by remember(owner) { mutableStateOf(prefs.getStringSet(owner, emptySet()).orEmpty().toSet()) }
    val references = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { LabReferences.read(it) }
                }
                check(owner == ProfileStore.activeProfileId() && !ParentalPolicy.isKids)
                prefs.edit().putStringSet(owner, imported).apply()
                keys = imported
                status = "Test film list opened. Play one of its films, then start."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "That file is not a test film list. Nothing changed." }
        }
    }
    var binding by remember(owner, plan) { mutableStateOf(false) }
    var ready by remember(owner, plan) { mutableStateOf(false) }
    val exportPlan = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val document = plan.json()
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(document.toByteArray()) }
                }
                status = "Plan saved"
            } catch (e: java.io.IOException) { status = "Cannot save plan" }
            catch (e: SecurityException) { status = "Destination unavailable" }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                plan = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { LabPlan.read(it) }
                }
                status = "Plan opened. Press Start when the film is playing."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "That file is not a test plan. Nothing changed." }
        }
    }
    fun exportReport(uri: android.net.Uri?) {
        if (run.isNotEmpty() && valid()) {
            val snapshot = results.toMap()
            val samples = telemetry.toList()
            val processing = picture.toMap()
            val times = offsets.toMap()
            val chosen = plan
            val answer = verdict
            val id = run
            val time = runTime
            val restored = restoration
            val frames = comparison
            val files = evidence
            val authorized = valid
            scope.launch {
                try {
                    val write: (java.io.OutputStream) -> Unit = { output ->
                        ZipOutputStream(output).use {
                            it.labReport(id, snapshot, answer, com.sole.cinevault.BuildConfig.BUILD_SHA, chosen, times, samples,
                                com.sole.cinevault.glasses.GlassesTrace.build.substringBefore(" session="), time, restored, files != null, processing, files?.packed == true)
                            frames?.append(it, authorized)
                            files?.append(it, GlassesCapture.directory(context), authorized)
                        }
                    }
                    withContext(Dispatchers.IO) {
                        check(authorized())
                        if (uri != null) checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use(write)
                        else if (android.os.Build.VERSION.SDK_INT >= 29) writePendingDownload(context,
                            "CineVault-Lab-$id.zip", "application/zip", "Download/CineVault/TestLab") {
                            write(it)
                            check(authorized())
                        }
                    }
                    status = "Report saved"
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { status = "Export failed. Check free space and try again." }
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) exportReport(it)
    }
    val selecting = active == null && run.isEmpty()
    val sourceNow = GlassesCapture.source
    val itemNow = sourceNow?.player?.currentMediaItem
    val visibleRevision = secretVisibilityRevision.get()
    val title by key(sourceNow, itemNow, owner, visibleRevision) {
        produceState<String?>(null) {
            if (sourceNow == null || itemNow == null || itemNow.localConfiguration?.uri?.path != sourceNow.path)
                return@produceState
            val verified = try {
                publicRevision(context, sourceNow.path) != null
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { false } // No label if the profile index is unavailable.
            if (verified && sourceNow.player === CineVaultPlayerHolder.currentPlayer &&
                sourceNow.player.currentMediaItem === itemNow && ProfileStore.activeProfileId() == owner &&
                visibleRevision == secretVisibilityRevision.get() && !ParentalPolicy.isKids)
                value = itemNow.mediaMetadata.title?.toString()
        }
    }
    val begin: () -> Unit = {
            ready = false
            offsets.clear()
            telemetry.clear(); picture.clear()
            sampleNow = null
            val started = android.os.SystemClock.elapsedRealtime()
            val requestedTier = trialTier
            trialTier = null
            val compareNow = allowComparison && "picture.rebuild" in plan.steps
            comparison = null
            allowComparison = false
            val recordNow = consent && "capture.eligible" in plan.steps
            evidence = null
            consent = false
            val authorizedTrial = trial
            trial = false
            paused = false
            observations.clear()
            verdict = "PENDING"
            val profile = ProfileStore.activeProfileId()
            val visibility = secretVisibilityRevision.get()
            valid = { !ParentalPolicy.isKids && profile == ProfileStore.activeProfileId() &&
                visibility == secretVisibilityRevision.get() }
            runTime = System.currentTimeMillis()
            restoration = "not requested"
            run = UUID.randomUUID().toString()
            status = "session.preflight"
            active = scope.launch(start = CoroutineStart.LAZY) {
                var restorePosition: (() -> Boolean)? = null
                var monitor: Job? = null
                try {
                    val player = checkNotNull(CineVaultPlayerHolder.currentPlayer)
                    val item = checkNotNull(player.currentMediaItem)
                    val uri = checkNotNull(item.localConfiguration).uri
                    check(uri.scheme == "file" || uri.scheme == null)
                    val path = checkNotNull(uri.path)
                    val revision = checkNotNull(publicRevision(context, path))
                    if (plan.reference != null) {
                        check(prefs.getString("ref:$owner:${plan.reference}", null) == revisionHint(path, revision))
                    } else if (keys.isNotEmpty()) {
                        val hints = keys
                        check(withContext(Dispatchers.IO) { LabReferences.matches(java.io.File(path), hints) })
                    }
                    fun current() = valid() && player === CineVaultPlayerHolder.currentPlayer &&
                        player.currentMediaItem === item && CineVaultPlayerHolder.transport?.remote != true
                    check(current())
                    val external = GlassesCapture.source?.takeIf { !it.localScreen && it.player === player && it.path == path }
                    if (plan.reference != null) {
                        val dual = com.sole.cinevault.glasses.display.GlassesDisplay3d.active
                        check(if (plan.setup == "local") external == null else
                            external?.view?.display?.isValid == true && dual == (plan.setup == "external3d"))
                    }
                    fun snapshotPicture(phase: String) {
                        val ctl = PictureEnhanceRegistry.current?.takeIf { current() && it.ownsPlayer(player) } ?: return
                        picture[phase] = ctl.lookReport() + ctl.rebuildState().report().mapKeys { "rebuild." + it.key } +
                            mapOf("enabled" to ctl.isActive.toString(), "positionMs" to player.currentPosition.toString())
                    }
                    snapshotPicture("start")
                    monitor = launch {
                        val power = context.getSystemService(android.os.PowerManager::class.java)
                        var epoch = 0
                        var previous: Any? = null
                        while (current() && telemetry.size < 240) {
                            if (probing) { delay(250); continue }
                            val counters = player.videoDecoderCounters
                            if (previous !== counters) epoch++
                            previous = counters
                            counters?.ensureUpdated()
                            val ctl = PictureEnhanceRegistry.current?.takeIf { it.ownsPlayer(player) }
                            val rebuild = ctl?.rebuildState()
                            val size = player.videoSize
                            val thermal = if (android.os.Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus else null
                            telemetry.add(LabSample(android.os.SystemClock.elapsedRealtime() - started,
                                player.currentPosition, player.playbackState, player.isPlaying, epoch,
                                counters?.renderedOutputBufferCount, counters?.droppedBufferCount, thermal,
                                size.width, size.height, ctl?.isActive, rebuild?.requested, rebuild?.effective,
                                rebuild?.generation, rebuild?.frames, rebuild?.playback?.lastFrameTimeUs, rebuild?.gpuFrameMs,
                                rebuild?.tier?.name, rebuild?.benchmarkTier?.name, rebuild?.temporary,
                                rebuild?.let { it.requestedTier?.name ?: if (it.requested) "adaptive" else "off" },
                                rebuild?.let { it.stopped ?: it.reason }))
                            sampleNow = telemetry.last()
                            delay(500)
                        }
                    }
                    offsets["session.preflight"] = android.os.SystemClock.elapsedRealtime() - started
                    results["session.preflight"] = "PASS · authorized local playback"
                    for (step in plan.steps.drop(1).dropLast(1)) {
                        status = step
                        while (paused) delay(100)
                        check(current())
                        val source = GlassesCapture.source?.takeIf { it.player === player && it.path == path }
                        results[step] = when (step) {
                            "stereo.format" -> {
                                val layout = com.sole.cinevault.glasses.stereo.StereoModePrefs
                                val hud = com.sole.cinevault.glasses.display.ExternalPlayerHudState
                                if (!layout.owns(path) || source == null || source.localScreen || layout.evidence == null)
                                    "BLOCKED · wait for external movie layout"
                                else {
                                    picture["layout"] = mapOf(
                                        "choice" to layout.packing.name, "global" to layout.choice.name,
                                        "evidence" to layout.evidence?.kind.toString(),
                                        "confirmedHalf" to layout.confirmsHalfSbs(path).toString(),
                                        "generation" to layout.confirmedRevision.toString(),
                                        "effective" to hud.sourceMode.toString(),
                                        "hardwareStereo" to com.sole.cinevault.glasses.display.GlassesDisplay3d.active.toString(),
                                        "reconfirm" to layout.needsReconfirmation.toString())
                                    "OBSERVED · ${layout.packing.label} → ${hud.sourceMode} · inspect both eyes"
                                }
                            }
                            "playback.cycle" -> playbackCycle(player, plan, { restorePosition = it }, ::current)
                            "audio.route" -> com.sole.cinevault.glasses.audio.RoutedOutput.device?.let {
                                "PASS · Android route type ${it.type}"
                            } ?: "BLOCKED · route not reported"
                            "subtitle.tracks" -> {
                                val tracks = player.currentTracks.groups.filter { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }
                                if (tracks.isEmpty()) "SKIP · no text groups"
                                else "PASS · groups=${tracks.size} selected=${tracks.count { it.isSelected }}"
                            }
                            "picture.compare" -> {
                                val ctl = PictureEnhanceRegistry.current?.takeIf { it.ownsPlayer(player) && it.isActive && !it.comparing }
                                if (ctl == null) "BLOCKED · enable Picture first" else try {
                                    ctl.holdCompare(true)
                                    delay(500)
                                    check(current() && ctl === PictureEnhanceRegistry.current)
                                    if (ctl.comparing) "OBSERVED · controller switch only, no image comparison" else "FAIL · comparison inactive"
                                } finally {
                                    if (ctl === PictureEnhanceRegistry.current) ctl.holdCompare(false)
                                }
                            }
                            "player.ready" -> if (player.playbackState == Player.STATE_READY) "PASS · READY" else "BLOCKED · waiting"
                            "player.advance", "video.frames" -> {
                                val counters = player.videoDecoderCounters
                                counters?.ensureUpdated()
                                val before = counters?.renderedOutputBufferCount
                                val position = player.currentPosition
                                if (!player.isPlaying) "BLOCKED · paused or buffering" else {
                                    delay(1200)
                                    check(current())
                                    counters?.ensureUpdated()
                                    val elapsed = player.currentPosition - position
                                    when {
                                        paused || !player.isPlaying -> "SKIP · interrupted"
                                        step == "player.advance" -> if (elapsed in 1L..5000L) "PASS · +$elapsed ms" else "FAIL · discontinuity"
                                        counters == null || before == null || player.videoDecoderCounters !== counters -> "BLOCKED · counters unavailable"
                                        counters.renderedOutputBufferCount - before >= plan.minFrames -> "PASS · +${counters.renderedOutputBufferCount - before} buffers"
                                        else -> "FAIL · below frame threshold"
                                    }
                                }
                            }
                            "display.external" -> if (source != null && source.view.display?.isValid == true &&
                                (source.view.display?.displayId ?: 0) != 0 && source.view.holder.surface.isValid) "PASS · external surface" else "BLOCKED · external surface unavailable"
                            "capture.eligible" -> when {
                                source?.filmEligible() != true -> "BLOCKED · no eligible film surface"
                                !recordNow -> "SKIP · eligible only, recording not authorized"
                                else -> {
                                    val owned = LabEvidence()
                                    val outcome = recordEvidence(context, source, owned, ::current)
                                    picture["capture"] = mapOf("eligible" to "true", "still" to (owned.still != null).toString(),
                                        "finalized" to (owned.video != null).toString(), "decodedAV" to "not verified")
                                    if (outcome.startsWith("PASS")) evidence = owned
                                    outcome
                                }
                            }
                            "picture.rebuild" -> {
                                val controller = PictureEnhanceRegistry.current?.takeIf { it.ownsPlayer(player) }
                                val layout = com.sole.cinevault.glasses.stereo.StereoModePrefs
                                val ordinary = layout.owns(path) && (layout.packing == com.sole.cinevault.glasses.stereo.PackingChoice.MONO ||
                                    (layout.autoSelected && layout.evidence?.kind == com.sole.cinevault.glasses.stereo.StereoEvidenceKind.ORDINARY_2D))
                                if (plan == LabPlan.presets.last().second && ordinary && !authorizedTrial && !compareNow)
                                    "N/A · ordinary 2D source"
                                else if (controller == null) "BLOCKED · no matching picture owner" else {
                                    val token = Any()
                                    try {
                                        if (authorizedTrial && player.isPlaying) {
                                            controller.startRebuildTrial(token, requestedTier)
                                            val admission = controller.rebuildState()
                                            if (admission.temporary && admission.stopped == null &&
                                                admission.reason == com.sole.cinevault.picture.stereo.StereoRebuildPolicy.PAUSE) {
                                                if (GlassesCapture.active == null) {
                                                    status = "Testing graphics with movie paused"
                                                    probing = true
                                                    try {
                                                        withLabPause(player, {
                                                            current() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                                                                controller === PictureEnhanceRegistry.current
                                                        }) {
                                                            withTimeoutOrNull(15_000) {
                                                                while (controller.rebuildState().let { state ->
                                                                    state.temporary && state.stopped == null && !state.effective &&
                                                                        state.deviceCheck in setOf(
                                                                            com.sole.cinevault.picture.stereo.StereoDeviceCheck.NOT_CHECKED,
                                                                            com.sole.cinevault.picture.stereo.StereoDeviceCheck.CHECKING)
                                                                } && !paused && !player.playWhenReady && current()) delay(150)
                                                            }
                                                        }
                                                    } finally {
                                                        probing = false
                                                        status = step
                                                    }
                                                }
                                            }
                                            val deadline = android.os.SystemClock.elapsedRealtime() + 8000
                                            while (android.os.SystemClock.elapsedRealtime() < deadline && !paused) {
                                                check(current() && controller === PictureEnhanceRegistry.current)
                                                val sample = controller.rebuildState()
                                                if (!sample.requested || sample.stopped != null ||
                                                    (sample.effective && player.isPlaying && sample.frames > 0)) break
                                                delay(200)
                                            }
                                        }
                                        val before = controller.rebuildState()
                                        if (before.effective && player.isPlaying) {
                                            val until = android.os.SystemClock.elapsedRealtime() + if (sustained) 60_000L else 1200L
                                            val clock = com.sole.cinevault.picture.LiveGpuTiming
                                            val measure = sustained && !clock.wanted
                                            if (measure) clock.start()
                                            try {
                                                while (android.os.SystemClock.elapsedRealtime() < until && !paused && player.isPlaying) {
                                                    check(current() && controller === PictureEnhanceRegistry.current)
                                                    if (!controller.rebuildState().effective) break
                                                    delay(200)
                                                }
                                            } finally {
                                                if (measure) {
                                                    clock.stop()
                                                    picture["gpu"] = clock.report()
                                                }
                                            }
                                        }
                                        check(current() && controller === PictureEnhanceRegistry.current)
                                        snapshotPicture("trial")
                                        val after = controller.rebuildState()
                                        val result = when {
                                            authorizedTrial && !after.effective && after.reason == com.sole.cinevault.picture.stereo.StereoRebuildPolicy.PAUSE &&
                                                GlassesCapture.active != null -> "BLOCKED · finish recording before GPU test"
                                            authorizedTrial && (!after.temporary || (requestedTier != null && after.tier != requestedTier)) ->
                                                "BLOCKED · requested trial not installed · ${after.reason}"
                                            authorizedTrial && !after.requested -> "BLOCKED · requires playing local confirmed Half SBS"
                                            after.effective && (paused || !player.isPlaying) -> "SKIP · playback interrupted"
                                            else -> after.labResult(before)
                                        }
                                        if (compareNow) {
                                            val images = LabComparison(context.cacheDir, run)
                                            val tier = after.tier
                                            val generation = com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedRevision
                                            suspend fun permitted(): Boolean {
                                                if (source == null || !source.allowed(context) || publicRevision(context, path) != revision) return false
                                                val state = controller.rebuildState()
                                                return current() && controller === PictureEnhanceRegistry.current && controller.isActive &&
                                                    source === GlassesCapture.source && source.valid() && source.filmEligible() &&
                                                    GlassesCapture.active == null && state.effective && state.tier == tier && state.stopped == null &&
                                                    com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedRevision == generation &&
                                                    com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmsHalfSbs(path)
                                            }
                                            results["comparison.images"] = try {
                                                check(tier != null && after.frames > before.frames && permitted())
                                                val record = images.render(path, player.currentPosition * 1000L, controller.comparisonLook(), tier, ::permitted)
                                                check(permitted())
                                                picture["comparison"] = record
                                                comparison = images
                                                "OBSERVED · five PNGs from one RGB frame · visual review pending"
                                            } catch (e: CancellationException) { throw e }
                                            catch (_: Exception) { "BLOCKED · check active Half SBS, Picture, SDR, memory and free space" }
                                            finally { if (comparison !== images) images.discard() }
                                        }
                                        "$result · Isolated synthetic GPU probe ms=${after.gpuFrameMs ?: "unavailable"} · guard=${after.stopped ?: "none"} · ${controller.rebuildMetrics()}"
                                    } finally {
                                        controller.endRebuildTrial(token)
                                    }
                                }
                            }
                            "picture.active" -> if (PictureEnhanceRegistry.current?.let { it.ownsPlayer(player) && it.isActive } == true) "OBSERVED · enabled, GPU processing unverified" else "SKIP · inactive"
                            else -> error("Unsupported step")
                        }
                        offsets[step] = android.os.SystemClock.elapsedRealtime() - started
                    }
                    while (paused) delay(100)
                    check(publicRevision(context, path) == revision && current())
                    snapshotPicture("end")
                    if (plan.reference != null) {
                        check(prefs.getString("ref:$owner:${plan.reference}", null) == revisionHint(path, revision))
                        val dimensions = player.videoSize
                        history = labHistory(history, System.currentTimeMillis(), plan.fingerprint(),
                            dimensions.width, dimensions.height, results.values)
                        prefs.edit().putString(historyKey, history).apply()
                    }
                    status = "The checks are finished."
                } catch (e: CancellationException) {
                    status = "Cancelled"
                    throw e
                } catch (_: Exception) {
                    telemetry.clear(); picture.clear()
                    offsets.clear()
                    results.clear()
                    status = "The test could not run. Play a film stored on this device, then try again."
                } finally {
                    monitor?.cancel()
                    restorePosition?.let { restore ->
                        restoration = try {
                            if (restore()) "seek requested, not verified" else "skipped, ownership changed or player error"
                        } catch (_: IllegalStateException) { "player unavailable" }
                    }
                    for (step in plan.steps.dropLast(1)) if (step !in results)
                        results[step] = if (isActive) "BLOCKED" else "CANCELLED"
                    active = null
                }
            }
            active?.start()
    }
    DisposableEffect(run.isNotEmpty() || active != null) {
        GlassesCapture.labBusy = run.isNotEmpty() || active != null
        onDispose { GlassesCapture.labBusy = false }
    }
    val stepAccent = com.sole.cinevault.LumenSky
    val label = LabPlan.presets.firstOrNull { it.second == plan }?.first ?: plan.reference ?: "Imported plan"
    var engineer by remember { mutableStateOf(false) }

    if (selecting) {
        // B12-16: say where the film is and what suits it, without choosing for the person.
        title?.takeIf { owner == ProfileStore.activeProfileId() && visibleRevision == secretVisibilityRevision.get() }?.let {
            Text(it, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontSize = 14.sp)
        }
        val suggested = sourceNow?.let {
            val stereo = !it.localScreen && com.sole.cinevault.glasses.display.GlassesDisplay3d.active
            when {
                stereo -> "Picture Quality"
                !it.localScreen -> "Playback & Glasses"
                it.filmEligible() -> "Capture Studio"
                else -> "Audio Studio"
            }
        }
        Text(if (sourceNow == null) "Play a film first, then choose a test." else status, color = Color.LightGray, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        val icons = listOf(Icons.Rounded.PlayCircle, Icons.Rounded.Palette, Icons.Rounded.VolumeUp,
            Icons.Rounded.Subtitles, Icons.Rounded.Videocam, Icons.Rounded.Verified)
        LabPlan.presets.withIndex().chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (index, preset) ->
                    LabCard(preset.first, when {
                        preset.first == suggested -> "Suggested now"
                        else -> "${preset.second.steps.size - 1} checks"
                    }, icons[index], plan == preset.second, selecting && !binding, Modifier.weight(1f)) {
                        plan = preset.second; trial = false; trialTier = null
                    }
                }
            }
        }
        plan.reference?.let { slot ->
            Text("$slot · needs ${when (plan.setup) { "local" -> "this screen"; "external2d" -> "glasses in 2D"; else -> "glasses in 3D" }}", fontSize = 13.sp)
            com.sole.cinevault.LumenOptionRow(if (ready) "Setup confirmed" else "Confirm the setup", ready, stepAccent) { ready = !ready }
        }
        com.sole.cinevault.LumenActionButton("Start · $label", com.sole.cinevault.LumenGold,
            enabled = !binding && (plan.reference == null || ready), onClick = begin)
        TextButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = { advanced = !advanced }) {
            Text(if (advanced) "Fewer options" else "More options", color = Color.White)
        }
        if (advanced) {
            if ("capture.eligible" in plan.steps && android.os.Build.VERSION.SDK_INT >= 29)
                LabSwitch("Record a 5 second sample", "Video with sound and one picture, kept private and added to the report", consent) { consent = it }
            if ("picture.rebuild" in plan.steps) {
                LabSwitch("Five-picture comparison", "The same frame five ways, for a 3D film with Picture Studio on", allowComparison) { allowComparison = it }
                LabSwitch("Watch for 60 seconds", "Instead of a short look", sustained) { sustained = it }
                LabSwitch("StereoVision trial", "Turns it on for this test only. Half SBS films; pauses briefly first", trial) { trial = it }
                if (trial) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf(null) + com.sole.cinevault.picture.stereo.StereoTier.entries).forEach { tier ->
                        com.sole.cinevault.LumenChip(tier?.label ?: "Adaptive", trialTier == tier, stepAccent, Modifier.weight(1f)) { trialTier = tier }
                    }
                }
            }
            plan.reference?.let { slot ->
                com.sole.cinevault.LumenOptionRow("Use this film for $slot", false, stepAccent) { if (!binding) {
                binding = true
                ready = false
                val player = CineVaultPlayerHolder.currentPlayer
                val item = player?.currentMediaItem
                scope.launch {
                    try {
                        val uri = checkNotNull(item?.localConfiguration).uri
                        check(uri.scheme == null || uri.scheme == "file")
                        val path = checkNotNull(uri.path)
                        val rev = checkNotNull(publicRevision(context, path))
                        check(owner == ProfileStore.activeProfileId() && !ParentalPolicy.isKids &&
                            player === CineVaultPlayerHolder.currentPlayer && player?.currentMediaItem === item)
                        val key = "ref:$owner:$slot"
                        val hint = revisionHint(path, rev)
                        if (prefs.getString(key, null) != hint) {
                            prefs.edit().putString(key, hint).remove(historyKey).apply()
                            history = ""
                        }
                        status = "$slot now uses this film"
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { status = "Open a film from this device first" }
                    finally { binding = false }
                }
                } }
                if (history.isNotEmpty()) {
                    com.sole.cinevault.LumenSectionLabel("Past results", stepAccent)
                    history.lines().forEach { row ->
                        val stamp = row.substringBefore(" ·").toLongOrNull()
                        if (stamp != null) Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(stamp)) +
                            " · " + row.substringAfter(" · "), fontSize = 12.sp, color = Color.LightGray)
                    }
                    com.sole.cinevault.LumenOptionRow("Clear past results", false, stepAccent) {
                        prefs.edit().remove(historyKey).apply()
                        history = ""
                    }
                }
            }
            com.sole.cinevault.LumenSectionLabel("Plans and test films", stepAccent)
            com.sole.cinevault.LumenOptionRow("Open a test plan", false, stepAccent) { load.launch(arrayOf("*/*")) }
            com.sole.cinevault.LumenOptionRow("Save this plan", false, stepAccent) { exportPlan.launch("CineVault.cvtest") }
            com.sole.cinevault.LumenOptionRow("Open a test film list", false, stepAccent,
                if (keys.isEmpty()) null else "${keys.size} films") { references.launch(arrayOf("*/*")) }
            if (keys.isNotEmpty()) com.sole.cinevault.LumenOptionRow("Forget the list", false, stepAccent, "Any film is fine") {
                prefs.edit().remove(owner).apply()
                keys = emptySet()
            }
        }
    } else {
        val running = active != null
        val waiting = if (!running && valid() && results["session.preflight"]?.startsWith("PASS") == true &&
            "CANCELLED" !in results.values) nextLabQuestion(observations) else null
        when {
            running -> {
                Text(if (probing) "Checking the graphics, film paused for a moment" else if (paused) "Paused" else "Checking: " + labStepName(status),
                    fontSize = 15.sp, color = Color.White)
                LinearProgressIndicator(progress = { results.size.toFloat() / plan.steps.size },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = com.sole.cinevault.LumenGold, trackColor = Color.White.copy(alpha = .15f))
                if (!probing && valid() && "audio.route" in plan.steps && sourceNow != null && "picture.rebuild" !in plan.steps) LabWave(sourceNow)
            }
            waiting != null -> {
                Text("Question ${observations.size + 1} of ${labQuestions.size}", color = Color.LightGray, fontSize = 12.sp)
                Text(labQuestions.getValue(waiting), fontSize = 18.sp, lineHeight = 23.sp, modifier = Modifier.padding(vertical = 10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("Good", "PASS", Icons.Rounded.ThumbUp), Triple("Problem", "FAIL", Icons.Rounded.ThumbDown),
                        Triple("Not sure", "SKIP", Icons.AutoMirrored.Rounded.HelpOutline)).forEach { (word, answer, icon) ->
                        LabCard(word, null, icon, false, true, Modifier.weight(1f)) {
                            observations[waiting] = answer
                            verdict = humanVerdict(observations)
                            results["checkpoint.manual"] = "Human · $verdict"
                            picture["humanChecks"] = labObservations.keys.associateWith { observations[it] ?: "PENDING" }
                        }
                    }
                }
            }
            else -> {
                Text(if (results["session.preflight"]?.startsWith("PASS") != true) status else labSummary(results, verdict), fontSize = 16.sp)
                if (status == "Report saved" || status.startsWith("Export failed")) Text(status, color = com.sole.cinevault.LumenGold, fontSize = 13.sp)
            }
        }
        if (waiting == null) Column(Modifier.padding(vertical = 8.dp)) {
            for (step in plan.steps) if (running || step != "checkpoint.manual") LabStepRow(step, results[step])
        }
        if (running) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.sole.cinevault.LumenActionButton(if (paused) "Resume" else "Pause after this", stepAccent, Modifier.weight(1f)) { paused = !paused }
            com.sole.cinevault.LumenActionButton("Stop", com.sole.cinevault.LumenRose, Modifier.weight(1f)) { active?.cancel() }
        } else if (waiting == null) {
            if (valid()) com.sole.cinevault.LumenActionButton(
                if (comparison != null || evidence != null) "Save report with pictures" else "Save report", com.sole.cinevault.LumenGold) {
                if (android.os.Build.VERSION.SDK_INT >= 29) exportReport(null)
                else save.launch("CineVault-Lab-$run.zip")
            }
            if (valid()) Text(if (comparison != null || evidence != null)
                "Goes to Downloads and includes pictures or sound from your film. Share it only with people you trust."
                else "Goes to Downloads, without film names.", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
            com.sole.cinevault.LumenActionButton("Done", stepAccent) {
                results.clear(); run = ""; comparison = null; evidence = null; sampleNow = null; consent = false
                status = "Choose a test, then press Start."
            }
        }
        TextButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = { engineer = !engineer }) {
            Text(if (engineer) "Hide engineer details" else "For the engineers", color = Color.White)
        }
        if (engineer) {
            sampleNow?.let { live ->
                Text("${live.width}×${live.height} · ${live.position} ms · drops ${live.dropped ?: "?"}", fontSize = 12.sp)
                Text("Rebuilt ${live.reconstructed ?: "?"} · ${live.tier ?: "off"} · thermal ${live.thermal ?: "?"}", fontSize = 12.sp)
            }
            for (step in plan.steps) Text("$step   ${results[step] ?: "PENDING"}", fontSize = 12.sp, color = Color.LightGray)
            results["comparison.images"]?.let { Text(it, fontSize = 12.sp, color = Color.LightGray) }
            Text("Sound output and track checks do not measure how it sounds.", fontSize = 12.sp, color = Color.LightGray)
        }
    }
}

/** A choice with a picture; used for the tests and for the answers. */
@Composable
private fun LabCard(title: String, note: String?, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean,
                    enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = if (selected) com.sole.cinevault.LumenGold else com.sole.cinevault.LumenSky
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 84.dp), color = accent.copy(alpha = if (selected) .22f else .08f),
        contentColor = Color.White, shape = com.sole.cinevault.LumenCardShape,
        border = androidx.compose.foundation.BorderStroke(1.3.dp, accent.copy(alpha = if (selected) 1f else .5f))) {
        Column(Modifier.padding(8.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, fontSize = 13.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (note != null) Text(note, fontSize = 12.sp, color = Color.LightGray, maxLines = 1)
        }
    }
}

@Composable
private fun LabSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 13.sp, color = Color.White)
            Text(detail, fontSize = 12.sp, lineHeight = 15.sp, color = Color.LightGray)
        }
        com.sole.cinevault.LumenSwitch(checked, onChange)
    }
}

@Composable
private fun LabStepRow(step: String, result: String?) {
    val (icon, tint, word) = when (labOutcome(result)) {
        LabOutcome.GOOD -> Triple(Icons.Rounded.CheckCircle, com.sole.cinevault.LumenMint, "Good")
        LabOutcome.PROBLEM -> Triple(Icons.Rounded.Error, com.sole.cinevault.LumenRose, "Problem")
        LabOutcome.NOT_TESTED -> Triple(Icons.Rounded.RemoveCircleOutline, Color.LightGray, "Not tested")
        LabOutcome.WAITING -> Triple(Icons.Rounded.RadioButtonUnchecked, Color.Gray, "")
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(labStepName(step), fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
        Text(word, fontSize = 12.sp, color = tint)
    }
}

internal fun revisionHint(path: String, revision: String) =
    java.security.MessageDigest.getInstance("SHA-256").digest("$path\u0000$revision".toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

/** No remote transport, playlist changes or unbounded waits. Do not resume after a user pause. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun playbackCycle(
    player: androidx.media3.exoplayer.ExoPlayer, plan: LabPlan,
    deferRestore: ((() -> Boolean) -> Unit)? = null, current: () -> Boolean,
): String {
    val start = player.currentPosition
    val target = plan.positionMs
    if (!player.isCurrentMediaItemSeekable || player.isPlayingAd ||
        player.duration < maxOf(start, target) + 15_000 || !player.isPlaying)
        return "BLOCKED · needs playing seekable film away from end"
    var deferred = false
    var pausedByLab = true
    try {
        player.pause()
        if (player.playWhenReady || !current()) return "FAIL · pause"
        player.seekTo(target)
        val observed = withTimeoutOrNull(plan.timeoutMs) {
            while (current() && !player.playWhenReady && player.playerError == null &&
                (player.playbackState != Player.STATE_READY || kotlin.math.abs(player.currentPosition - target) > 500))
                delay(50)
            check(current() && !player.playWhenReady && player.playerError == null)
            pausedByLab = false
            player.play()
            val before = player.currentPosition
            while (current() && player.playWhenReady && player.playerError == null && player.currentPosition <= before)
                delay(50)
            current() && player.isPlaying && player.currentPosition > before
        }
        if (observed == true && deferRestore != null) {
            deferRestore {
                val allowed = current() && player.playerError == null
                if (allowed) player.seekTo(start)
                allowed
            }
            deferred = true
        }
        return if (observed == true) "PASS · advanced after seek" else "FAIL · seek/resume timeout"
    } finally {
        if (!deferred && current()) {
            player.seekTo(start)
            if (pausedByLab && player.playbackSuppressionReason == 0 && player.playerError == null) player.play()
        }
    }
}

/** Own only the transition we make. A later play/pause sequence transfers intent to the user. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun withLabPause(player: androidx.media3.exoplayer.ExoPlayer,
                                  current: () -> Boolean, measure: suspend () -> Unit) {
    if (!current() || !player.isPlaying || player.isPlayingAd) return
    val item = player.currentMediaItem ?: return
    player.pause()
    if (player.playWhenReady) return
    var changed = false
    val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { changed = true }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) changed = true
        }
    }
    player.addListener(listener)
    try {
        if (current() && item === player.currentMediaItem) measure()
    } finally {
        player.removeListener(listener)
        if (!changed && current() && item === player.currentMediaItem && !player.playWhenReady &&
            player.playerError == null && player.playbackSuppressionReason == 0 &&
            player.playbackState in listOf(Player.STATE_READY, Player.STATE_BUFFERING)) player.play()
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun LabWave(source: Source) {
    val samples by produceState<ByteArray?>(null, source) {
        while (isActive && source === GlassesCapture.source && source.player === CineVaultPlayerHolder.currentPlayer) {
            value = com.sole.cinevault.glasses.LabMeter.read?.invoke(source.player)
            delay(125)
        }
        value = null
    }
    val wave = samples
    if (wave == null) {
        Text("No live PCM reading")
        return
    }
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(36.dp)) {
        val count = minOf(120, wave.size)
        for (i in 0 until count) {
            val level = (wave[i * wave.size / count].toInt() and 255) - 128
            val x = size.width * (i + .5f) / count
            val middle = size.height / 2
            drawLine(Color(0xff82cfff), androidx.compose.ui.geometry.Offset(x, middle),
                androidx.compose.ui.geometry.Offset(x, middle - level * middle / 128f), 1.5f)
        }
    }
}
