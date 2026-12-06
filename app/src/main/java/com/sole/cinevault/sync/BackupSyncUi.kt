package com.sole.cinevault.sync

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.findCineActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BackupSyncActions(val export: () -> Unit, val import: () -> Unit)

private const val MIN_PASSPHRASE = 6

/** Export or import a single passphrase-protected backup file. Also renders its own dialogs. */
@Composable
fun rememberBackupSync(): BackupSyncActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var askExportPass by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun finish(message: String, recreate: Boolean = false) {
        busy = false
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        if (recreate) context.findCineActivity()?.recreate()
    }

    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            runCatching {
                val bytes = SyncEngine.exportBytes(context, exportPass)
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Cannot write the file") }
            }.onSuccess { finish("Backup saved. Keep the passphrase safe.") }
                .onFailure { finish("Backup failed: ${it.message}") }
            exportPass = ""
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> importUri = uri }

    if (askExportPass) {
        PassphraseDialog(
            title = "Protect your backup",
            note = "Choose a passphrase. Without it the file cannot be opened, and nobody can recover it for you.",
            confirm = true,
            onDismiss = { askExportPass = false },
            onDone = { pass, _ ->
                exportPass = pass
                askExportPass = false
                createLauncher.launch("cinevault-backup.cvsync")
            }
        )
    }
    importUri?.let { uri ->
        PassphraseDialog(
            title = "Import backup",
            note = "Merge keeps what is on this device and adds the newest changes. Replace makes this device match the backup.",
            confirm = false,
            offerReplace = true,
            onDismiss = { importUri = null },
            onDone = { pass, replace ->
                importUri = null
                busy = true
                scope.launch {
                    runCatching {
                        val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read the file") }
                        SyncEngine.importBytes(context, bytes, pass, replace)
                    }.onSuccess { finish("Backup imported.", recreate = true) }
                        .onFailure { finish(if (it is WrongPassphraseException) "Wrong passphrase, or not a CineVault backup." else "Import failed: ${it.message}") }
                }
            }
        )
    }
    if (busy) {
        AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text("Working...") }, text = { LinearProgressIndicator() })
    }

    return remember {
        BackupSyncActions(
            export = { askExportPass = true },
            import = { openLauncher.launch(arrayOf("*/*")) }
        )
    }
}

@Composable
fun PassphraseDialog(
    title: String,
    note: String,
    confirm: Boolean,
    onDismiss: () -> Unit,
    onDone: (String, Boolean) -> Unit,
    offerReplace: Boolean = false
) {
    var pass by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }
    val ok = pass.length >= MIN_PASSPHRASE && (!confirm || pass == again)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(note, fontSize = 13.sp)
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, singleLine = true, label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (confirm) {
                    OutlinedTextField(
                        value = again, onValueChange = { again = it }, singleLine = true, label = { Text("Repeat passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = again.isNotEmpty() && again != pass,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                if (offerReplace) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Replace instead of merge", Modifier.weight(1f))
                        Switch(checked = replace, onCheckedChange = { replace = it })
                    }
                }
                if (pass.isNotEmpty() && pass.length < MIN_PASSPHRASE) Text("At least $MIN_PASSPHRASE characters", fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = { onDone(pass, replace) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
