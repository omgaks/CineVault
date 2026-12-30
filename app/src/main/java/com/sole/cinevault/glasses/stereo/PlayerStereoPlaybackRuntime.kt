package com.sole.cinevault.glasses.stereo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.common.VideoSize

/**
 * Bridges D12 stereo policy to the canonical CineVault Player.
 * No second player, surface or playback timeline is created.
 */
internal data class StereoPlaybackRuntimeSnapshot(
    val decision: StereoPlaybackDecision,
    val sourcePath: String,
    val media: TechnicalMedia,
    val packing: PackingChoice,
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun rememberStereoPlaybackRuntime(
    player: Player,
    externalDisplayDestination: Boolean,
): StereoPlaybackRuntimeSnapshot {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // A film opened straight from Home may start before the library loaded these records.
    LaunchedEffect(Unit) { com.sole.cinevault.mediainfo.MediaInfoStore.ensureLoaded(app) }
    val media = rememberTechnicalMedia(player)
    val uri = player.currentMediaItem?.localConfiguration?.uri
    StereoModePrefs.load(androidx.compose.ui.platform.LocalContext.current)
    val path = if (uri?.scheme == null || uri.scheme == "file") uri?.path else uri.toString()
    val packing = StereoModePrefs.packingFor(path)
    val generation = StereoModePrefs.confirmedRevision
    val decision = media.resolved(packing, StereoModePrefs.choice, externalDisplayDestination)
    LaunchedEffect(media, decision, externalDisplayDestination, generation) {
        if (externalDisplayDestination) com.sole.cinevault.glasses.GlassesTrace.event(
            "source=${media.width}x${media.height} par=${media.pixelRatio} mime=${media.codec} transfer=${media.transfer} declared=${media.declared} global=${StereoModePrefs.choice} generation=$generation origin=${media.evidence(packing).kind} packing=$packing effective=${decision.mode} reason=${decision.reason}")
    }
    // B12-16: an uncertain 3D file keeps playing as it was; CineVault asks once, in hardware 3D,
    // and the answer is remembered for this file only. Fixed words in the trace, no names.
    val context = androidx.compose.ui.platform.LocalContext.current
    val evidence = media.evidence(packing)
    LaunchedEffect(path, generation, evidence, externalDisplayDestination, com.sole.cinevault.glasses.display.GlassesDisplay3d.active) {
        if (!externalDisplayDestination || !StereoModePrefs.owns(path) || generation != StereoModePrefs.confirmedRevision) return@LaunchedEffect
        StereoModePrefs.evidence = evidence
        com.sole.cinevault.glasses.GlassesTrace.event("stereo evidence=${evidence.kind} suggested=${evidence.suggested}")
        if (evidence.kind.needsConfirmation && packing == PackingChoice.AUTO &&
            com.sole.cinevault.glasses.display.GlassesDisplay3d.active && !StereoModePrefs.layoutAsked(context)) {
            StereoModePrefs.markLayoutAsked(context)
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.showGesture(
                evidence.kind.label, "Choose its layout once in Cinema Void › 3D Cinema", null)
        }
    }
        return StereoPlaybackRuntimeSnapshot(decision, uri?.toString().orEmpty(), media, packing)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun rememberTechnicalMedia(player: Player): TechnicalMedia {
    var revision by remember(player) { mutableLongStateOf(0L) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TRACKS_CHANGED,
                        Player.EVENT_VIDEO_SIZE_CHANGED, Player.EVENT_RENDERED_FIRST_FRAME)) revision++
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Re-read one current snapshot. Never restore an earlier URI from a delayed effect.
    val item = player.currentMediaItem
    val uri = item?.localConfiguration?.uri
    val format = (player as? androidx.media3.exoplayer.ExoPlayer)?.videoFormat
    val localPath = uri?.takeIf { it.scheme == null || it.scheme == "file" }?.path
    val cached = localPath?.let { com.sole.cinevault.mediainfo.MediaInfoStore.records[it] }
    // Key the initial false as well as the IO so a previous movie cannot lend its verification.
    var verified by remember(player, item, cached) { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(player, item, cached) {
        if (localPath != null && cached?.localRevision != null && cached.video?.stereo in listOf("sbs", "tb")) {
            verified = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                cached.localRevision == com.sole.cinevault.mediainfo.MediaInspector.revision(localPath)
            }
        }
    }
    val declared = when (format?.stereoMode) {
        androidx.media3.common.C.STEREO_MODE_LEFT_RIGHT -> StereoPlaybackMode.SIDE_BY_SIDE
        androidx.media3.common.C.STEREO_MODE_TOP_BOTTOM -> StereoPlaybackMode.TOP_BOTTOM
        // The media database may know more: 3D signalling inside the stream, which Media3 skips.
        else -> if (verified) com.sole.cinevault.mediainfo.signalledLayout(
            cached?.video, format?.width ?: 0, format?.height ?: 0) else null
    }
    val media = remember(revision, item, format, declared) {
        val source = SourceGeometry(format?.width ?: 0, format?.height ?: 0, format?.pixelWidthHeightRatio ?: 1f)
            .oriented(format?.rotationDegrees ?: 0, SourceGeometry(0, 0, 1f))
        TechnicalMedia(source.width, source.height, source.par,
            format?.sampleMimeType, format?.colorInfo?.colorTransfer, declared,
            listOfNotNull(uri?.lastPathSegment?.substringAfterLast('/'), item?.mediaMetadata?.title).joinToString(" "),
            parentFolderName(uri))
    }
    return media
}

/** The folder that holds the file, from a file or document URI; empty when unknown. */
internal fun parentFolderName(uri: android.net.Uri?): String {
    val segment = uri?.lastPathSegment ?: return ""
    val inside = segment.substringBeforeLast('/', "")
    return inside.substringAfterLast('/').substringAfterLast(':')
}
