package com.sole.cinevault.glasses.capture

import android.content.Context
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
    var trial by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf(LabPlan.quick) }
    var run by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Choose a plan, then start explicitly.") }
    var paused by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf<Job?>(null) }
    var verdict by remember { mutableStateOf("PENDING") }
    val results = remember { mutableStateMapOf<String, String>() }
    val offsets = remember { mutableMapOf<String, Long>() }
    var valid by remember { mutableStateOf({ false }) }
    val owner = ProfileStore.activeProfileId()
    val prefs = remember(owner) { context.getSharedPreferences("private_lab_refs", Context.MODE_PRIVATE) }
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
                status = "Reference hints replaced. Open a matching public film before starting."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Invalid reference register. Previous hints retained." }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                plan = withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { LabPlan.read(it) }
                }
                status = "Review the plan before starting."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Plan rejected. Only passive v1 actions are supported. Previous plan retained." }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null && run.isNotEmpty() && valid()) {
            val snapshot = results.toMap()
            val times = offsets.toMap()
            val chosen = plan
            val answer = verdict
            val id = run
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        ZipOutputStream(checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))).use {
                            it.labReport(id, snapshot, answer, com.sole.cinevault.BuildConfig.BUILD_SHA, chosen, times)
                        }
                    }
                    status = "Report saved"
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { status = "Export failed. Check free space and retry." }
            }
        }
    }
    Text("Local v1 · ${plan.id} · current local library film · about 4 seconds plus manual check · report under 16 KB")
    Text("Start while playing. No recording or automatic sharing. Closing the panel stops checks. A temporary rebuild trial may briefly rebuffer playback.")
    for (step in plan.steps) Text("$step   ${results[step] ?: "PENDING"}")
    Text(status)
    if (active == null && run.isEmpty()) {
        if ("picture.rebuild" in plan.steps) {
            TextButton(onClick = { trial = !trial }) {
                Text(if (trial) "Rebuild trial enabled for this run · turn off" else "Observe only · allow temporary Half SBS rebuild")
            }
        }
        Button(onClick = { references.launch(arrayOf("*/*")) }) {
            Text("Replace reference hints · ${keys.size} · JSON")
        }
        if (keys.isNotEmpty()) TextButton(onClick = {
            prefs.edit().remove(owner).apply()
            keys = emptySet()
        }) { Text("Forget hints and allow any eligible local film") }
        Button(onClick = { load.launch(arrayOf("*/*")) }) { Text("Import .cvtest") }
        Button(onClick = {
            offsets.clear()
            val started = android.os.SystemClock.elapsedRealtime()
            val authorizedTrial = trial
            trial = false
            paused = false
            verdict = "PENDING"
            val profile = ProfileStore.activeProfileId()
            val visibility = secretVisibilityRevision.get()
            valid = { !ParentalPolicy.isKids && profile == ProfileStore.activeProfileId() &&
                visibility == secretVisibilityRevision.get() }
            run = UUID.randomUUID().toString()
            active = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val player = checkNotNull(CineVaultPlayerHolder.currentPlayer)
                    val item = checkNotNull(player.currentMediaItem)
                    val uri = checkNotNull(item.localConfiguration).uri
                    check(uri.scheme == "file" || uri.scheme == null)
                    val path = checkNotNull(uri.path)
                    val revision = checkNotNull(publicRevision(context, path))
                    if (keys.isNotEmpty()) {
                        val hints = keys
                        check(withContext(Dispatchers.IO) { LabReferences.matches(java.io.File(path), hints) })
                    }
                    fun current() = valid() && player === CineVaultPlayerHolder.currentPlayer &&
                        player.currentMediaItem === item && CineVaultPlayerHolder.transport?.remote != true
                    check(current())
                    offsets["session.preflight"] = android.os.SystemClock.elapsedRealtime() - started
                    results["session.preflight"] = "PASS · authorized local playback"
                    for (step in plan.steps.drop(1).dropLast(1)) {
                        status = step
                        while (paused) delay(100)
                        check(current())
                        val source = GlassesCapture.source?.takeIf { it.player === player && it.path == path }
                        results[step] = when (step) {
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
                                        counters.renderedOutputBufferCount > before -> "PASS · +${counters.renderedOutputBufferCount - before} buffers"
                                        else -> "FAIL · no new output buffers"
                                    }
                                }
                            }
                            "display.external" -> if (source != null && source.view.display?.isValid == true &&
                                (source.view.display?.displayId ?: 0) != 0 && source.view.holder.surface.isValid) "PASS · external surface" else "BLOCKED · external surface unavailable"
                            "capture.eligible" -> if (source?.filmEligible() == true) "PASS · film capture eligible" else "BLOCKED · no eligible film surface"
                            "picture.rebuild" -> {
                                val controller = PictureEnhanceRegistry.current?.takeIf { it.ownsPlayer(player) }
                                if (controller == null) "BLOCKED · no matching picture owner" else {
                                    val token = Any()
                                    try {
                                        if (authorizedTrial && player.isPlaying) {
                                            controller.startRebuildTrial(token)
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
                                        if (before.effective && player.isPlaying) delay(1200)
                                        check(current() && controller === PictureEnhanceRegistry.current)
                                        val after = controller.rebuildState()
                                        val result = when {
                                            authorizedTrial && !after.requested -> "BLOCKED · requires playing local confirmed Half SBS"
                                            after.effective && (paused || !player.isPlaying) -> "SKIP · playback interrupted"
                                            else -> after.labResult(before)
                                        }
                                        "$result · GPU probe ms=${after.gpuFrameMs ?: "unavailable"} · guard=${after.stopped ?: "none"} · ${controller.rebuildMetrics()}"
                                    } finally {
                                        controller.endRebuildTrial(token)
                                    }
                                }
                            }
                            "picture.active" -> if (PictureEnhanceRegistry.current?.let { it.ownsPlayer(player) && it.isActive } == true) "PASS · controller enabled only" else "SKIP · inactive"
                            else -> error("Unsupported step")
                        }
                        offsets[step] = android.os.SystemClock.elapsedRealtime() - started
                    }
                    while (paused) delay(100)
                    check(publicRevision(context, path) == revision && current())
                    status = "Confirm eye alignment and audio sync separately from decoder results."
                } catch (e: CancellationException) {
                    status = "Cancelled"
                    throw e
                } catch (_: Exception) {
                    offsets.clear()
                    results.clear()
                    status = "Blocked. Check the current local film, profile and playback owner."
                } finally {
                    for (step in plan.steps.dropLast(1)) if (step !in results)
                        results[step] = if (isActive) "BLOCKED" else "CANCELLED"
                    active = null
                }
            }
            active?.start()
        }) { Text("Start checks on this film") }
    } else if (active != null) {
        Button(onClick = { paused = !paused }) { Text(if (paused) "Resume" else "Pause after step") }
        Button(onClick = { active?.cancel() }) { Text("Stop") }
    } else {
        if (valid()) {
            if (results["session.preflight"]?.startsWith("PASS") == true && "CANCELLED" !in results.values) {
                for (answer in listOf("PASS", "FAIL", "SKIP")) {
                    TextButton(onClick = { verdict = answer; results["checkpoint.manual"] = "Human · $answer" }) { Text("Human check · $answer") }
                }
            }
            Button(onClick = { save.launch("CineVault-Lab-$run.zip") }) { Text("Export anonymous results ZIP") }
        }
        TextButton(onClick = { results.clear(); run = "" }) { Text("Discard run") }
    }
}
