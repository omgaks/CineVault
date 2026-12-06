package com.sole.cinevault.profiles

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

/** Add, rename, delete profiles and set each adult's PIN and fingerprint option. */
@Composable
fun ProfileManagerDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var profiles by remember { mutableStateOf(ProfileStore.profiles(context)) }
    var editing by remember { mutableStateOf<Profile?>(null) }
    var adding by remember { mutableStateOf(false) }
    fun refresh() { profiles = ProfileStore.profiles(context) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Profiles") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                profiles.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 16.sp)
                            Text(
                                (if (p.kind == ProfileKind.KIDS) "Kids" else "Adult") + if (p.hasPin) " · PIN" + (if (p.biometric) " + fingerprint" else "") else "",
                                fontSize = 12.sp
                            )
                        }
                        TextButton(onClick = { editing = p }) { Text("Edit") }
                    }
                }
                TextButton(onClick = { adding = true }) { Text("Add profile") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } }
    )

    if (adding) {
        AddProfileDialog(
            onDismiss = { adding = false },
            onAdd = { name, kind -> ProfileStore.add(context, name, kind); adding = false; refresh() }
        )
    }
    editing?.let { p ->
        EditProfileDialog(
            profile = p,
            onDismiss = { editing = null; refresh() }
        )
    }
}

@Composable
private fun AddProfileDialog(onDismiss: () -> Unit, onAdd: (String, ProfileKind) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kids by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New profile") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text("Name") })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Kids profile", Modifier.weight(1f))
                    Switch(checked = kids, onCheckedChange = { kids = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, if (kids) ProfileKind.KIDS else ProfileKind.ADULT) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditProfileDialog(profile: Profile, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(profile.name) }
    var pin by remember { mutableStateOf("") }
    var biometric by remember { mutableStateOf(profile.biometric) }
    var confirmDelete by remember { mutableStateOf(false) }
    val canUseBiometric = remember { biometricAvailable(context) }
    val isAdult = profile.kind == ProfileKind.ADULT

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${profile.name}") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text("Name") })
                if (isAdult) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        label = { Text(if (profile.hasPin) "New PIN (leave empty to keep)" else "PIN (4 to 8 digits)") },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (canUseBiometric) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Text("Unlock with fingerprint", Modifier.weight(1f))
                            Switch(checked = biometric, onCheckedChange = { biometric = it })
                        }
                    }
                    if (profile.hasPin) {
                        TextButton(onClick = {
                            ProfileStore.setPin(context, profile.id, null, false); onDismiss()
                        }) { Text("Remove PIN") }
                    }
                }
                if (profile.id != MAIN_PROFILE_ID) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete profile") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                ProfileStore.rename(context, profile.id, name)
                when {
                    pin.isNotEmpty() && ProfileLogic.isValidPin(pin) ->
                        ProfileStore.setPin(context, profile.id, pin, biometric && canUseBiometric)
                    pin.isEmpty() && profile.hasPin && biometric != profile.biometric ->
                        ProfileStore.profiles(context).firstOrNull { it.id == profile.id }
                            ?.let { ProfileStore.update(context, it.copy(biometric = biometric)) }
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${profile.name}?") },
            text = { Text("Its history, favourites and saved settings are removed. Your library and files are not touched.") },
            confirmButton = {
                TextButton(onClick = { ProfileStore.delete(context, profile.id); confirmDelete = false; onDismiss() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
