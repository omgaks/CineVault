package com.sole.cinevault.profiles

import android.content.Context
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.sole.cinevault.findCineActivity
import com.sole.cinevault.ui.theme.CineAccent
import com.sole.cinevault.ui.theme.SpaceBlack

/** Shows the app for the open profile, or the "Who's watching?" screen. A switch rebuilds the whole app. */
@Composable
fun ProfileGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ProfileSession.start(context) }
    val open = ProfileSession.openProfileId
    if (open == null) {
        WhoIsWatchingScreen()
    } else {
        key(open) { content() }
    }
}

@Composable
private fun WhoIsWatchingScreen() {
    val context = LocalContext.current
    val appState = com.sole.cinevault.glasses.display.LocalCineVaultComposeAppState.current
    var profiles by remember { mutableStateOf(ProfileStore.profiles(context)) }
    var pinFor by remember { mutableStateOf<Profile?>(null) }
    var newPinFor by remember { mutableStateOf<Profile?>(null) }

    fun proceed(p: Profile) {
        when {
            // Kids profiles open freely. Adults with a PIN must unlock first.
            p.kind == ProfileKind.ADULT && p.hasPin -> pinFor = p
            // Once a Kids profile exists an adult profile may not stay open to everyone.
            p.kind == ProfileKind.ADULT && ProfileStore.hasKidsProfile(context) -> newPinFor = p
            else -> { appState.onTabSelected(0); ProfileSession.open(context, p.id) }
        }
    }

    Box(Modifier.fillMaxSize().background(SpaceBlack), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("Who's watching?", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(24.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 520.dp)
            ) {
                items(profiles, key = { it.id }) { p ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { proceed(p) }
                    ) {
                        Box(
                            Modifier.size(84.dp).clip(CircleShape)
                                .background(if (p.kind == ProfileKind.KIDS) Color(0xFF3B82F6) else CineAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p.name.take(1).uppercase(), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(p.name, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, maxLines = 1)
                        if (p.kind == ProfileKind.ADULT && p.hasPin) Text("PIN", color = Color(0xFFAAAAAA), fontSize = 11.sp)
                    }
                }
            }
        }
    }

    newPinFor?.let { p ->
        SetPinDialog(
            profile = p,
            onDismiss = { newPinFor = null },
            onDone = { newPinFor = null; appState.onTabSelected(0); ProfileSession.open(context, p.id); profiles = ProfileStore.profiles(context) }
        )
    }
    pinFor?.let { p ->
        PinUnlockDialog(
            profile = p,
            onDismiss = { pinFor = null },
            onUnlocked = { pinFor = null; appState.onTabSelected(0); ProfileSession.open(context, p.id); profiles = ProfileStore.profiles(context) }
        )
    }
}

/** Fingerprint first (when switched on), PIN always available as the fallback. */
@Composable
fun PinUnlockDialog(profile: Profile, onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }

    LaunchedEffect(profile.id) {
        if (profile.biometric) promptBiometric(context, "Unlock ${profile.name}", onUnlocked)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${profile.name}'s PIN") },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8); wrong = false },
                    singleLine = true,
                    isError = wrong,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    label = { Text("PIN") }
                )
                if (wrong) Text("That PIN is not right", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                if (profile.biometric) {
                    TextButton(onClick = { promptBiometric(context, "Unlock ${profile.name}", onUnlocked) }) { Text("Use fingerprint") }
                }
                TextButton(onClick = { forgot = true }) { Text("Forgot PIN?") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (ProfileStore.checkPin(context, profile.id, pin)) onUnlocked() else { wrong = true; pin = "" }
            }) { Text("Unlock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (forgot) {
        var code by remember { mutableStateOf("") }
        var bad by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text("Recovery code") },
            text = {
                Column {
                    Text("Enter the code you wrote down when you set the PIN. The PIN is then removed so you can set a new one.", fontSize = 13.sp)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().take(11); bad = false },
                        singleLine = true,
                        isError = bad,
                        label = { Text("Code") },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (bad) Text("That code is not right", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (ProfileStore.recoverWithCode(context, profile.id, code)) { forgot = false; onUnlocked() } else bad = true
                }) { Text("Recover") }
            },
            dismissButton = { TextButton(onClick = { forgot = false }) { Text("Cancel") } }
        )
    }
}

/** Forces a new PIN on an adult profile that has none, then shows the one-time recovery code. */
@Composable
fun SetPinDialog(profile: Profile, onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var code by remember { mutableStateOf<String?>(null) }
    if (code != null) {
        RecoveryCodeDialog(code!!, onDone)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set a PIN for ${profile.name}") },
        text = {
            Column {
                Text("A Kids profile exists, so adult profiles need a PIN.", fontSize = 13.sp)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    label = { Text("PIN (4 to 8 digits)") },
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = ProfileLogic.isValidPin(pin), onClick = {
                code = ProfileStore.setPin(context, profile.id, pin, false)
            }) { Text("Save PIN") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Shown once. Without the PIN or this code, only clearing the app's data gets back in. */
@Composable
fun RecoveryCodeDialog(code: String, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Write this recovery code down") },
        text = {
            Column {
                Text(code, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("It is shown only once. If you forget the PIN, this code is the only way back in without erasing the app's data.", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("I wrote it down") } }
    )
}

/** Fingerprint or face prompt. The PIN stays the fallback, so the system device PIN is not offered here. */
fun promptBiometric(context: Context, title: String, onSuccess: () -> Unit) {
    val activity = context.findCineActivity() as? FragmentActivity ?: return
    val auth = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
    if (BiometricManager.from(context).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
        Toast.makeText(context, "No fingerprint set up on this device. Use the PIN.", Toast.LENGTH_SHORT).show()
        return
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setNegativeButtonText("Use PIN")
        .setAllowedAuthenticators(auth)
        .build()
    BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(context),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        }
    ).authenticate(info)
}

/** True when this device can use fingerprint or face. */
fun biometricAvailable(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
    ) == BiometricManager.BIOMETRIC_SUCCESS
