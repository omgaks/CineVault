package com.sole.cinevault.audiofx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.LumenChip
import com.sole.cinevault.LumenSectionLabel
import com.sole.cinevault.LumenSlider
import com.sole.cinevault.LumenSwitch
import com.sole.cinevault.LumenViolet
import com.sole.cinevault.ui.theme.*
import kotlin.math.roundToInt

/*
 * AudioFxDashboard.kt
 *
 * Compose UI for AudioFxController — Phase 0's dashboard, built entirely
 * on android.media.audiofx. Same visual language as the rest of the
 * player (glassPanel, LumenViolet accents) rather than a new style
 * introduced just for this.
 *
 * One honesty note carried over from the controller: every number here
 * (band gain, bass strength, reverb wet/dry) is verified against Android's
 * documented range for that effect — the UI won't let you set an
 * impossible value, and the code compiles against the real API contract.
 * Whether a given setting actually sounds good is a different question
 * this dashboard can't answer for you; there's no substitute for turning
 * a slider and listening.
 */
// but is private to that package — replicated here (same styling) rather
// than exposing it cross-package or duplicating a public API surface that
// belongs to a different concern.
@Composable
private fun AmberSectionPill(text: String) {
    LumenSectionLabel(text, NightCityEnvironment.signatureAmber)
}

/** The pages of Sound FX Studio. Everything about how the film sounds lives in this one window. */
internal enum class SoundTab(val label: String) { SOUND("Sound"), TUNE("Fine tune"), LUFS("LUFS"), PRESETS("Presets") }

internal object SoundFxUi {
    var tab by mutableStateOf(SoundTab.SOUND)
}

/** Where a loudness sits on the Quiet to Loud meter: -40 LUFS at the left end, -5 at the right. */
internal fun lufsMeterFraction(lufs: Double): Float = ((lufs + 40.0) / 35.0).toFloat().coerceIn(0f, 1f)

@Composable
internal fun AudioFxDashboard(controller: AudioFxController) {
    var comparing by remember { mutableStateOf(false) }
    val locked = !controller.enabled && !comparing
    Column(modifier = Modifier.fillMaxWidth()) {
        NightCitySkyline(
            fft = controller.fft,
            modifier = Modifier
                .background(NightCityEnvironment.glassBase.copy(alpha = 0.86f), RoundedCornerShape(14.dp))
                .border(1.dp, NightCityEnvironment.signatureAmber.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
                .padding(8.dp),
        )
        Text(
            when {
                comparing -> "You are hearing the original"
                locked -> "Off for this film. Switch it on to change the sound."
                else -> controller.currentExperience?.name ?: "Your own sound"
            },
            color = if (locked || comparing) TextMuted else TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        )
        // Greyed and shielded while the master switch is off. The shield takes touches but lets
        // drags carry on to the window's own scroll.
        Box {
            Column(Modifier.fillMaxWidth().alpha(if (locked) 0.38f else 1f)) {
                when (SoundFxUi.tab) {
                    SoundTab.SOUND -> SoundPage(controller) { comparing = it }
                    SoundTab.TUNE -> TunePage(controller)
                    SoundTab.LUFS -> LufsPage(controller)
                    SoundTab.PRESETS -> {
                        PresetsSection(controller)
                        Spacer(Modifier.height(10.dp))
                        AutoSwitchSection(controller)
                    }
                }
            }
            if (locked) LockedControlsShield(Modifier.matchParentSize())
        }
    }
}

@Composable
private fun SoundPage(controller: AudioFxController, onCompare: (Boolean) -> Unit) {
    SOUND_EXPERIENCES.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pair.forEach { e ->
                LumenChip(e.name, controller.currentExperience == e, LumenViolet, Modifier.weight(1f)) { controller.applyExperience(e) }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Note(controller.currentExperience?.note ?: "Each one sets tone, bass, width and echo together. You can change any of them after.")

    AmberSectionPill("Room echo")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AudioFxController.REVERB_PRESETS.forEach { (value, label) ->
            LumenChip(label, controller.reverbPreset == value) { controller.updateReverbPreset(value) }
        }
    }
    // What is really happening to the sound, not just the chip that was tapped.
    if (controller.reverbPreset != android.media.audiofx.PresetReverb.PRESET_NONE) Text(
        RoomReverb.label(controller.reverbState),
        color = if (controller.reverbState == ReverbState.APPLIED) TextMuted else AmberCore,
        fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
    )

    AmberSectionPill("Surround width")
    FxSliderRow("${controller.virtualizerStrength / 10}%", controller.virtualizerStrength.toFloat(), 0f..1000f) {
        controller.updateVirtualizerStrength(it.toInt())
    }
    val latestCompare by rememberUpdatedState(onCompare)
    WideAction("Hold to hear the original", Modifier.pointerInput(controller) {
        detectTapGestures(onPress = {
            if (controller.enabled) {
                latestCompare(true)
                controller.updateEnabled(false)
                try { tryAwaitRelease() } finally {
                    controller.updateEnabled(true)
                    latestCompare(false)
                }
            }
        })
    })
}

@Composable
private fun TunePage(controller: AudioFxController) {
    if (controller.bandCount > 0) EqColumns(controller)
    AmberSectionPill("Bass")
    FxSliderRow("${controller.bassBoostStrength / 10}%", controller.bassBoostStrength.toFloat(), 0f..1000f) {
        controller.updateBassBoostStrength(it.toInt())
    }
    AmberSectionPill("What is playing")
    SpectrumVisualizer(fft = controller.fft)
    Spacer(Modifier.height(10.dp))
    WideAction("Reset all", Modifier.clickable(role = Role.Button) { controller.resetAll() })
}

@Composable
private fun LufsPage(controller: AudioFxController) {
    val measured = controller.lastMeasuredLufs
    val on = controller.loudnessNormalizationEnabled
    Text(if (on) "Every film at the same loudness" else "Films keep their own loudness",
        color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    if (measured != null) LoudnessMeter(measured, measured + (controller.lastAppliedGainDb ?: 0.0))
    SwitchRow("Auto LUFS", when {
        controller.isAnalyzingLoudness -> "Measuring this film…"
        measured != null -> String.format(java.util.Locale.ROOT, "Measured %.1f LUFS, changed by %+.1f dB", measured, controller.lastAppliedGainDb ?: 0.0)
        else -> "Measures the film once, then levels it"
    }, on, controller::updateLoudnessNormalizationEnabled)

    AmberSectionPill("Extra loud")
    FxSliderRow("+${controller.loudnessGainMillibels / 100} dB", controller.loudnessGainMillibels.toFloat(), 0f..2000f) {
        controller.setLoudnessGain(it.toInt())
    }
    Note("For films that are too quiet. Very high can crackle.")

    if (controller.dynamicsProcessingAvailable) {
        AmberSectionPill("Even out")
        FxSliderRow("${controller.compressorAmount}%", controller.compressorAmount.toFloat(), 0f..100f) {
            controller.updateCompressorAmount(it.toInt())
        }
        Note("Brings quiet voices and loud action closer together.")
        SwitchRow("Peak limiter", "Stops sudden loud peaks", controller.limiterEnabled) { controller.updateLimiterEnabled(it) }
    }
    SwitchRow("Adaptive audio (beta)", "Lifts quiet voices as you watch", controller.adaptiveAudioEnabled) {
        controller.updateAdaptiveAudioEnabled(it)
    }
    if (controller.adaptiveAudioEnabled) Text("Now: ${controller.detectedScene.label}", color = LumenViolet, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    Note("It listens only to the film inside CineVault, never to the microphone, and can sometimes guess wrong. Your own settings stay as they are.")
}

@Composable
private fun Note(text: String) = Text(text, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 4.dp))

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = TextMuted, fontSize = 12.sp, lineHeight = 15.sp)
        }
        LumenSwitch(checked, onChange)
    }
}

@Composable
private fun WideAction(text: String, gesture: Modifier) {
    Text(
        text, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
            .background(LumenViolet.copy(alpha = 0.16f)).border(1.2.dp, LumenViolet.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .then(gesture).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
    )
}

/** This film's loudness before and after, from the real measurement. */
@Composable
private fun LoudnessMeter(before: Double, after: Double) {
    val from = lufsMeterFraction(before)
    val to = lufsMeterFraction(after)
    Canvas(Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 6.dp)) {
        val y = size.height / 2
        drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, y), Offset(size.width, y), 6.dp.toPx(), StrokeCap.Round)
        drawLine(LumenViolet, Offset(size.width * from, y), Offset(size.width * to, y), 6.dp.toPx(), StrokeCap.Round)
        drawCircle(TextMuted, 6.dp.toPx(), Offset(size.width * from, y))
        drawCircle(AmberCore, 9.dp.toPx(), Offset(size.width * to, y))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Quiet", color = TextMuted, fontSize = 12.sp)
        Text("Loud", color = TextMuted, fontSize = 12.sp)
    }
}

/** The equaliser as it looks on a real desk: one upright slider for each band. */
@Composable
private fun EqColumns(controller: AudioFxController) {
    val range = controller.bandLevelRangeDb
    val span = (range.last - range.first).coerceAtLeast(1).toFloat()
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        controller.bandCenterFreqHz.forEachIndexed { index, hz ->
            val db = controller.bandLevelsDb.getOrElse(index) { 0 }
            val label = formatFreqLabel(hz)
            fun set(y: Float, height: Float) {
                if (height > 0f) controller.setBandLevel(index, (range.last - (y / height).coerceIn(0f, 1f) * span).roundToInt())
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$db", color = LumenViolet, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Canvas(
                    Modifier.fillMaxWidth().height(128.dp)
                        .semantics {
                            contentDescription = "$label hertz"
                            progressBarRangeInfo = ProgressBarRangeInfo(db.toFloat(), range.first.toFloat()..range.last.toFloat())
                            setProgress { controller.setBandLevel(index, it.roundToInt().coerceIn(range)); true }
                        }
                        .pointerInput(index, range) { detectTapGestures { set(it.y, size.height.toFloat()) } }
                        .pointerInput(index, range) {
                            detectVerticalDragGestures { change, _ ->
                                change.consume()
                                set(change.position.y, size.height.toFloat())
                            }
                        },
                ) {
                    val x = size.width / 2
                    val zero = size.height * (range.last / span)
                    val y = size.height * ((range.last - db) / span)
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(x, 0f), Offset(x, size.height), 4.dp.toPx(), StrokeCap.Round)
                    drawLine(LumenViolet, Offset(x, zero), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
                    drawCircle(TextBright, 8.dp.toPx(), Offset(x, y.coerceIn(8.dp.toPx(), size.height - 8.dp.toPx())))
                    drawCircle(LumenViolet, 4.dp.toPx(), Offset(x, y.coerceIn(8.dp.toPx(), size.height - 8.dp.toPx())))
                }
                Text(label, color = TextMuted, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

// Save the current EQ/FX state under a name, and load/delete previously
// saved ones. "My gym earbuds" / "Car Bluetooth" / "Late-night quiet" are
// the kind of names this is actually for.
@Composable
private fun PresetsSection(controller: AudioFxController) {
    var newPresetName by remember { mutableStateOf("") }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = newPresetName,
            onValueChange = { newPresetName = it },
            placeholder = { Text("Name this sound", fontSize = 13.sp, color = TextMuted) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp, color = TextBright),
            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LumenViolet.copy(alpha = 0.6f),
                unfocusedBorderColor = LumenViolet.copy(alpha = 0.25f)
            )
        )
        Spacer(modifier = Modifier.width(8.dp))
        val onSave = {
            if (newPresetName.isNotBlank()) {
                controller.saveCurrentAsPreset(newPresetName)
                newPresetName = ""
            }
        }
        Text(
            text = "Save",
            color = Color.Black,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(LumenViolet)
                .clickable(onClick = onSave)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        )
    }

    if (controller.presets.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        controller.presets.forEach { preset ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable { controller.applyPreset(preset.name) }
                    .padding(start = 12.dp),
            ) {
                Text(preset.name, color = TextBright, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Box(Modifier.size(48.dp).clickable(role = Role.Button) { controller.deletePreset(preset.name) },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Delete ${preset.name}", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

// Auto-loads a saved preset the moment CineVault detects a matching
// output device connect — the actual Poweramp feature this was built
// for. currentOutputProfile shows what CineVault currently believes is
// active so the mapping below isn't a guess in the dark.
@Composable
private fun AutoSwitchSection(controller: AudioFxController) {
    AmberSectionPill("Switch by itself")
    Text(
        text = "A sound for each output, loaded when it connects. " +
            (controller.currentOutputProfile?.let { "Now: ${it.label}." } ?: "No known output yet."),
        color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 6.dp)
    )
    if (controller.presets.isEmpty()) {
        Text(text = "Save a sound above first.", color = TextMuted, fontSize = 12.sp)
        return
    }
    AudioOutputProfile.entries.forEach { profile ->
        val assigned = controller.profileAssignments[profile]
        Text(
            text = profile.label,
            color = if (profile == controller.currentOutputProfile) LumenViolet else Color(0xFFC9A765),
            fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 6.dp, bottom = 3.dp)
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            controller.presets.forEach { preset ->
                val selected = assigned == preset.name
                LumenChip(preset.name, selected) {
                    controller.assignPresetToProfile(profile, if (selected) null else preset.name)
                }
            }
        }
    }
}

// Renders whatever the controller's Visualizer last captured — real data
// from the actual audio stream, not simulated/decorative bars. Android's
// Visualizer.getFft() output is packed as: byte[0] = DC (real) component,
// byte[1] = Nyquist (real) component, then alternating (real, imaginary)
// pairs for each subsequent bin — magnitude per bin is sqrt(re² + im²),
// the standard way to turn that packed format into bar heights.
@Composable
private fun SpectrumVisualizer(fft: ByteArray) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(6.dp)
    ) {
        if (fft.size < 4) {
            Text(
                text = "Waiting for playback…",
                color = TextFaint,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val binCount = (fft.size / 2) - 1
            if (binCount <= 0) return@Canvas
            val barWidth = size.width / binCount
            for (bin in 0 until binCount) {
                val reIndex = (bin + 1) * 2
                val imIndex = reIndex + 1
                if (imIndex >= fft.size) break
                val re = fft[reIndex].toInt()
                val im = fft[imIndex].toInt()
                val magnitude = kotlin.math.sqrt((re * re + im * im).toFloat())
                // Raw magnitude from an 8-bit-per-component capture tops
                // out low; scaled and clamped to fill the bar height
                // reasonably rather than rendering near-invisible slivers.
                val normalized = (magnitude / 40f).coerceIn(0f, 1f)
                val barHeight = size.height * normalized
                drawRect(
                    color = LumenViolet.copy(alpha = 0.85f),
                    topLeft = Offset(bin * barWidth, size.height - barHeight),
                    size = androidx.compose.ui.geometry.Size(barWidth * 0.7f, barHeight)
                )
            }
        }
    }
}

@Composable
private fun FxSliderRow(valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        LumenSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = valueText, color = LumenViolet, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
    }
}

// "31" -> "31", "1000" -> "1k", "16000" -> "16k" — compact labels since
// this column is narrow; matches the abbreviation convention used
// elsewhere for tight-space frequency/size labels in this app.
private fun formatFreqLabel(hz: Int): String =
    if (hz >= 1000) {
        val khz = hz / 1000f
        if (khz == khz.toInt().toFloat()) "${khz.toInt()}k" else "${"%.1f".format(khz)}k"
    } else {
        "$hz"
    }


/**
 * Sits over locked controls: it is the top-most hit target, so the controls underneath receive
 * nothing, and it consumes nothing, so the enclosing scroll still sees every drag and fling.
 */
@Composable
private fun LockedControlsShield(modifier: Modifier) {
    Box(
        modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.changes.any { it.pressed && !it.previousPressed }) {
                        com.sole.cinevault.glasses.GlassesTrace.event("audio locked shield touch")
                    }
                }
            }
        }
    )
}
