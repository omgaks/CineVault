package com.sole.cinevault.picture

import com.sole.cinevault.LumenWindow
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

/** Everything Picture Studio had, in four places. StereoVision has its own pill and window. */
private enum class PicturePage(val title: String) {
    LOOKS("Looks"), QUALITY("Quality"), FINE("Fine tune"), ANALYSIS("Analysis")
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

    var page by remember(controller) { mutableStateOf(PicturePage.LOOKS) }
    fun closePanelOnly() {
        // Closing settings must not cancel the explicit Split viewing mode.
        controller.panelOpen = false
    }

    BackHandler(enabled = controller.panelOpen) {
        closePanelOnly()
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

        val settings = controller.settings
        val available = controller.availability is PictureAvailability.Available
        val on = settings.preset != PicturePreset.OFF
        // While the original is shown, the window steps back so nothing covers the comparison.
        val landscape = maxWidth > maxHeight
        Box(Modifier.fillMaxSize().graphicsLayer(alpha = panelAlpha)) {
            LumenWindow(
                visible = controller.panelOpen,
                accent = com.sole.cinevault.LumenRose,
                title = "Picture Studio",
                icon = Icons.Rounded.Tune,
                size = com.sole.cinevault.LumenSize.L,
                isLandscape = landscape,
                bottomInset = railBottomInset,
                onClose = ::closePanelOnly,
                action = { com.sole.cinevault.LumenSwitch(on, { if (available) controller.setEnabled(it) }) },
                tabs = {
                    com.sole.cinevault.LumenTabs(PicturePage.entries.map { it.title }, page.ordinal,
                        com.sole.cinevault.LumenRose) { page = PicturePage.entries[it] }
                },
            ) {
                key(page) {
                    when (page) {
                        PicturePage.FINE -> FinePage(controller, settings, available && on)
                        else -> MainPage(controller, settings, available, on, page,
                            { controller.toggleSplit() }, { controller.resetAll() })
                    }
                }
            }
        }

        if (controller.comparing) {
            Text(
                "ORIGINAL",
                color = TextBright,
                fontSize = 12.sp,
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
        fontSize = 12.sp, fontWeight = FontWeight.Black,
        modifier = modifier.glassPanel(cornerRadius = 50.dp, fill = GlassSurfaceStrong)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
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
    val message = unavailable?.reason ?: controller.note ?: controller.suggestionText
    if (message != null) Text(message, color = AmberCore, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
    controller.lastError?.let { Text("Reason: $it", color = TextMuted, fontSize = 12.sp) }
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


    when (page) {
        PicturePage.LOOKS -> {
            PictureGrid(controller.offeredLooks) { look, cell ->
                val selected = settings.preset == look.preset
                val icon = when (look.preset) {
                    PicturePreset.ADAPTIVE -> Icons.Rounded.AutoAwesome
                    PicturePreset.NATURAL -> Icons.Rounded.Visibility
                    PicturePreset.CINEMA -> Icons.Rounded.Movie
                    PicturePreset.SHARP -> Icons.Rounded.Diamond
                    PicturePreset.COMFORT -> Icons.Rounded.NightsStay
                    PicturePreset.RESTORE -> Icons.Rounded.Restore
                    else -> Icons.Rounded.Tune
                }
                val shape = RoundedCornerShape(14.dp)
                Column(cell.heightIn(min = 58.dp).clip(shape)
                    .background(if (selected) AmberGlow.copy(alpha = .14f) else Color.Transparent)
                    .border(1.dp, if (selected) AmberCore else Color.White.copy(alpha = .13f), shape)
                    .clickable(enabled = available) { controller.selectPreset(look.preset) }.padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = if (selected) AmberCore else TextBright, modifier = Modifier.size(22.dp))
                    Text(look.label, color = if (selected) AmberCore else TextBright, fontSize = 14.sp)
                }
            }

            controller.appliedLine?.let { Text(it, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            SectionLabel("Strength · ${(settings.intensity * 100).toInt()}%")
            PictureSlider(settings.intensity, available && on, { controller.setIntensity(it) }, { controller.commit() })
            HoldToCompareButton(available && on, controller)
            if (!controller.stereoLooks) {
                Spacer(Modifier.height(6.dp))
                Chip("Split the screen", controller.splitView, available && on, Modifier.fillMaxWidth(), onToggleSplit)
            }
            SectionLabel("What kind of film is it?")
            PictureExperienceGallery(
                cards = PictureExperiencePresentation.cards(selectedFamily, recommendation),
                enabled = available,
                onSelect = { family ->
                    controller.setContent(PictureExperienceBridge.contentFor(family))
                    if (!on) controller.setEnabled(true)
                },
            )
            PictureSeriesScopeRow(controller)
            Spacer(Modifier.height(8.dp))
            Chip("Reset everything", false, available, Modifier.fillMaxWidth(), onResetAll)
        }
        PicturePage.QUALITY -> PictureQualityRail(
            choices = PictureQualityPresentation.choices(PictureExperienceBridge.qualityFor(settings)),
            enabled = available && on,
            onSelect = { tier ->
                controller.setIntensity(PictureExperienceBridge.intensityFor(tier))
                controller.commit()
            },
        )
        else -> {
            var details by remember { mutableStateOf(false) }
            PictureReferenceRow(controller, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            PictureSourceBadgeView(sourceProfile.toSourceBadge(), Modifier.fillMaxWidth())
            Text(controller.statusLine, color = if (controller.statusLive) AmberCore else TextMuted, fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp))
            Text(controller.enlargeStatus, color = TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Chip(if (details) "Hide engineer details" else "For the engineers", details, true, Modifier.fillMaxWidth()) { details = !details }
            if (details) PictureLabSection(controller, false)
        }
    }
}

/** Rebuilds detail in 3D films. Shown only for films known, marked or chosen as 3D. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.StereoVisionWindow(
    controller: PictureEnhanceController, isLandscape: Boolean, bottomInset: Dp,
) {
    LumenWindow(
        visible = controller.stereoOpen, accent = Color(0xFFFFB74D), title = "StereoVision", icon = Icons.Rounded.ViewInAr,
        size = com.sole.cinevault.LumenSize.L, isLandscape = isLandscape, bottomInset = bottomInset,
        action = {
            com.sole.cinevault.LumenSwitch(StereoRebuildFlag.requested, {
                if (!controller.rebuildState().temporary) controller.setRebuild(it)
            })
        },
    ) { PictureLabSection(controller, true) }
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
            Text("Rebuilds the detail a 3D film loses when both eyes share one frame.", color = TextMuted, fontSize = 12.sp)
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
                else -> "Starting"
            }
            Text("$mode · $status", color = TextBright, fontSize = 13.sp)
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
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(controller.statusLine, color = if (controller.statusLive) AmberCore else TextMuted, fontSize = 12.sp,
            modifier = Modifier.weight(1f).padding(end = 8.dp))
        Chip("Reset", false, enabled, Modifier.width(72.dp)) { controller.resetFineTune() }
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
private fun SectionLabel(text: String) {
    Text(
        text, color = com.sole.cinevault.LumenRose, fontSize = 13.sp, fontWeight = FontWeight.Bold,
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
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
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
