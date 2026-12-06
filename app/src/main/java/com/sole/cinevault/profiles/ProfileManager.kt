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
    var needPinFirst by remember { mutableStateOf<List<Profile>>(emptyList()) }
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
            onAdd = { name, kind ->
                val missing = if (kind == ProfileKind.KIDS) ProfileStore.adultsWithoutPin(context) else emptyList()
                if (missing.isNotEmpty()) {
                    needPinFirst = missing
                } else {
                    ProfileStore.add(context, name, kind)
                    refresh()
                }
                adding = false
            }
        )
    }
    if (needPinFirst.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { needPinFirst = emptyList() },
            title = { Text("Set a PIN first") },
            text = { Text("A Kids profile needs adult profiles to be protected. Set a PIN on ${needPinFirst.joinToString { it.name }} (Edit), then add the Kids profile.") },
            confirmButton = { TextButton(onClick = { needPinFirst = emptyList() }) { Text("OK") } }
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
    var recoveryCode by remember { mutableStateOf<String?>(null) }
    var showApproved by remember { mutableStateOf(false) }
    var ceiling by remember { mutableStateOf(ParentalRulesStore.ceilingOf(context, profile.id)) }
    val kidsExist = remember { ProfileStore.hasKidsProfile(context) }
    val canUseBiometric = remember { biometricAvailable(context) }
    val isAdult = profile.kind == ProfileKind.ADULT

    recoveryCode?.let { RecoveryCodeDialog(it) { recoveryCode = null; onDismiss() } }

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
                    if (profile.hasPin && !kidsExist) {
                        TextButton(onClick = {
                            ProfileStore.setPin(context, profile.id, null, false); onDismiss()
                        }) { Text("Remove PIN") }
                    }
                }
                if (profile.kind == ProfileKind.KIDS) {
                    Text("Highest rating allowed", modifier = Modifier.padding(top = 12.dp), fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ParentalLogic.ceilings.forEach { (label, rank) ->
                            FilterChip(selected = ceiling == rank, onClick = { ceiling = rank }, label = { Text(label) })
                        }
                    }
                    Text("US ratings from TMDB. Titles without a rating stay hidden unless approved.", fontSize = 11.sp)
                    TextButton(onClick = { showApproved = true }) {
                        Text("Approved list (${ParentalRulesStore.approvedOf(context, profile.id).size})")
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
                if (profile.kind == ProfileKind.KIDS) {
                    ParentalRulesStore.save(context, profile.id, ceiling, ParentalRulesStore.approvedOf(context, profile.id))
                }
                var shownCode = false
                when {
                    pin.isNotEmpty() && ProfileLogic.isValidPin(pin) -> {
                        recoveryCode = ProfileStore.setPin(context, profile.id, pin, biometric && canUseBiometric)
                        shownCode = recoveryCode != null
                    }
                    pin.isEmpty() && profile.hasPin && biometric != profile.biometric ->
                        ProfileStore.profiles(context).firstOrNull { it.id == profile.id }
                            ?.let { ProfileStore.update(context, it.copy(biometric = biometric)) }
                }
                if (!shownCode) onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showApproved) {
        ApprovedListDialog(profile.id) { showApproved = false }
    }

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

/** An adult ticks the folders, series and films a child may see, whatever their rating. */
@Composable
private fun ApprovedListDialog(profileId: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var approved by remember { mutableStateOf(ParentalRulesStore.approvedOf(context, profileId)) }
    var library by remember { mutableStateOf<List<com.sole.cinevault.VideoWithMetadata>?>(null) }
    LaunchedEffect(Unit) {
        library = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.sole.cinevault.library.loadLibraryCache(context)?.videos.orEmpty()
        }
    }
    val items = library
    val folders = remember(items) {
        items.orEmpty().map { it.video.folderPath }.filter { it.isNotBlank() }.distinct()
            .map { ParentalLogic.folderKey(it) to (it.trimEnd('/').substringAfterLast('/').ifBlank { it }) }
            .sortedBy { it.second.lowercase() }
    }
    val shows = remember(items) {
        items.orEmpty().filter { it.type == "tv" }.map { it.title }.distinct()
            .map { ParentalLogic.showKey(it) to it }.sortedBy { it.second.lowercase() }
    }
    val films = remember(items) {
        items.orEmpty().filter { it.type != "tv" }.map { ParentalLogic.filmKey(it.video.path) to it.title.ifBlank { it.video.name } }
            .sortedBy { it.second.lowercase() }
    }
    fun toggle(key: String) { approved = if (key in approved) approved - key else approved + key }
    @Composable
    fun section(title: String, rows: List<Pair<String, String>>) {
        if (rows.isEmpty()) return
        Text(title, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        rows.forEach { (key, label) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = key in approved, onCheckedChange = { toggle(key) })
                Text(label, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Approved list") },
        text = {
            if (items == null) {
                Text("Loading your library...")
            } else {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    section("Folders (everything inside)", folders)
                    section("Series", shows)
                    section("Films", films)
                    if (folders.isEmpty() && shows.isEmpty() && films.isEmpty()) Text("Your library is empty. Scan it first.")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                ParentalRulesStore.save(context, profileId, ParentalRulesStore.ceilingOf(context, profileId), approved)
                onClose()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}
