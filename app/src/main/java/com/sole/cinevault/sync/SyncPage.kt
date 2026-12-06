package com.sole.cinevault.sync

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.findCineActivity
import com.sole.cinevault.network.CineVaultQrScanner
import com.sole.cinevault.network.encodeQr
import com.sole.cinevault.profiles.ui.KitButton
import com.sole.cinevault.profiles.ui.PageHeader
import com.sole.cinevault.profiles.ui.staggeredEntrance
import com.sole.cinevault.smb.loadSmbShares
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.SpaceBlack
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextFaint
import com.sole.cinevault.ui.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BackupColor = Color(0xFF81C784)
private val FolderColor = Color(0xFF64B5F6)
private val WifiColor = Color(0xFFBA68C8)

/** One page for every way to keep devices in step. Three cards; tap one to open it. */
@Composable
fun SyncPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableIntStateOf(-1) }
    BackHandler { if (open >= 0) open = -1 else onClose() }

    // Backup file
    var backupNote by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var askExportPass by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var importUri by remember { mutableStateOf<Uri?>(null) }

    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        backupBusy = true
        scope.launch {
            runCatching {
                val bytes = SyncEngine.exportBytes(context, exportPass)
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Cannot write the file") }
            }.onSuccess { backupNote = "Backup saved. Keep the passphrase safe." }
                .onFailure { backupNote = "Backup failed: ${it.message}" }
            backupBusy = false
            exportPass = ""
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> importUri = uri }

    // Folder or NAS
    var folderConfig by remember { mutableStateOf(FolderSyncConfig.load(context)) }
    var folderBusy by remember { mutableStateOf(false) }
    var folderNote by remember { mutableStateOf<String?>(null) }
    var pendingType by remember { mutableStateOf<String?>(null) }
    var pendingRef by remember { mutableStateOf("") }
    var pickShare by remember { mutableStateOf(false) }
    fun runFolder() {
        folderBusy = true
        scope.launch {
            folderNote = FolderSync.run(context)
            folderBusy = false
            folderConfig = FolderSyncConfig.load(context)
        }
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            pendingType = "saf"; pendingRef = uri.toString()
        }
    }

    // Wi-Fi
    var devices by remember { mutableStateOf(PairedDevices.list(context)) }
    var invite by remember { mutableStateOf<PairInvite?>(null) }
    var wifiBusy by remember { mutableStateOf(false) }
    var wifiNote by remember { mutableStateOf<String?>(null) }
    var seenVersion by remember { mutableIntStateOf(WifiSync.pairedVersion) }
    LaunchedEffect(Unit) {
        while (true) {
            if (WifiSync.pairedVersion != seenVersion) {
                seenVersion = WifiSync.pairedVersion
                devices = PairedDevices.list(context)
                if (invite != null) { invite = null; wifiNote = "Device paired." }
            }
            delay(1_000)
        }
    }
    DisposableEffect(Unit) { onDispose { WifiSync.endPairing() } }

    Box(Modifier.fillMaxSize().background(SpaceBlack)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp)) {
            PageHeader("Backup and sync", "No account. Everything is encrypted with a passphrase only you know.", onClose)
            Spacer(Modifier.height(20.dp))

            SyncCard(0, Icons.Rounded.Backup, BackupColor, "Backup file", "Save everything to one file, or load one", open == 0, backupBusy, { open = if (open == 0) -1 else 0 }) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { KitButton("Save backup", accent = BackupColor, enabled = !backupBusy) { backupNote = null; askExportPass = true } }
                    Box(Modifier.weight(1f)) { KitButton("Load backup", accent = BackupColor, filled = false, enabled = !backupBusy) { backupNote = null; openLauncher.launch(arrayOf("*/*")) } }
                }
                Note(backupNote, BackupColor)
                Hint("Includes profiles, history, favourites, matches and settings per film. Network passwords are never included.")
            }
            Spacer(Modifier.height(12.dp))

            val fc = folderConfig
            SyncCard(
                1, Icons.Rounded.Folder, FolderColor, "Folder or NAS",
                if (fc != null) "On · ${FolderSyncConfig.io(context, fc)?.label ?: "not available"}" else "Keep devices in step through a shared folder",
                open == 1, folderBusy, { open = if (open == 1) -1 else 1 }
            ) {
                if (fc != null) {
                    Text(
                        "Last sync ${ago(fc.lastRun)}" + if (fc.lastResult.isNotBlank()) ". ${fc.lastResult}" else "",
                        color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    KitButton(if (folderBusy) "Syncing..." else "Sync now", accent = FolderColor, enabled = !folderBusy) { runFolder() }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { KitButton("Change", accent = FolderColor, filled = false) { FolderSyncConfig.clear(context); folderConfig = null } }
                        Box(Modifier.weight(1f)) { KitButton("Turn off", accent = Color(0xFFE57373), filled = false) { FolderSyncConfig.clear(context); folderConfig = null; folderNote = null } }
                    }
                } else {
                    KitButton("Choose a folder", accent = FolderColor) { treePicker.launch(null) }
                    Spacer(Modifier.height(8.dp))
                    KitButton("Choose a network share", accent = FolderColor, filled = false) { pickShare = !pickShare }
                    AnimatedVisibility(pickShare, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        val shares = remember { loadSmbShares(context) }
                        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (shares.isEmpty()) Hint("No network shares saved yet. Add one in Network first, then come back.")
                            shares.forEach { s ->
                                Text(
                                    "${s.displayName}  (${s.host}/${s.shareName})", color = TextBright, fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth().background(FolderColor.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                        .clickable { pendingType = "smb"; pendingRef = s.id; pickShare = false }.padding(12.dp)
                                )
                            }
                        }
                    }
                }
                Note(folderNote, FolderColor)
                Hint("Each device keeps one encrypted file in the folder and merges the others. Use the same passphrase on every device.")
            }
            Spacer(Modifier.height(12.dp))

            SyncCard(
                2, Icons.Rounded.Wifi, WifiColor, "Wi-Fi pairing",
                if (devices.isEmpty()) "Pair your own devices with a QR code" else "${devices.size} paired · syncs on the same Wi-Fi",
                open == 2, wifiBusy, { open = if (open == 2) -1 else 2 }
            ) {
                devices.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.name, color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("Remove", color = Color(0xFFE57373), fontSize = 12.sp, modifier = Modifier.clickable {
                            PairedDevices.remove(context, d.id); devices = PairedDevices.list(context)
                        }.padding(6.dp))
                    }
                }
                val inv = invite
                if (inv != null) {
                    PairingQr(inv, onExpired = { invite = null; WifiSync.endPairing() }, onCancel = { invite = null; WifiSync.endPairing() })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            KitButton("Show code", accent = WifiColor) {
                                wifiNote = null
                                val i = WifiSync.beginPairing(context)
                                if (i == null) wifiNote = "Connect to Wi-Fi first." else invite = i
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            KitButton("Scan code", accent = WifiColor, filled = false) {
                                wifiNote = null
                                CineVaultQrScanner(context).scan(
                                    onResult = { text ->
                                        val parsed = PairInviteCodec.decode(text)
                                        if (parsed == null) wifiNote = "That is not a CineVault pairing code."
                                        else {
                                            wifiBusy = true
                                            scope.launch {
                                                wifiNote = WifiSync.pairWith(context, parsed)
                                                wifiBusy = false
                                                devices = PairedDevices.list(context)
                                            }
                                        }
                                    },
                                    onError = { wifiNote = it }
                                )
                            }
                        }
                    }
                    if (devices.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        KitButton(if (wifiBusy) "Syncing..." else "Sync now", accent = WifiColor, filled = false, enabled = !wifiBusy) {
                            wifiBusy = true
                            scope.launch { wifiNote = WifiSync.syncAll(context); wifiBusy = false }
                        }
                    }
                }
                Note(wifiNote, WifiColor)
                Hint("Pair once. After that, devices sync directly and encrypted whenever both are on the same Wi-Fi with CineVault open.")
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (askExportPass) {
        PassphraseDialog(
            title = "Protect your backup",
            note = "Choose a passphrase. Without it the file cannot be opened, and nobody can recover it for you.",
            confirm = true, onDismiss = { askExportPass = false },
            onDone = { pass, _ -> exportPass = pass; askExportPass = false; createLauncher.launch("cinevault-backup.cvsync") }
        )
    }
    importUri?.let { uri ->
        PassphraseDialog(
            title = "Load backup",
            note = "Merge keeps what is on this device and adds the newest changes. Replace makes this device match the backup.",
            confirm = false, offerReplace = true, onDismiss = { importUri = null },
            onDone = { pass, replace ->
                importUri = null
                backupBusy = true
                scope.launch {
                    runCatching {
                        val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read the file") }
                        SyncEngine.importBytes(context, bytes, pass, replace)
                    }.onSuccess { backupBusy = false; context.findCineActivity()?.recreate() }
                        .onFailure {
                            backupBusy = false
                            backupNote = if (it is WrongPassphraseException) "Wrong passphrase, or not a CineVault backup." else "Load failed: ${it.message}"
                        }
                }
            }
        )
    }
    pendingType?.let { type ->
        PassphraseDialog(
            title = "Sync passphrase",
            note = "Type the same passphrase on every device. If other devices already sync here, use theirs.",
            confirm = true, onDismiss = { pendingType = null },
            onDone = { pass, _ ->
                FolderSyncConfig.save(context, type, pendingRef, pass)
                folderConfig = FolderSyncConfig.load(context)
                pendingType = null
                runFolder()
            }
        )
    }
}

@Composable
private fun SyncCard(
    index: Int, icon: ImageVector, accent: Color, title: String, subtitle: String,
    expanded: Boolean, busy: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse), label = "pulseAlpha"
    )
    Column(
        Modifier.fillMaxWidth().staggeredEntrance(index)
            .background(accent.copy(alpha = if (expanded) 0.09f else 0.055f), RoundedCornerShape(22.dp))
            .border(1.dp, accent.copy(alpha = if (expanded) 0.32f else 0.14f), RoundedCornerShape(22.dp))
            .animateContentSize()
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(accent.copy(alpha = 0.14f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(26.dp).alpha(if (busy) pulse else 1f))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = TextBright, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(if (busy) "Working..." else subtitle, color = TextMuted, fontSize = 12.sp, maxLines = 2)
            }
        }
        if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = content)
    }
}

@Composable
private fun Note(text: String?, accent: Color) {
    AnimatedVisibility(text != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Text(text.orEmpty(), color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = TextFaint, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 10.dp))
}

/** QR code with a ring that drains as the 3 minute pairing window closes. */
@Composable
private fun PairingQr(inv: PairInvite, onExpired: () -> Unit, onCancel: () -> Unit) {
    val bitmap = remember(inv) { encodeQr(PairInviteCodec.encode(inv), 720) }
    val total = 180f
    var left by remember(inv) { mutableFloatStateOf(((WifiSync.pairingExpiresAt - System.currentTimeMillis()) / 1000f).coerceAtLeast(0f)) }
    LaunchedEffect(inv) {
        while (left > 0f) {
            delay(250)
            left = ((WifiSync.pairingExpiresAt - System.currentTimeMillis()) / 1000f).coerceAtLeast(0f)
        }
        onExpired()
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                drawArc(WifiColor.copy(alpha = 0.15f), 0f, 360f, false, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                drawArc(WifiColor, -90f, 360f * (left / total).coerceIn(0f, 1f), false, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Image(bitmap.asImageBitmap(), "Pairing QR code", Modifier.size(224.dp).background(Color.White, RoundedCornerShape(12.dp)).padding(8.dp))
        }
        val s = left.toInt()
        Text("Scan on the other device. Expires in ${s / 60}:${(s % 60).toString().padStart(2, '0')}", color = TextMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        KitButton("Cancel", accent = WifiColor, filled = false, onClick = onCancel)
    }
}

private fun ago(time: Long): String {
    if (time <= 0L) return "never"
    val m = (System.currentTimeMillis() - time) / 60_000
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        m < 1440 -> "${m / 60} h ago"
        else -> "${m / 1440} d ago"
    }
}
