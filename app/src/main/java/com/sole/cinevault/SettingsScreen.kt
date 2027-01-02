package com.sole.cinevault

import com.sole.cinevault.glasses.stereo.StereoModeChoice
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Collections
import com.sole.cinevault.collections.loadCollectionPageV2Enabled
import com.sole.cinevault.collections.saveCollectionPageV2Enabled

import com.sole.cinevault.metadata.*
import com.sole.cinevault.library.*
import com.sole.cinevault.smb.*

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import com.sole.cinevault.subtitles.WhisperModelManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.tvmode.TelevisionModeDetector
import com.sole.cinevault.tvmode.TvFocusableSlot
import com.sole.cinevault.ui.theme.*

internal val AshSignatureFont = FontFamily(
    Font(R.font.great_vibes)
)

// ── Accent palette for section icon chips (keeps amber as the anchor, adds variety) ──
private val AccentSupport = GelRose
private val AccentAbout = GelGold
private val AccentPrivacy = GelMint

// Distinct color per folder pill — cycled by position so every added folder
// reads as visually its own thing rather than a uniform list.
private val FolderPillPalette = listOf(
    Color(0xFFFFC94D), // amber-gold
    Color(0xFF6FC3FF), // sky blue
    Color(0xFFC792FF), // violet
    Color(0xFFFF6E8C), // rose
    Color(0xFF7CE0C3), // mint
    Color(0xFFFF9F6E)  // coral
)

// ── Folder type icon heuristic ────────────────────────────────────────────
// Generic Material icons only — deliberately NOT actual TikTok/Instagram
// brand marks (those are trademarked assets, not something to reproduce).
// Matches on the folder's display name, which for Select-Folder entries is
// usually whatever the source app named its export/download folder.
internal fun settingsFolderIconFor(displayName: String): ImageVector {
    val lower = displayName.lowercase()
    return when {
        lower.contains("tiktok") -> Icons.Filled.MusicNote
        lower.contains("instagram") || lower.contains("insta") -> Icons.Filled.PhotoCamera
        lower.contains("whatsapp") -> Icons.Filled.Chat
        lower.contains("camera") || lower.contains("dcim") -> Icons.Filled.CameraAlt
        else -> Icons.Rounded.Folder
    }
}


/** Last Settings section for this app process. Names only; no user data. */
internal object SettingsSectionMemory {
    @Volatile var lastSection: String? = null
}

internal fun restoreSettingsSection(stored: String?, available: List<String>, default: String): String =
    stored?.takeIf { it in available } ?: default

@Composable
fun SettingsScreen(
    // No longer used by any section in this screen (Scan Manager, the only
    // thing that called it, was removed). Left in the signature so the
    // MainActivity.kt call site does not need to change.
    onOpenScanSources: () -> Unit,
    onOpenNetworkHub: () -> Unit,
    onOpenStreamUrl: (String) -> Unit,
    onOpenGlassesGestureTutorial: () -> Unit,
    onOpenLibraryTools: () -> Unit = {},
    onFolderGranted: (RestrictedFolder) -> Unit = {},
    onReplayWelcome: () -> Unit = {}
) {
    val context = LocalContext.current
    var showStreamDialog by remember { mutableStateOf(false) }
    var showCrashLog by remember { mutableStateOf(false) }
    var showResetSettingsConfirm by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    // Survives the Settings screen being rebuilt (glasses window, picker return, navigation),
    // not only saved-state restoration. You & app remains the first-visit default.
    var selectedGroup by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(SettingsGroup.valueOf(restoreSettingsSection(
            SettingsSectionMemory.lastSection, SettingsGroup.values().map { it.name }, SettingsGroup.You.name)))
    }
    SideEffect { SettingsSectionMemory.lastSection = selectedGroup.name }

    var smbShares by remember { mutableStateOf(loadSmbShares(context)) }
    var showSmbDialog by remember { mutableStateOf(false) }
    var editingShare by remember { mutableStateOf<SmbShare?>(null) }

    // Switch and name state lives here (not inside each card) so a Reset can
    // refresh every switch straight away, and so switching panes on a tablet
    // never loses state.
    var metadataFetchEnabled by remember { mutableStateOf(loadMetadataFetchEnabled(context)) }
    var collectionPageV2 by remember { mutableStateOf(loadCollectionPageV2Enabled(context)) }
    var displayName by remember { mutableStateOf(loadDisplayName(context)) }

    // Back always closes the front-most window first (Tutorial has its own
    // handler inside the hub).
    BackHandler(enabled = showStreamDialog) { showStreamDialog = false }
    BackHandler(enabled = showCrashLog) { showCrashLog = false }
    BackHandler(enabled = showResetSettingsConfirm) { showResetSettingsConfirm = false }
    BackHandler(enabled = showSmbDialog) { showSmbDialog = false; editingShare = null }
    BackHandler(enabled = showNameDialog) { showNameDialog = false }

    var restrictedFolders by remember { mutableStateOf(loadRestrictedFolders(context)) }
    var folderPendingRemoval by remember { mutableStateOf<RestrictedFolder?>(null) }
    val restrictedFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        selectedGroup = SettingsGroup.Library
        // WP10 evidence: outcome and counts only, never the folder name or URI.
        com.sole.cinevault.glasses.GlassesTrace.event("folder picker result=${if (uri == null) "cancelled" else "chosen"} kids=${com.sole.cinevault.profiles.ParentalPolicy.isKids}")
        if (uri != null && !com.sole.cinevault.profiles.ParentalPolicy.isKids) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                com.sole.cinevault.glasses.GlassesTrace.event("folder permission persisted")
                val name = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, uri)?.name
                    ?.takeIf { it.isNotBlank() } ?: "Folder"
                addRestrictedFolder(context, name, uri.toString())
                restrictedFolders = loadRestrictedFolders(context)
                val added = restrictedFolders.firstOrNull { it.treeUri == uri.toString() }
                com.sole.cinevault.glasses.GlassesTrace.event("folder saved=${added != null} folders=${restrictedFolders.size} scan=${added != null}")
                added?.let(onFolderGranted)
            } catch (failure: SecurityException) {
                com.sole.cinevault.glasses.GlassesTrace.nonFatal("folder permission", failure)
                Toast.makeText(context, "Read access was not retained. Choose the folder again.", Toast.LENGTH_LONG).show()
            } catch (failure: IllegalArgumentException) {
                com.sole.cinevault.glasses.GlassesTrace.nonFatal("folder permission", failure)
                Toast.makeText(context, "Choose a folder from a supported storage provider.", Toast.LENGTH_LONG).show()
            }
        }
    }
    BackHandler(enabled = folderPendingRemoval != null) { folderPendingRemoval = null }

    val isTelevision = remember { TelevisionModeDetector.isRunningOnTelevision(context) }
    val focusManager = LocalFocusManager.current
    val twoPane = rememberCineWidthClass() == CineWidthClass.Expanded

    val tvKeys: Modifier = if (isTelevision) {
        Modifier.onKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
            when (keyEvent.key) {
                Key.DirectionUp -> { focusManager.moveFocus(FocusDirection.Up); true }
                Key.DirectionDown -> { focusManager.moveFocus(FocusDirection.Down); true }
                Key.DirectionLeft -> { focusManager.moveFocus(FocusDirection.Left); true }
                Key.DirectionRight -> { focusManager.moveFocus(FocusDirection.Right); true }
                else -> false
            }
        }
    } else {
        Modifier
    }

    var showProfiles by remember { mutableStateOf(false) }
    var showSync by remember { mutableStateOf(false) }
    val glassesSection: @Composable () -> Unit = {
        GlassSectionCard(
            title = "Glasses Mode",
            subtitle = "Learn the controls and practice supported head gestures.",
            icon = Icons.Filled.Info,
            accent = AccentAbout,
            showHeader = false
        ) {
            val settingsContext = androidx.compose.ui.platform.LocalContext.current
            androidx.compose.runtime.LaunchedEffect(Unit) { StereoModePrefs.load(settingsContext) }
            Text(text = "Glasses screen size", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Shrinks the app and 2D films on the glasses if the edges are hard to see. 3D side-by-side films always stay full size. Also on the tablet touchpad.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.sole.cinevault.glasses.display.GlassesScreenSizePolicy.STEPS.forEach { step ->
                    CineChip(
                        text = com.sole.cinevault.glasses.display.GlassesScreenSizePolicy.label(step),
                        selected = com.sole.cinevault.glasses.display.GlassesScreenSize.scale == step,
                        onClick = { com.sole.cinevault.glasses.display.GlassesScreenSize.set(settingsContext, step) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.runtime.LaunchedEffect(Unit) { com.sole.cinevault.glasses.halo.PadScrollPrefs.load(settingsContext) }
            Text(text = "Touchpad scroll direction", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Reversed: slide two fingers down to move down the page, left to right to bring the tiles ahead into view. Natural: the page follows your fingers like a phone.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CineChip(
                    text = "Reversed",
                    selected = com.sole.cinevault.glasses.halo.PadScrollPrefs.reversed,
                    onClick = { com.sole.cinevault.glasses.halo.PadScrollPrefs.set(settingsContext, true) },
                )
                CineChip(
                    text = "Natural",
                    selected = !com.sole.cinevault.glasses.halo.PadScrollPrefs.reversed,
                    onClick = { com.sole.cinevault.glasses.halo.PadScrollPrefs.set(settingsContext, false) },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.runtime.LaunchedEffect(Unit) { com.sole.cinevault.glasses.display.GlassesDisplay3d.load(settingsContext) }
            Text(text = "Glasses in their own 3D display mode", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "When the glasses are switched into their own 3D mode the screen looks split in two. CineVault notices that by itself and draws the app once per eye so it stays usable, while 3D films still get the full frame. If it ever misses it, turn this On for the current connection. Also on the tablet touchpad.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CineChip(text = "Off", selected = !com.sole.cinevault.glasses.display.GlassesDisplay3d.enabled, onClick = { com.sole.cinevault.glasses.display.GlassesDisplay3d.set(false) })
                CineChip(text = "On", selected = com.sole.cinevault.glasses.display.GlassesDisplay3d.enabled, onClick = { com.sole.cinevault.glasses.display.GlassesDisplay3d.set(true) })
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Detect the glasses' 3D mode automatically", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CineChip(text = "Off", selected = !com.sole.cinevault.glasses.display.GlassesDisplay3d.autoDetect, onClick = { com.sole.cinevault.glasses.display.GlassesDisplay3d.setAutoDetect(settingsContext, false) })
                CineChip(text = "On", selected = com.sole.cinevault.glasses.display.GlassesDisplay3d.autoDetect, onClick = { com.sole.cinevault.glasses.display.GlassesDisplay3d.setAutoDetect(settingsContext, true) })
            }
            Spacer(modifier = Modifier.height(12.dp))
            var askCalibration by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.sole.cinevault.calibrationAskOnConnect(settingsContext)) }
            Text(text = "Ask to calibrate when glasses connect", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CineChip(text = "Off", selected = !askCalibration, onClick = { askCalibration = false; com.sole.cinevault.setCalibrationAskOnConnect(settingsContext, false) })
                CineChip(text = "On", selected = askCalibration, onClick = { askCalibration = true; com.sole.cinevault.setCalibrationAskOnConnect(settingsContext, true) })
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "Glasses intro and set-up", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            com.sole.cinevault.glasses.LocalAppGlassesSession.current?.let { connected ->
                if (connected.display.isConnected) CineChip("Change display type", false, { connected.reclassify = true })
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Show the welcome tile again, or run the glasses size check again (it appears on the glasses).",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CineChip(text = "Show intro again", selected = false, onClick = { com.sole.cinevault.glasses.GlassesReplay.showIntroAgain() })
                CineChip(text = "Recalibrate", selected = false, onClick = { com.sole.cinevault.glasses.GlassesReplay.recalibrate() })
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "3D video on glasses", color = TextBright, fontSize = CineType.Label, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Auto checks the source. Choose a layout for a film in 3D Layout. Off keeps every film flat.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(StereoModeChoice.AUTO, StereoModeChoice.OFF).forEach { option ->
                    CineChip(
                        text = option.label,
                        selected = StereoModePrefs.choice == option,
                        onClick = { StereoModePrefs.set(settingsContext, option) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            CineChip(
                text = "Swap 3D eyes (SBS / TAB)",
                selected = StereoModePrefs.swapEyesSelected,
                onClick = { StereoModePrefs.setSwapEyes(settingsContext, !StereoModePrefs.swapEyesSelected) },
            )
            Text(
                text = "Reverses eye order for converted top/bottom films only.",
                color = TextMuted,
                fontSize = CineType.Caption,
            )
        }
    }

    val foldersSection: @Composable () -> Unit = {
        GlassSectionCard(title = "Select folders", subtitle = "Kept out of Home & Continue Watching. Still visible in Library and Search.", icon = Icons.Rounded.Folder, accent = AccentSupport) {
            TvFocusableSlot(isTelevision = isTelevision, shape = CircleShape, onActivate = { restrictedFolderPicker.launch(null) }) {
                AddFolderGlowPill {
                    selectedGroup = SettingsGroup.Library
                    com.sole.cinevault.glasses.GlassesTrace.event("folder picker launch")
                    try {
                        restrictedFolderPicker.launch(null)
                    } catch (_: android.content.ActivityNotFoundException) {
                        Toast.makeText(context, "No system folder picker is available.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (restrictedFolders.isEmpty()) {
                Text(text = "No folder added yet.", color = TextMuted, fontSize = CineType.Label)
            } else {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    restrictedFolders.forEachIndexed { index, folder ->
                        FolderNamePill(
                            name = folder.displayName,
                            accent = FolderPillPalette[index % FolderPillPalette.size],
                            onLongPress = { folderPendingRemoval = folder }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = "Tap a folder to remove it (you confirm first; files are never deleted). Added folders scan automatically, including short clips.", color = TextFaint, fontSize = CineType.Caption, lineHeight = 17.sp)
            }
        }
    }

    val secretHelpSection: @Composable () -> Unit = {
        GlassSectionCard(
            title = "Secret folder",
            subtitle = "A locked Library category for private films.",
            icon = Icons.Rounded.Lock,
            accent = AccentPrivacy
        ) {
            Text(
                text = "Open Library and choose the Secret category. It opens with your fingerprint or PIN and locks again when you leave. This is different from Folders, which only hides a folder from Home.",
                color = TextMuted,
                fontSize = CineType.Label,
                lineHeight = 19.sp
            )
        }
    }

    val voiceSection: @Composable () -> Unit = {
        var micDenied by remember { mutableStateOf(false) }
        val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                VoiceRuntime.enabled = true
                saveVoiceEnabled(context, true)
                micDenied = false
            } else {
                micDenied = true
            }
        }
        // Reading this makes the readout below redraw as the numbers change.
        @Suppress("UNUSED_VARIABLE") val readoutTick = VoiceRuntime.statsVersion
        GlassSectionCard(
            title = "Voice (beta)",
            subtitle = "Tap the microphone and say \"play Avengers Endgame\", or say \"Hey CineVault\".",
            icon = Icons.Filled.Mic,
            accent = GelMint
        ) {
            // First time Voice is switched on: say whether the shared Whisper model is already here.
            var voiceWasOn by remember { mutableStateOf(VoiceRuntime.enabled) }
            LaunchedEffect(VoiceRuntime.enabled) {
                if (VoiceRuntime.enabled && !voiceWasOn) {
                    val found = VoiceTranscriber.isReady(context)
                    android.widget.Toast.makeText(
                        context,
                        if (found) "Whisper model found. Voice will reuse it, no second download."
                        else "Whisper model not downloaded. Voice works with your phone's recogniser; Whisper is optional.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                voiceWasOn = VoiceRuntime.enabled
            }
            SettingsSwitchRow(
                title = "Voice control",
                description = "Off by default. Adds a microphone button on Home and Library. Tap it and say what to play. Uses your phone's built-in offline recogniser, or the free speech model that subtitle generation uses (see Speech engine below). Everything is heard on this phone only. Nothing is recorded or sent.",
                checked = VoiceRuntime.enabled,
                isTelevision = isTelevision,
                onCheckedChange = { on ->
                    when {
                        !on -> {
                            VoiceRuntime.enabled = false
                            saveVoiceEnabled(context, false)
                        }
                        hasMicrophonePermission(context) -> {
                            VoiceRuntime.enabled = true
                            saveVoiceEnabled(context, true)
                            micDenied = false
                        }
                        else -> micLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
            if (micDenied) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Voice needs the microphone. Allow it in Android Settings, then switch Voice on again.",
                    color = GelRose,
                    fontSize = CineType.Caption,
                    lineHeight = 17.sp
                )
            }
            if (VoiceRuntime.enabled) {
                Spacer(modifier = Modifier.height(16.dp))
                SettingsSwitchRow(
                    title = "Always listen for the wake word",
                    description = "While CineVault is open and the screen is on, listen for \"Hey CineVault\". Switch this off to use only the microphone button.",
                    checked = VoiceRuntime.wakeListening,
                    isTelevision = isTelevision,
                    onCheckedChange = {
                        VoiceRuntime.wakeListening = it
                        saveVoiceWakeListening(context, it)
                    }
                )
            }
            if (VoiceRuntime.enabled) {
                Spacer(modifier = Modifier.height(16.dp))
                SettingsSwitchRow(
                    title = "Show microphone button",
                    description = "The gold microphone on Home, Library and the player. If the wake word works well for you, switch this off. Saying \"Hey CineVault\" still opens the Listening card.",
                    checked = VoiceRuntime.showMic,
                    isTelevision = isTelevision,
                    onCheckedChange = {
                        VoiceRuntime.showMic = it
                        saveVoiceShowMic(context, it)
                    }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            SettingsSwitchRow(
                title = "Show what I heard",
                description = "Shows the words it heard on the microphone card, and a small note when the wake word is heard.",
                checked = VoiceRuntime.showHeard,
                isTelevision = isTelevision,
                onCheckedChange = {
                    VoiceRuntime.showHeard = it
                    saveVoiceShowHeard(context, it)
                }
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text("Speech engine", color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Which recogniser turns your voice into words. Both work offline and nothing leaves this phone. After the wake word, Whisper double-checks you really said it, if it is downloaded.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            SpeechEngine.values().forEach { engine ->
                Spacer(modifier = Modifier.height(12.dp))
                val selected = VoiceRuntime.engine == engine
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, if (selected) GelGold else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                        .clickable {
                            VoiceRuntime.engine = engine
                            saveVoiceEngine(context, engine)
                        }
                        .padding(14.dp)
                ) {
                    Text(
                        text = (if (selected) "● " else "○ ") + engine.label,
                        color = if (selected) GelGold else TextBright,
                        fontSize = CineType.Body,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(engine.description, color = TextMuted, fontSize = CineType.Caption, lineHeight = 17.sp)
                }
            }
            Text(
                text = if (androidOnDeviceSpeechReady(context)) "This phone: Android's offline recogniser is ready." else "This phone: Android's offline recogniser is not available, so Whisper is used.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
            val whisperReadyNow = VoiceTranscriber.isReady(context)
            Text(
                text = if (whisperReadyNow) "Whisper model: found (${WhisperModelManager.modelDisplayName(context)}). It is shared with subtitle generation, so it is never downloaded twice."
                else "Whisper model: not downloaded. Download it once from Subtitle Studio and Voice will use the same files.",
                color = if (whisperReadyNow) GelMint else TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text("Wake phrases", color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tick one or more. If one doesn't work for you, tick another. At least one stays on.",
                color = TextMuted,
                fontSize = CineType.Caption,
                lineHeight = 17.sp
            )
            VoiceWakePhrase.values().forEach { phrase ->
                Spacer(modifier = Modifier.height(14.dp))
                SettingsSwitchRow(
                    title = phrase.label,
                    description = phrase.description,
                    checked = phrase.id in VoiceRuntime.phraseIds,
                    isTelevision = isTelevision,
                    onCheckedChange = { on ->
                        val next = if (on) VoiceRuntime.phraseIds + phrase.id else VoiceRuntime.phraseIds - phrase.id
                        if (next.isNotEmpty()) {
                            VoiceRuntime.phraseIds = next
                            saveVoicePhraseIds(context, next)
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text("Readout", color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            val stats = VoiceRuntime.stats
            val status = when {
                !VoiceRuntime.enabled -> "Voice is off."
                VoiceRuntime.isListening -> "Listening now."
                VoiceRuntime.lastError != null -> "Couldn't start: ${VoiceRuntime.lastError}"
                else -> "Waiting. It listens when CineVault is open and the screen is on."
            }
            Text(status, color = if (VoiceRuntime.lastError != null && !VoiceRuntime.isListening) GelRose else TextMuted, fontSize = CineType.Label)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Listened: ${formatListened(stats.listenedMs)}", color = TextMuted, fontSize = CineType.Label)
            Text("Speech-like sound present: ${formatPercent(stats.speechShare())} of that time", color = TextMuted, fontSize = CineType.Label)
            Text("Loudest microphone level: ${(stats.peak * 100).toInt()}%${if (stats.listenedMs > 5000 && stats.peak < 0.05f) " (very quiet: this phone's mic gives almost no signal)" else ""}", color = TextMuted, fontSize = CineType.Label)
            Text("Wake-word work: ${formatPercent(stats.processingShare())} of one processor core", color = TextMuted, fontSize = CineType.Label)
            Text("Wake word heard: ${stats.totalHears} times", color = TextMuted, fontSize = CineType.Label)
            Text("Confirmed by the speech check: ${stats.confirmed}, turned away: ${stats.rejected}", color = TextMuted, fontSize = CineType.Label)
            Text(
                "Short phrases the detector missed and could not double-check: ${stats.checksSkipped}" +
                    if (stats.checksSkipped > 0) " (the Whisper speech model is not downloaded; it is the safety net for missed wake words)" else "",
                color = TextMuted, fontSize = CineType.Label
            )
            VoiceWakePhrase.values().filter { stats.hearsFor(it.id) > 0 }.forEach { phrase ->
                Text("   ${phrase.label}: ${stats.hearsFor(phrase.id)}", color = TextFaint, fontSize = CineType.Caption)
            }
            Spacer(modifier = Modifier.height(10.dp))
            TvFocusableSlot(
                isTelevision = isTelevision,
                shape = RoundedCornerShape(50),
                onActivate = { stats.reset(); VoiceRuntime.statsVersion++ }
            ) {
                CineButton(
                    text = "Reset readout",
                    onClick = { stats.reset(); VoiceRuntime.statsVersion++ },
                    style = CineButtonStyle.Secondary
                )
            }
        }
    }

    val aboutSection: @Composable () -> Unit = {
        GlassSectionCard(title = "About", subtitle = "Premium local cinema experience.", icon = Icons.Filled.Info, accent = AccentAbout) {
            val details = "CineVault ${BuildConfig.VERSION_NAME} b${BuildConfig.VERSION_CODE} · ${BuildConfig.BUILD_TYPE} · ${BuildConfig.BUILD_CHANNEL}\n${BuildConfig.BUILD_SHA}\n${android.os.Build.SUPPORTED_ABIS.firstOrNull()} · Android ${android.os.Build.VERSION.RELEASE} API ${android.os.Build.VERSION.SDK_INT}"
            Text(details, color = TextBright, fontSize = CineType.Label)
            androidx.compose.material3.TextButton(onClick = {
                context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                    android.content.ClipData.newPlainText("CineVault build", details))
            }) { Text("Copy build diagnostics") }
            Text("AndroidX Media3 · Apache 2.0 · See the project for FFmpeg build and licence information", color = TextMuted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Filled.Info, contentDescription = null, tint = AccentAbout, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = "CineVault v${appVersionName(context)}", color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Your personal cinema, built from the ground up. Play straight from local storage, a USB drive, or a NAS over SMB, with real decoding for DTS, TrueHD and the formats most players choke on. TMDB and OMDB automatically bring in posters, cast, genres, collections, and IMDb/Rotten Tomatoes ratings for everything you own. A cinematic glass-and-amber design throughout, gesture-driven playback, and a private Select Folder space that stays exactly that.",
                color = TextMuted, fontSize = CineType.Label, lineHeight = 19.sp
            )
        }
    }

    var reducePlayerMotion by remember { mutableStateOf(loadReduceMotion(context)) }
    var visualPictureCheck by remember { mutableStateOf(com.sole.cinevault.picture.visual.PictureVisualGate.isEnabled(context)) }
    var libraryStyle by remember { mutableStateOf(LibraryStyleStore.load(context)) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val glassesSession = com.sole.cinevault.glasses.LocalAppGlassesSession.current
    val kids = com.sole.cinevault.profiles.ParentalPolicy.isKids
    val frameRate = if (android.os.Build.VERSION.SDK_INT >= 30) refreshPreference() else null

    // Every setting once, in five groups. The handlers are the ones each setting always had.
    val items = buildList {
        val library = SettingsGroup.Library
        add(SettingItem(library, "Folders", "Where CineVault looks for films", when (restrictedFolders.size) {
            0 -> "None added"; 1 -> "1 folder"; else -> "${restrictedFolders.size} folders" }, "select add remove storage", body = foldersSection))
        add(SettingItem(library, "Library style", "How your films are shown", libraryStyle.label, "classic mosaic list view grid") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryViewMode.entries.forEach { mode ->
                    CineChip(mode.label.removePrefix("CV "), libraryStyle == mode, { libraryStyle = mode; LibraryStyleStore.save(context, mode) })
                }
            }
        })
        add(SettingItem(library, "Posters and details online", "From TMDB and OMDb. Off uses only what is saved", words = "metadata ratings cast genre fetch",
            checked = metadataFetchEnabled, onCheck = { metadataFetchEnabled = it; saveMetadataFetchEnabled(context, it) }))
        add(SettingItem(library, "Show missing films in a series", "Films you don't own yet, in release order", words = "collection franchise",
            checked = collectionPageV2, onCheck = { collectionPageV2 = it; saveCollectionPageV2Enabled(context, it) }))
        add(SettingItem(library, "Artwork and matches", "Use pictures kept beside your films, and fix doubtful matches", words = "library tools nfo poster", onOpen = onOpenLibraryTools))
        add(SettingItem(library, "Secret folder", "Opens with your fingerprint or PIN", words = "private lock hide", body = secretHelpSection))

        val network = SettingsGroup.Network
        add(SettingItem(network, "Network", "Devices, servers and sharing", if (smbShares.isEmpty()) "Open" else "${smbShares.size} saved",
            "smb nas webdav sftp jellyfin emby dlna tv cast share qr", onOpen = onOpenNetworkHub))
        add(SettingItem(network, "Play a link", "A direct MP4, M3U8 or WEBM address", words = "stream url web", onOpen = { showStreamDialog = true }))
        if (!kids) add(SettingItem(network, "Remote control", "Control a TV or a receiver from here", words = "infrared ir volume", body = { SessionRemote() }))

        val playback = SettingsGroup.Playback
        add(SettingItem(playback, "Sound output", "Where the film's sound plays", words = "speaker bluetooth headphones audio hdmi", body = { com.sole.cinevault.glasses.audio.AudioOutputButton() }))
        if (frameRate != null) add(SettingItem(playback, "Match the film's frame rate", "Only when the screen can do it without going black", words = "refresh hz smooth seamless",
            checked = frameRate.first, onCheck = { frameRate.second(it) }))
        add(SettingItem(playback, "Look at the film for Auto picture", "Studies six small frames on this device. Starts with the next film", words = "enhance anime experimental visual",
            checked = visualPictureCheck, onCheck = { visualPictureCheck = it; com.sole.cinevault.picture.visual.PictureVisualGate.setEnabled(context, it) }))
        add(SettingItem(playback, "Less motion", "Pills and buttons appear without rolling or floating", words = "reduce animation",
            checked = reducePlayerMotion, onCheck = { reducePlayerMotion = it; saveReduceMotion(context, it) }))
        add(SettingItem(playback, "Subtitles, sound effects and picture", "These live in the player, under Studios", words = "sub studio sound fx equaliser audio") {
            Text("Open a film and tap Studios. Your choices are remembered there.", color = TextMuted, fontSize = CineType.Label, lineHeight = 19.sp)
        })

        val glasses = SettingsGroup.Glasses
        add(SettingItem(glasses, "Glasses", "Screen size, 3D, scrolling, calibration", if (glassesSession?.display?.isConnected == true) "Connected" else "Not connected",
            "rayneo xreal swap eyes stereo scroll direction calibrate intro", body = glassesSection))
        if (glassesSession != null) add(SettingItem(glasses, "Nod to play and pause", "Nod twice while the glasses are on", words = "head gesture double",
            checked = glassesSession.nodEnabled, onCheck = {
                glassesSession.nodEnabled = it
                context.getSharedPreferences("cinema_input", 0).edit().putBoolean("double_nod", it).apply()
            }))
        add(SettingItem(glasses, "Gesture practice", "Learn the touchpad, nod and shake", words = "tutorial pointer pad", onOpen = onOpenGlassesGestureTutorial))
        add(SettingItem(glasses, "Voice", "Tap the microphone or say \u201CHey CineVault\u201D", if (VoiceRuntime.enabled) "On" else "Off", "microphone wake word whisper speech hey", body = voiceSection))
        if (!kids && glassesSession != null) {
            add(SettingItem(glasses, "Capture Studio", "Pictures, videos and traces", words = "screenshot record gallery history trace", onOpen = { glassesSession.openCapture() }))
            add(SettingItem(glasses, "Test Lab", "Check that everything works, step by step", words = "test diagnose", onOpen = { glassesSession.openCapture(lab = true) }))
        }

        val you = SettingsGroup.You
        add(SettingItem(you, "Your name", "Used in the Home greeting", displayName.ifBlank { "Add" }, "greeting", onOpen = { showNameDialog = true }))
        add(SettingItem(you, "Profiles", "PIN, fingerprint and Kids limits", com.sole.cinevault.profiles.ProfileStore.active(context).name, "children parental user", onOpen = { showProfiles = true }))
        add(SettingItem(you, "Backup and sync", "Always encrypted with your own passphrase", words = "restore export wifi pairing nas", onOpen = { showSync = true }))
        if (BuildConfig.TRAKT_CLIENT_ID.isNotBlank() && !kids) add(SettingItem(you, "Trakt", "Send your progress, only when you choose", words = "watchlist account", body = { TraktPanel() }))
        add(SettingItem(you, "Problem reports", "View, copy, save or share", words = "crash log diagnostics session error", onOpen = { showCrashLog = true }))
        add(SettingItem(you, "Guides", "Short help for every part", "${TUTORIAL_GUIDES.size} guides", "tutorial help how", onOpen = { showTutorial = true }))
        add(SettingItem(you, "Welcome tour", "See the first-run tour again", words = "replay intro onboarding", onOpen = onReplayWelcome))
        add(SettingItem(you, "About", "Version and licences", "v${appVersionName(context)}", "build licence", body = aboutSection))
        add(SettingItem(you, "Support CineVault", "Buy me a coffee", words = "donate thank", onOpen = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.buymeacoffee.com/")))
        }))
        add(SettingItem(you, "Reset settings", "Films, history, favourites and folders stay", words = "default restore", onOpen = { showResetSettingsConfirm = true }))
    }
    val found = if (query.isBlank()) null else items.filter { settingMatches(it.title, it.detail, it.words, query) }
    // On a phone the five groups come first and one tap opens a group; a tablet shows both side by side.
    var pageOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !twoPane && pageOpen && query.isBlank()) { pageOpen = false }

    Box(modifier = Modifier.fillMaxSize().background(SpaceBlack)) {
        val results: @Composable () -> Unit = {
            if (found != null) {
                if (found.isEmpty()) Text("No setting has that word. Try \u201Csound\u201D or \u201C3D\u201D.", color = TextMuted, fontSize = CineType.Label)
                else SettingsRows(found)
            }
        }
        val header: @Composable () -> Unit = {
            Text(text = "Settings", color = TextBright, fontFamily = NewsreaderFamily, fontSize = CineType.Display)
            val profile = com.sole.cinevault.profiles.ProfileStore.active(context)
            Row(Modifier.fillMaxWidth().cineCard(radius = 18.dp).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(profile.name, color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Bold)
                    Text("Watching now", color = TextMuted, fontSize = CineType.Caption)
                }
                CineChip("Switch", false, { com.sole.cinevault.profiles.ProfileSession.showPicker() })
            }
            SettingsSearchField(query) { query = it }
        }
        if (twoPane) {
            Row(modifier = Modifier.fillMaxSize().then(tvKeys)) {
                Column(
                    modifier = Modifier.width(330.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, top = 20.dp, end = 8.dp, bottom = 90.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    header()
                    SettingsGroup.entries.forEach { group ->
                        SettingsGroupTile(group, found == null && group == selectedGroup) { query = ""; selectedGroup = group }
                    }
                }
                androidx.compose.runtime.key(found == null, selectedGroup) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                            .padding(start = 12.dp, top = 24.dp, end = 24.dp, bottom = 90.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (found != null) results() else {
                            Text(selectedGroup.title, color = TextBright, fontSize = CineType.Section, fontWeight = FontWeight.Bold)
                            SettingsRows(items.filter { it.group == selectedGroup })
                        }
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                androidx.compose.runtime.key(found == null && pageOpen) {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).then(tvKeys),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (found == null && pageOpen) {
                            SettingsBackRow(selectedGroup.title) { pageOpen = false }
                            SettingsRows(items.filter { it.group == selectedGroup })
                        } else {
                            header()
                            if (found != null) results() else {
                                SettingsGroup.entries.forEach { group -> SettingsGroupTile(group, false) { selectedGroup = group; pageOpen = true } }
                                SignatureFooter()
                            }
                        }
                        Spacer(modifier = Modifier.height(90.dp))
                    }
                }
            }
        }

        // Stream URL dialog
        if (showStreamDialog) {
            StreamUrlDialog(
                onDismiss = { showStreamDialog = false },
                onPlayUrl = { url ->
                    showStreamDialog = false
                    onOpenStreamUrl(url)
                }
            )
        }

        // SMB share add/edit dialog
        if (showSmbDialog) {
            SmbShareDialog(
                existing = editingShare,
                onDismiss = { showSmbDialog = false; editingShare = null },
                onSave = { share ->
                    addOrUpdateSmbShare(context, share)
                    smbShares = loadSmbShares(context)
                    showSmbDialog = false
                    editingShare = null
                }
            )
        }

        // Crash log: Copy and Share keep it open. Clear asks twice.
        if (showCrashLog) {
            var section by remember { mutableStateOf("Crashes") }
            val scope = rememberCoroutineScope()
            val trace = com.sole.cinevault.glasses.GlassesTrace
            val logText by androidx.compose.runtime.produceState("", section) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    when (section) {
                        "Session" -> trace.currentText()
                        "History" -> trace.history(context)
                        else -> readCrashLog(context)
                    }
                }
            }
            var confirmClear by remember(showCrashLog) { mutableStateOf(false) }
            val closeLogFocusRequester = remember { FocusRequester() }
            if (isTelevision) {
                LaunchedEffect(showCrashLog) {
                    closeLogFocusRequester.requestFocus()
                }
            }
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.70f)).clickable { showCrashLog = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .widthIn(max = 560.dp)
                        .heightIn(max = 520.dp)
                        .glassPanel(cornerRadius = 24.dp, fill = SpaceMid.copy(alpha = 0.98f))
                        .clickable(enabled = false) { }
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "Diagnostics", color = TextBright, fontSize = CineType.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        CineCloseButton(onClick = { showCrashLog = false })
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    // B12-06: the latest manual trace, findable on the tablet without glasses.
                    LaunchedEffect(showCrashLog) {
                        com.sole.cinevault.glasses.capture.GlassesCapture.recoverInterruptedTraces(context)
                    }
                    com.sole.cinevault.glasses.capture.TraceControls()
                    com.sole.cinevault.glasses.capture.LatestTraceActions()
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Crashes", "Session", "History").forEach { label ->
                            CineChip(text = label, selected = section == label, onClick = {
                                confirmClear = false
                                section = label
                            })
                        }
                    }
                    Box(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Text(
                            text = logText.ifBlank { if (section == "Crashes") "No crashes logged yet." else "Nothing recorded yet." },
                            color = TextMuted, fontSize = CineType.Caption, lineHeight = 16.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    val onCopyClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("CineVault $section", logText.ifBlank { "Nothing recorded yet." }))
                        Toast.makeText(context, "$section copied", Toast.LENGTH_SHORT).show()
                    }
                    // Saves the visible section as a text file in Downloads/CineVault/Traces.
                    val onExportClick: () -> Unit = {
                        val text = logText
                        if (android.os.Build.VERSION.SDK_INT < 29) {
                            Toast.makeText(context, "Export needs Android 10 or newer · use Share", Toast.LENGTH_LONG).show()
                        } else if (text.isBlank()) {
                            Toast.makeText(context, "Nothing to export yet", Toast.LENGTH_SHORT).show()
                        } else {
                            val name = com.sole.cinevault.glasses.capture.traceFileName(
                                BuildConfig.VERSION_CODE, section, System.currentTimeMillis())
                            scope.launch {
                                val message = try {
                                    val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.sole.cinevault.glasses.capture.exportTraceToDownloads(context.applicationContext, name, text)
                                    }
                                    "Saved to ${saved.location} · ${saved.name}"
                                } catch (failure: Exception) {
                                    com.sole.cinevault.glasses.GlassesTrace.nonFatal("diagnostics export", failure)
                                    "Export failed · check free space, or use Share"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    val onShareClick = { shareCrashReport(context, logText) }
                    val onClearLogClick = {
                        if (confirmClear) {
                            when (section) {
                                "Session" -> trace.clear()
                                "History" -> trace.clearHistory(context)
                                else -> clearCrashLog(context)
                            }
                            showCrashLog = false
                        } else {
                            confirmClear = true
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.then(
                            if (isTelevision) {
                                Modifier.onKeyEvent { keyEvent ->
                                    if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
                                    when (keyEvent.key) {
                                        Key.DirectionLeft -> { focusManager.moveFocus(FocusDirection.Left); true }
                                        Key.DirectionRight -> { focusManager.moveFocus(FocusDirection.Right); true }
                                        else -> false
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                    ) {
                        TvFocusableSlot(isTelevision = isTelevision, focusRequester = closeLogFocusRequester, shape = RoundedCornerShape(50), onActivate = onShareClick) {
                            CineButton(text = "Share", onClick = onShareClick)
                        }
                        TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = onCopyClick) {
                            CineButton(text = "Copy", onClick = onCopyClick, style = CineButtonStyle.Secondary)
                        }
                        TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = onExportClick) {
                            CineButton(text = "Export", onClick = onExportClick, style = CineButtonStyle.Secondary)
                        }
                        TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = onClearLogClick) {
                            CineButton(
                                text = if (confirmClear) "Tap again to clear" else "Clear log",
                                onClick = onClearLogClick,
                                style = CineButtonStyle.Danger
                            )
                        }
                    }
                }
            }
        }

        // Reset: risky, so buttons only. A stray tap outside does nothing.
        if (showResetSettingsConfirm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(enabled = false) { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .widthIn(max = 360.dp)
                        .glassPanel(cornerRadius = 24.dp, fill = SpaceMid.copy(alpha = 0.98f))
                        .padding(20.dp)
                ) {
                    Text(text = "Reset CineVault settings?", color = TextBright, fontSize = CineType.Title, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Subtitle, audio, glasses and display preferences, plus the Fetch online metadata and New collection page switches, will return to defaults. Your library, watch history, favourites, selected folders, your name, downloaded subtitles and AI subtitles stay untouched.",
                        color = TextMuted, fontSize = CineType.Label, lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    val onCancelReset = { showResetSettingsConfirm = false }
                    val onConfirmReset = {
                        resetCineVaultSettings(context)
                        // Re-read so the switches show their new state at once.
                        metadataFetchEnabled = loadMetadataFetchEnabled(context)
                        collectionPageV2 = loadCollectionPageV2Enabled(context)
                        VoiceRuntime.loadFrom(context)
                        showResetSettingsConfirm = false
                        Toast.makeText(context, "CineVault settings reset", Toast.LENGTH_SHORT).show()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = onCancelReset) {
                            CineButton(text = "Cancel", onClick = onCancelReset, style = CineButtonStyle.Secondary)
                        }
                        TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = onConfirmReset) {
                            CineButton(text = "Reset", onClick = onConfirmReset, style = CineButtonStyle.Danger)
                        }
                    }
                }
            }
        }

        // Folder removal: risky, so buttons only.
        val target = folderPendingRemoval
        if (target != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)).clickable(enabled = false) { },
                contentAlignment = Alignment.Center
            ) {
                CineExperiencePanel(
                    icon = androidx.compose.material.icons.Icons.Rounded.FolderOff,
                    accent = GelGold,
                    title = "Remove this folder?",
                    body = "“${target.displayName}” will no longer appear in CineVault. The files inside it stay where they are.",
                    modifier = Modifier.padding(16.dp),
                    actions = listOf(
                        ExperienceAction("Cancel") { folderPendingRemoval = null },
                        ExperienceAction("Remove", danger = true) {
                            removeRestrictedFolder(context, target.id)
                            restrictedFolders = loadRestrictedFolders(context)
                            folderPendingRemoval = null
                        },
                    ),
                )
            }
        }

        if (showNameDialog) {
            SettingsNameDialog(
                initial = displayName,
                onSave = { raw ->
                    saveDisplayName(context, raw)
                    displayName = loadDisplayName(context)
                    showNameDialog = false
                },
                onDismiss = { showNameDialog = false }
            )
        }

        if (showSync) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                com.sole.cinevault.sync.SyncPage(onClose = { showSync = false })
            }
        }

        if (showProfiles) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                com.sole.cinevault.profiles.ui.ProfilesPage(onClose = { showProfiles = false })
            }
        }

        if (showTutorial) {
            TutorialHubScreen(
                onClose = { showTutorial = false },
                onTry = { destination ->
                    showTutorial = false
                    when (destination) {
                        TutorialTry.GlassesPractice -> onOpenGlassesGestureTutorial()
                        TutorialTry.NetworkHub -> onOpenNetworkHub()
                        TutorialTry.None -> Unit
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    isTelevision: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = description, color = TextMuted, fontSize = CineType.Caption, lineHeight = 17.sp)
        }
        Spacer(modifier = Modifier.width(12.dp))
        TvFocusableSlot(
            isTelevision = isTelevision,
            shape = RoundedCornerShape(50),
            onActivate = { onCheckedChange(!checked) }
        ) {
            CineToggle(checked = checked, onCheckedChange = onCheckedChange, showLabel = true)
        }
    }
}

/**
 * "Your name" window. Typing never loses words: a tap outside only closes it
 * when nothing has been changed. The close button is always top right.
 */
@Composable
private fun SettingsNameDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable { if (text == initial) onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 360.dp)
                .glassPanel(cornerRadius = 24.dp, fill = SpaceMid.copy(alpha = 0.98f))
                .clickable(enabled = false) { }
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Your name", color = TextBright, fontSize = CineType.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                CineCloseButton(onClick = onDismiss)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Shown in the Home greeting. Leave it empty for no name.",
                color = TextMuted, fontSize = CineType.Label, lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MAX_DISPLAY_NAME_LENGTH) },
                singleLine = true,
                placeholder = { Text("Your first name") },
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = AmberCore,
                    unfocusedBorderColor = Color.Gray,
                    cursorColor = AmberCore
                )
            )
            Spacer(modifier = Modifier.height(16.dp))
            CineButton(text = "Save", onClick = { onSave(text) })
        }
    }
}
