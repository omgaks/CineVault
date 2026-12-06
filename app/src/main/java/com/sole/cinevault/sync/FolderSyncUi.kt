package com.sole.cinevault.sync

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.smb.SmbShare
import com.sole.cinevault.smb.loadSmbShares
import kotlinx.coroutines.launch

/** Folder or NAS sync: pick a place once, then sync now or let it run when the app opens. */
@Composable
fun rememberFolderSync(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showMain by remember { mutableStateOf(false) }
    var pendingType by remember { mutableStateOf<String?>(null) }
    var pendingRef by remember { mutableStateOf("") }
    var pickShare by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(FolderSyncConfig.load(context)) }
    var running by remember { mutableStateOf(false) }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            pendingType = "saf"
            pendingRef = uri.toString()
        }
    }

    fun runNow() {
        running = true
        scope.launch {
            val message = FolderSync.run(context)
            running = false
            config = FolderSyncConfig.load(context)
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    if (showMain) {
        val c = config
        AlertDialog(
            onDismissRequest = { showMain = false },
            title = { Text("Folder or NAS sync") },
            text = {
                Column {
                    Text(
                        "Each device keeps one encrypted file in the same folder and merges the others it finds. No account, no server. Use the same passphrase on every device.",
                        fontSize = 13.sp
                    )
                    if (c != null) {
                        val label = FolderSyncConfig.io(context, c)?.label ?: "(not available)"
                        Text("Syncing with: $label", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                        if (c.lastResult.isNotBlank()) Text(c.lastResult, fontSize = 12.sp)
                    }
                    TextButton(onClick = { treePicker.launch(null) }) { Text("Choose a folder") }
                    TextButton(onClick = { pickShare = true }) { Text("Choose a network share") }
                    if (c != null) {
                        TextButton(enabled = !running, onClick = { runNow() }) { Text(if (running) "Syncing..." else "Sync now") }
                        TextButton(onClick = { FolderSyncConfig.clear(context); config = null }) { Text("Turn off") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMain = false }) { Text("Done") } }
        )
    }

    if (pickShare) {
        val shares: List<SmbShare> = remember { loadSmbShares(context) }
        AlertDialog(
            onDismissRequest = { pickShare = false },
            title = { Text("Network share") },
            text = {
                if (shares.isEmpty()) {
                    Text("No network shares saved yet. Add one in Network first, then come back.", fontSize = 13.sp)
                } else {
                    Column {
                        Text("A folder named CineVaultSync is created on the share.", fontSize = 13.sp)
                        shares.forEach { s ->
                            TextButton(onClick = { pendingType = "smb"; pendingRef = s.id; pickShare = false }) {
                                Text("${s.displayName}  (${s.host}/${s.shareName})")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickShare = false }) { Text("Close") } }
        )
    }

    pendingType?.let { type ->
        PassphraseDialog(
            title = "Sync passphrase",
            note = "Type the same passphrase on every device. If other devices already sync here, use theirs.",
            confirm = true,
            onDismiss = { pendingType = null },
            onDone = { pass, _ ->
                FolderSyncConfig.save(context, type, pendingRef, pass)
                config = FolderSyncConfig.load(context)
                pendingType = null
                runNow()
            }
        )
    }

    return { showMain = true }
}
