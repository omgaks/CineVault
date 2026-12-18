package com.sole.cinevault.sync

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val MIN_PASSPHRASE = 6

@Composable
fun PassphraseDialog(
    title: String,
    note: String,
    confirm: Boolean,
    onDismiss: () -> Unit,
    onDone: (String, Boolean) -> Unit,
    offerReplace: Boolean = false
) {
    if (com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination.current ==
        com.sole.cinevault.glasses.display.CineVaultRenderDestination.EXTERNAL_DISPLAY) {
        com.sole.cinevault.glasses.display.ProjectedAlertDialog(onDismissRequest = onDismiss,
            title = { Text("Backup and sync") },
            text = { Text("Use Tablet and open Backup and sync there to enter a private passphrase.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
        return
    }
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
