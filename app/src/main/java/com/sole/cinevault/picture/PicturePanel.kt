package com.sole.cinevault.picture

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.sole.cinevault.lumenFrame
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.sole.cinevault.picture.stereo.StereoRebuildFlag
import com.sole.cinevault.picture.stereo.StereoTier
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.glasses.stereo.PackingChoice
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.sole.cinevault.glasses.halo.CompareBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.AmberGlow
import com.sole.cinevault.ui.theme.GlassSurfaceStrong
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted
import com.sole.cinevault.ui.theme.glassPanel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class PicturePage(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    MAIN("Auto", Icons.Rounded.AutoAwesome), LOOKS("Looks", Icons.Rounded.Palette),
    QUALITY("Quality", Icons.Rounded.HighQuality), REBUILD("Rebuild", Icons.Rounded.ViewInAr),
    FINE("Fine Tune", Icons.Rounded.Tune), COMPARE("Compare", Icons.Rounded.Compare),
    INFO("Intelligence", Icons.Rounded.Info), LAB("Lab", Icons.Rounded.Science)
}

@Composable
fun PicturePanelHost(controller: PictureEnhanceController, railBottomInset: Dp = 120.dp) {
    val configuration = com.sole.cinevault.ui.responsive.rememberCineWindowSizeInfo()
    // Initial composition, projection and fallback are surface changes, not a rotation.
    val geometry = Triple(configuration.isPortrait, configuration.widthDp.value.toInt(), configuration.heightDp.value.toInt())
    var previous by remember(controller) { mutableStateOf(geometry) }
    val local = com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
        com.sole.cinevault.glasses.display.CineVaultRenderDestination.HOST_DISPLAY
    LaunchedEffect(controller, geometry) {
        val changed = previous != geometry
        previous = geometry
        if (changed && local) {
            delay(450)
            controller.refreshFrame()
        }
    }
    if (!controller.panelOpen && !controller.splitView && !controller.comparing) return

    var page by remember(controller) { mutableStateOf(if (controller.openStereoPage) PicturePage.REBUILD else PicturePage.MAIN) }
    LaunchedEffect(controller.openStereoPage) {
        if (controller.openStereoPage) {
            page = PicturePage.REBUILD
            controller.openStereoPage = false
        }
    }
    var panelOffset by remember { mutableStateOf(Offset.Zero) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }

    fun closePanelOnly() {
        // Closing settings must not cancel the explicit Split viewing mode.
        controller.panelOpen = false
    }

    BackHandler(enabled = controller.panelOpen) {
        if (page == PicturePage.FINE) page = PicturePage.MAIN else closePanelOnly()
    }

    LaunchedEffect(controller) {
        while (true) {
            controller.refreshActivity()
            delay(700)
        }
    }

    val panelAlpha by animateFloatAsState(
        targetValue = if (controller.comparing) 0.08f else 1f,
        animationSpec = tween(120),
        label = "picturePanelAlpha",
    )
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val containerW = with(density) { maxWidth.toPx() }
        val containerH = with(density) { maxHeight.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }

        // Background dismissal stays available during Split View. The old full-screen split
        // drag detector sat above this layer and swallowed empty-space taps.
        if (controller.panelOpen) {
            Box(
                Modifier.fillMaxSize().pointerInput(controller.panelOpen) {
                    detectTapGestures { closePanelOnly() }
                }
            )
        }

        if (controller.splitView && !controller.comparing) {
            SplitViewOverlay(
                position = controller.splitPosition,
                containerW = containerW,
                onDrag = { delta ->
                    controller.moveSplit(controller.splitPosition + delta / containerW)
                },
            )
        }

        if (controller.panelOpen) {
            PicturePanel(
                controller = controller,
                page = page,
                onPage = { page = it },
                maxPanelHeight = (maxHeight - railBottomInset - 12.dp).coerceAtLeast(160.dp),
                dragHandle = Modifier.pointerInput(containerW, containerH, panelSize) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val minX = -(containerW - panelSize.width - marginPx).coerceAtLeast(0f)
                        val maxUp = (containerH - panelSize.height - marginPx).coerceAtLeast(0f)
                        panelOffset = Offset(
                            (panelOffset.x + drag.x).coerceIn(minX, marginPx),
                            (panelOffset.y + drag.y).coerceIn(-maxUp, 0f),
                        )
                    }
                },
                onClose = { closePanelOnly() },
                onToggleSplit = { controller.toggleSplit() },
                onResetAll = { controller.resetAll() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = com.sole.cinevault.lumenRailEndInset(), bottom = railBottomInset)
                    .offset { IntOffset(panelOffset.x.roundToInt(), panelOffset.y.roundToInt()) }
                    .onSizeChanged { panelSize = it }
                    .graphicsLayer(alpha = panelAlpha),
            )
        }

        if (controller.comparing) {
            Text(
                "ORIGINAL",
                color = TextBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
                    .glassPanel(cornerRadius = 50.dp, fill = GlassSurfaceStrong)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun BoxScope.SplitViewOverlay(
    position: Float,
    containerW: Float,
    onDrag: (Float) -> Unit,
) {
    val density = LocalDensity.current
    val dividerX = containerW * position
    SplitLabel(
        "LIVE · ENHANCED", true,
        Modifier.align(Alignment.TopStart).padding(top = 28.dp)
            .offset { IntOffset((dividerX * .5f).roundToInt() - with(density) { 44.dp.roundToPx() }, 0) }
    )
    SplitLabel(
        "ORIGINAL", false,
        Modifier.align(Alignment.TopStart).padding(top = 28.dp)
            .offset { IntOffset(((dividerX + containerW) * .5f).roundToInt() - with(density) { 36.dp.roundToPx() }, 0) }
    )

    // Compose owns the visible divider. It follows the finger immediately even when
    // playback is paused and Media3 is not submitting a new frame to the shader.
    Box(
        Modifier.align(Alignment.CenterStart)
            .offset { IntOffset(dividerX.roundToInt(), 0) }
            .width(1.5.dp)
            .fillMaxHeight()
            .background(AmberCore)
    )

    // Only the divider owns the split drag gesture. Empty player space remains tappable.
    Box(
        Modifier.align(Alignment.CenterStart)
            .offset { IntOffset(dividerX.roundToInt() - with(density) { 24.dp.roundToPx() }, 0) }
            .width(48.dp)
            .fillMaxHeight()
            .pointerInput(containerW) {
                detectHorizontalDragGestures { change, delta ->
                    change.consume()
                    onDrag(delta)
                }
            },
    )

    Box(
        Modifier.align(Alignment.CenterStart)
            .offset { IntOffset(dividerX.roundToInt() - with(density) { 16.dp.roundToPx() }, 0) }
            .size(32.dp).clip(CircleShape).background(AmberCore)
            .border(2.dp, Color(0xFF1A1206), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("↔", color = Color(0xFF1A1206), fontSize = 14.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SplitLabel(text: String, highlighted: Boolean, modifier: Modifier) {
    Text(
        text, color = if (highlighted) AmberCore else TextBright,
        fontSize = 10.5.sp, fontWeight = FontWeight.Black,
        modifier = modifier.glassPanel(cornerRadius = 50.dp, fill = GlassSurfaceStrong)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun PicturePanel(
    controller: PictureEnhanceController,
    page: PicturePage,
    onPage: (PicturePage) -> Unit,
    maxPanelHeight: Dp,
    dragHandle: Modifier,
    onClose: () -> Unit,
    onToggleSplit: () -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = controller.settings
    val available = controller.availability is PictureAvailability.Available
    val on = settings.preset != PicturePreset.OFF

    BoxWithConstraints(modifier.widthIn(max = 458.dp).fillMaxWidth().heightIn(max = maxPanelHeight)
        .lumenFrame(com.sole.cinevault.LumenRose).blockTaps().padding(8.dp)) {
        val compact = maxWidth < 420.dp || maxHeight < 270.dp
        val rail: @Composable () -> Unit = {
            PicturePage.entries.forEach { tab ->
                val selected = page == tab
                val shape = RoundedCornerShape(13.dp)
                Column(Modifier.width(94.dp).heightIn(min = 58.dp).clip(shape)
                    .background(if (selected) Color(0xff423442) else Color(0xff191b20))
                    .border(1.dp, if (selected) AmberCore else Color.White.copy(alpha = .2f), shape)
                    .clickable { onPage(tab) }.padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(tab.icon, null, tint = if (selected) AmberCore else TextBright, modifier = Modifier.size(24.dp))
                    Text(tab.title, fontSize = 12.sp, color = TextBright)
                }
            }
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).then(dragHandle)) { PictureReferenceRow(controller, Modifier.fillMaxWidth()) }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = TextBright) }
            }
            if (compact) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) { rail() }
            Row(Modifier.weight(1f, fill = false)) {
                if (!compact) Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) { rail() }
                key(page) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(8.dp)) {
                        when (page) {
                            PicturePage.FINE -> FinePage(controller, settings, available && on, dragHandle) { onPage(PicturePage.MAIN) }
                            PicturePage.LAB, PicturePage.REBUILD -> PictureLabSection(controller, page == PicturePage.REBUILD)
                            else -> MainPage(controller, settings, available, on, page, onToggleSplit, onResetAll)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainPage(
    controller: PictureEnhanceController,
    settings: PictureSettings,
    available: Boolean,
    on: Boolean,
    page: PicturePage,
    onToggleSplit: () -> Unit,
    onResetAll: () -> Unit,
) {
    val unavailable = controller.availability as? PictureAvailability.Unavailable
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Box(
            Modifier.size(7.dp).clip(CircleShape)
                .background(if (controller.statusLive) AmberCore else TextMuted.copy(alpha = .5f))
        )
        Spacer(Modifier.width(7.dp))
        Text(
            controller.statusLine,
            color = if (controller.statusLive) AmberCore else TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    Text(
        controller.enlargeStatus,
        color = if (controller.statusLive) AmberCore else TextMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
        maxLines = 2,
    )

    val message = unavailable?.reason ?: controller.note ?: controller.suggestionText
    if (message != null) {
        Text(message, color = AmberCore, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
    }
    controller.lastError?.let {
        Text("Reason: $it", color = TextMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 2.dp))
    }

    Spacer(Modifier.height(10.dp))
    PictureMasterPill(on, available) { controller.setEnabled(it) }

    if (page == PicturePage.INFO) {
        controller.labReport().facts.forEach { (label, value) ->
            Text("$label · $value", color = TextBright, fontSize = 13.sp)
        }
        return
    }
    if (page == PicturePage.MAIN) {
    val selectedFamily = PictureExperienceBridge.selectedFamily(settings)
    val quality = controller.sourceQuality
    val sourceProfile = remember(controller.detected, quality) {
        PictureSourceProfile(
            content = controller.detected,
            resolution = quality.resolution,
            quality = quality.quality,
            scalingNeed = quality.scalingNeed,
        )
    }
    val recommendation = PictureExperienceRecommender.recommend(
        sourceProfile,
        PictureExperienceBridge.qualityFor(settings),
    )

    SectionLabel("EXPERIENCE")
    PictureSourceBadgeView(sourceProfile.toSourceBadge(), Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    PictureExperienceGallery(
        cards = PictureExperiencePresentation.cards(selectedFamily, recommendation),
        enabled = available,
        onSelect = { family ->
            controller.setContent(PictureExperienceBridge.contentFor(family))
            if (!on) controller.setEnabled(true)
        },
    )
    PictureSeriesScopeRow(controller)

    }
    if (page == PicturePage.QUALITY) {
    SectionLabel("QUALITY")
    PictureQualityRail(
        choices = PictureQualityPresentation.choices(PictureExperienceBridge.qualityFor(settings)),
        enabled = available && on,
        onSelect = { tier ->
            controller.setIntensity(PictureExperienceBridge.intensityFor(tier))
            controller.commit()
        },
    )

    }
    if (page == PicturePage.LOOKS) {
    SectionLabel("LOOK")
    if (controller.stereoLooks) controller.offeredLooks.forEach { look ->
        val (icon, note) = when (look.preset) {
            PicturePreset.ADAPTIVE -> Icons.Rounded.AutoAwesome to "Adapt detail to each eye’s source quality"
            PicturePreset.NATURAL -> Icons.Rounded.Visibility to "Subtle colour and detail"
            PicturePreset.CINEMA -> Icons.Rounded.Movie to "Shape contrast and open shadows"
            PicturePreset.SHARP -> Icons.Rounded.Diamond to "Lift medium detail on cleaner sources"
            PicturePreset.COMFORT -> Icons.Rounded.NightsStay to "Soften highlights and contrast"
            else -> Icons.Rounded.Tune to "Saved choice"
        }
        val selected = settings.preset == look.preset
        val shape = RoundedCornerShape(14.dp)
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp).heightIn(min = 56.dp).clip(shape)
            .background(if (selected) AmberGlow.copy(alpha = .22f) else Color.White.copy(alpha = .04f))
            .border(1.dp, if (selected) AmberCore else Color.White.copy(alpha = .18f), shape)
            .clickable(enabled = available) { controller.selectPreset(look.preset) }.padding(9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (selected) AmberCore else TextBright, modifier = Modifier.size(26.dp))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(look.label, fontSize = 15.sp, color = if (selected) AmberCore else TextBright)
                Text(note, fontSize = 12.sp, color = TextMuted)
            }
            if (selected) Icon(Icons.Rounded.Check, "Selected", tint = AmberCore)
        }
    } else controller.offeredLooks.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            row.forEach { look ->
                Chip(look.label, settings.preset == look.preset, available, Modifier.weight(1f)) { controller.selectPreset(look.preset) }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    controller.appliedLine?.let { Text(it, color = TextMuted, fontSize = 12.sp) }

    SectionLabel("INTENSITY · ${(settings.intensity * 100).toInt()}%")
    PictureSlider(
        settings.intensity, available && on,
        { controller.setIntensity(it) }, { controller.commit() }
    )

    }
    if (page == PicturePage.COMPARE) {
        if (!controller.stereoLooks) Chip("Split", controller.splitView, available && on, Modifier.fillMaxWidth(), onToggleSplit)
        HoldToCompareButton(available && on, controller)
    }
    if (page == PicturePage.MAIN) Chip("Reset", false, available, Modifier.fillMaxWidth(), onResetAll)
}

@Composable
private fun PictureLabSection(controller: PictureEnhanceController, rebuildPage: Boolean) {
    val report by produceState(controller.labReport(), controller) {
        while (true) { value = controller.labReport(); delay(1_000) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (rebuildPage) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val requested = StereoRebuildFlag.requested
            val live = controller.rebuildState()
            var details by remember { mutableStateOf(false) }
            var confirm by remember(controller.titlePath) { mutableStateOf(false) }
            val shape = RoundedCornerShape(10.dp)
            Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .06f))
                .border(1.dp, if (requested) AmberCore else TextMuted, shape)
                .clickable(enabled = !live.temporary) { controller.setRebuild(!requested) }
                .heightIn(min = 56.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ViewInAr, null, tint = if (requested) AmberCore else TextMuted)
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text("StereoVision", color = TextBright, fontWeight = FontWeight.Bold)
                    Text("Rebuild 3D details", color = TextMuted, fontSize = 12.sp)
                }
                Text(if (requested) "ON" else "OFF", color = if (requested) AmberCore else TextMuted)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(null, StereoTier.LITE, StereoTier.BALANCED).forEach { tier ->
                    Chip(tier?.label ?: "Adaptive", tier == StereoRebuildFlag.preferred, !live.temporary,
                        Modifier.weight(1f)) { controller.preferTier(tier) }
                }
            }
            val mode = live.requestedTier?.label ?: "Adaptive"
            val status = when {
                !live.requested -> "Off"
                live.stopped != null -> "Limited · ${live.stopped}"
                live.effective && live.frames > 0 -> "${live.tier?.label} · ${live.frames} frames rebuilt"
                else -> "Standby · ${live.reason}"
            }
            Text("$mode → $status", color = TextBright, fontSize = 13.sp)
            val path = controller.titlePath
            if (path != null && StereoModePrefs.owns(path) && !StereoModePrefs.confirmsHalfSbs(path)) {
                if (confirm) Text("Confirm only if the source has two horizontally squeezed views side by side. Never select for 2D or Full SBS.", color = TextBright)
                Chip(if (confirm) "Confirm Half SBS" else "Check source layout", false, true) {
                    if (!confirm) confirm = true
                    else if (controller.titlePath == path && StereoModePrefs.owns(path)) {
                        StereoModePrefs.selectPacking(context, PackingChoice.HALF_SBS)
                        confirm = false
                    }
                }
            }
            Chip("Details", details, true) { details = !details }
            if (!details) return@Column
            Text("Experimental · confirmed Half SBS only. Pause briefly for the isolated speed check. Quality Balanced is separate from reconstruction.", color = TextMuted, fontSize = 12.sp)
        }
        report.facts.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth()) {
                Text(label, color = TextMuted, fontSize = 12.sp, modifier = Modifier.weight(.42f))
                Text(value, color = TextBright, fontSize = 12.sp, modifier = Modifier.weight(.58f))
            }
        }
        if (rebuildPage) return@Column
        Text("Planned steps", color = AmberCore, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        report.stages.forEach { stage ->
            Row(Modifier.fillMaxWidth()) {
                Text((if (stage.runs) "On   " else "Off  ") + stage.stage.label,
                    color = if (stage.runs) AmberCore else TextMuted, fontSize = 12.sp, modifier = Modifier.weight(.42f))
                Text(stage.reason, color = TextMuted, fontSize = 12.sp, modifier = Modifier.weight(.58f))
            }
        }
    }
}

@Composable
private fun FinePage(
    controller: PictureEnhanceController,
    settings: PictureSettings,
    enabled: Boolean,
    dragHandle: Modifier,
    onBack: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = AmberCore)
        }
        TitlePill("FINE TUNE", Modifier.weight(1f).then(dragHandle))
        Spacer(Modifier.width(8.dp))
        Chip("Reset", false, enabled, Modifier.width(72.dp)) { controller.resetFineTune() }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Box(
            Modifier.size(8.dp).clip(CircleShape)
                .background(if (controller.statusLive) AmberCore else TextMuted.copy(alpha = .5f))
        )
        Spacer(Modifier.width(8.dp))
        Text(controller.statusLine, color = if (controller.statusLive) AmberCore else TextMuted, fontSize = 11.sp)
    }
    val tone = settings.tone
    ControlGroup(controller, PictureControlGroup.DETAIL, enabled, startOpen = true) {
        LabeledSlider("Sharpness", settings.sharpen, enabled, { controller.setFineTune(sharpen = it) }, controller::commit)
        LabeledSlider("Film grain", settings.grain, enabled, { controller.setFineTune(grain = it) }, controller::commit)
    }
    ControlGroup(controller, PictureControlGroup.CLEANUP, enabled) {
        LabeledSlider("Smooth gradients", settings.deband, enabled, { controller.setFineTune(deband = it) }, controller::commit)
        LabeledSlider("Noise reduction", settings.denoise, enabled, { controller.setFineTune(denoise = it) }, controller::commit)
        Text("Noise reduction softens fine detail in films. It suits anime and noisy recordings.",
            color = TextMuted, fontSize = 12.sp)
    }
    ControlGroup(controller, PictureControlGroup.COLOUR, enabled) {
        LabeledSlider("Vibrance", settings.colour, enabled, { controller.setFineTune(colour = it) }, controller::commit)
        ToneSlider("Saturation", tone.saturation, enabled, controller) { controller.setTone(settings.tone.copy(saturation = it)) }
        ToneSlider("Warmth", tone.warmth, enabled, controller) { controller.setTone(settings.tone.copy(warmth = it)) }
        ToneSlider("Tint, green to magenta", tone.tint, enabled, controller) { controller.setTone(settings.tone.copy(tint = it)) }
    }
    ControlGroup(controller, PictureControlGroup.LIGHT, enabled) {
        ToneSlider("Brightness", tone.brightness, enabled, controller) { controller.setTone(settings.tone.copy(brightness = it)) }
        ToneSlider("Contrast", tone.contrast, enabled, controller) { controller.setTone(settings.tone.copy(contrast = it)) }
        ToneSlider("Shadows", tone.shadows, enabled, controller) { controller.setTone(settings.tone.copy(shadows = it)) }
        ToneSlider("Highlights", tone.highlights, enabled, controller) { controller.setTone(settings.tone.copy(highlights = it)) }
    }
    if (controller.stereoLooks && com.sole.cinevault.glasses.display.ExternalPlayerHudState.swapAvailable) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val swapped = com.sole.cinevault.glasses.stereo.StereoModePrefs.swapEyesSelected
        Spacer(Modifier.height(10.dp))
        Chip("Eye Swap", swapped, true, Modifier.fillMaxWidth()) {
            com.sole.cinevault.glasses.stereo.StereoModePrefs.setSwapEyes(context, !swapped)
        }
    }
    Spacer(Modifier.height(14.dp))
    HoldToCompareButton(enabled, controller)
}

/** PRISM-06: one collapsible Fine Tune section with its own reset. */
@Composable
private fun ControlGroup(
    controller: PictureEnhanceController, group: PictureControlGroup, enabled: Boolean,
    startOpen: Boolean = false, content: @Composable () -> Unit,
) {
    var open by androidx.compose.runtime.saveable.rememberSaveable(group.name) { mutableStateOf(startOpen) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Chip(group.label + if (open) "  ⌃" else "  ⌄", open, true, Modifier.weight(1f)) { open = !open }
        if (open) Chip("Reset", false, enabled, Modifier.width(72.dp)) { controller.resetGroup(group) }
    }
    if (open) content()
}

/** A slider with neutral in the middle; it settles on 0 when released close to it. */
@Composable
private fun ToneSlider(label: String, value: Float, enabled: Boolean, controller: PictureEnhanceController, onChange: (Float) -> Unit) {
    Text(label, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    PictureSlider(value, enabled, onChange, { if (kotlin.math.abs(value) < .04f) onChange(0f); controller.commit() }, -1f..1f)
}

@Composable
private fun TitlePill(text: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clip(RoundedCornerShape(50))
            .background(AmberCore.copy(alpha = .12f))
            .border(1.dp, AmberCore.copy(alpha = .30f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Icon(Icons.Rounded.Tune, null, tint = AmberCore, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = AmberCore, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun Chip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp).clip(shape)
            .background(if (selected) AmberGlow.copy(alpha = .26f) else Color.Transparent)
            .border(1.dp, if (selected) AmberCore.copy(alpha = .85f) else Color.White.copy(alpha = .16f), shape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            label,
            color = when {
                !enabled -> TextMuted.copy(alpha = .5f)
                selected -> AmberCore
                else -> TextBright
            },
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PictureMasterPill(enabled: Boolean, usable: Boolean, onToggle: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(50)
    val dark = Color(0xFF1A1206)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().graphicsLayer(alpha = if (usable) 1f else .5f)
            .clip(shape)
            .background(if (enabled) AmberGlow.copy(alpha = .26f) else Color.Transparent)
            .border(1.dp, if (enabled) AmberCore.copy(alpha = .85f) else Color.White.copy(alpha = .18f), shape)
            .clickable(enabled = usable) { onToggle(!enabled) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Picture Enhance", color = if (enabled) AmberCore else TextMuted,
                fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(if (enabled) "Processing live" else "Original picture",
                color = TextMuted, fontSize = 8.sp)
        }
        Box(
            Modifier.width(42.dp).height(24.dp).clip(shape)
                .background(if (enabled) AmberCore else Color.Transparent)
                .border(1.5.dp, if (enabled) AmberCore else TextMuted.copy(alpha = .6f), shape)
                .padding(3.dp)
        ) {
            Box(
                Modifier.size(16.dp).align(if (enabled) Alignment.CenterEnd else Alignment.CenterStart)
                    .clip(CircleShape)
                    .background(if (enabled) dark else Color.Transparent)
                    .border(1.5.dp, if (enabled) dark else TextMuted.copy(alpha = .6f), CircleShape)
            )
        }
    }
}

@Composable
private fun PictureSlider(
    value: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Slider(
            value, onChange, Modifier.weight(1f), enabled,
            onValueChangeFinished = onFinished, valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = AmberCore, activeTrackColor = AmberGlow,
                inactiveTrackColor = Color.White.copy(alpha = .15f),
                disabledThumbColor = TextMuted.copy(alpha = .5f),
                disabledActiveTrackColor = Color.White.copy(alpha = .18f),
                disabledInactiveTrackColor = Color.White.copy(alpha = .10f),
            ),
        )
        val shown = (value * 100).roundToInt()
        Text(if (range.start < 0f) "%+d".format(java.util.Locale.ROOT, shown).takeIf { shown != 0 } ?: "0" else "$shown%", color = if (enabled) AmberCore else TextMuted,
            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(38.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun LabeledSlider(
    label: String, value: Float, enabled: Boolean,
    onChange: (Float) -> Unit, onFinished: () -> Unit,
) {
    Text(label, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    PictureSlider(value, enabled, onChange, onFinished)
}

@Composable
private fun HoldToCompareButton(enabled: Boolean, controller: PictureEnhanceController) {
    val root = androidx.compose.ui.platform.LocalView.current
    val token = remember(enabled, root, controller) { Any() }
    DisposableEffect(token) { onDispose { CompareBounds.remove(token) } }
    val shape = RoundedCornerShape(50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().height(48.dp)
            .graphicsLayer(alpha = if (enabled) 1f else .45f)
            .clip(shape)
            .background(if (controller.comparing) AmberCore else Color.Transparent)
            .border(1.2.dp, AmberCore.copy(alpha = .75f), shape)
            .onGloballyPositioned { if (enabled) CompareBounds.update(token, root, it.boundsInRoot()) }
            .pointerInput(enabled, controller) {
                if (enabled) {
                    detectTapGestures(onPress = {
                        controller.holdCompare(true)
                        try { tryAwaitRelease() } finally { controller.holdCompare(false) }
                    })
                }
            },
    ) {
        Text(
            if (controller.comparing) "SHOWING ORIGINAL" else "HOLD TO COMPARE",
            color = if (controller.comparing) Color.Black else AmberCore,
            fontSize = 12.sp, fontWeight = FontWeight.Black,
        )
    }
}

private fun Modifier.blockTaps(): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
    )
}
