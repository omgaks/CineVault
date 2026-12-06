package com.sole.cinevault.profiles

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.sole.cinevault.findCineActivity
import com.sole.cinevault.profiles.ui.KitButton
import com.sole.cinevault.profiles.ui.PinEntryScreen
import com.sole.cinevault.profiles.ui.ProfileAvatarView
import com.sole.cinevault.profiles.ui.ProfileLook
import com.sole.cinevault.profiles.ui.RecoveryCodeCard
import com.sole.cinevault.profiles.ui.SetPinScreen
import com.sole.cinevault.profiles.ui.staggeredEntrance
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.NewsreaderFamily
import com.sole.cinevault.ui.theme.SpaceBlack
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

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

private sealed class GateStage {
    data object Picker : GateStage()
    data class Unlock(val profile: Profile) : GateStage()
    data class Forgot(val profile: Profile) : GateStage()
    data class SetPin(val profile: Profile) : GateStage()
    data class Code(val profile: Profile, val code: String) : GateStage()
}

@Composable
private fun WhoIsWatchingScreen() {
    val context = LocalContext.current
    val appState = com.sole.cinevault.glasses.display.LocalCineVaultComposeAppState.current
    val profiles = remember { ProfileStore.profiles(context) }
    var stage by remember { mutableStateOf<GateStage>(GateStage.Picker) }
    var shake by remember { mutableIntStateOf(0) }

    fun openProfile(p: Profile) {
        appState.onTabSelected(0)
        ProfileSession.open(context, p.id)
    }

    BackHandler(enabled = stage != GateStage.Picker) { stage = GateStage.Picker }

    AnimatedContent(
        targetState = stage,
        transitionSpec = { (slideInVertically { it / 8 } + fadeIn()) togetherWith fadeOut() },
        label = "gate"
    ) { s ->
        when (s) {
            GateStage.Picker -> Picker(profiles) { p ->
                when {
                    // Kids profiles open freely. Adults with a PIN must unlock first.
                    p.kind == ProfileKind.ADULT && p.hasPin -> stage = GateStage.Unlock(p)
                    // Once a Kids profile exists an adult profile may not stay open to everyone.
                    p.kind == ProfileKind.ADULT && ProfileStore.hasKidsProfile(context) -> stage = GateStage.SetPin(p)
                    else -> openProfile(p)
                }
            }
            is GateStage.Unlock -> {
                val p = s.profile
                LaunchedEffect(p.id) {
                    if (p.biometric) promptBiometric(context, "Unlock ${p.name}") { openProfile(p) }
                }
                PinEntryScreen(
                    title = p.name, subtitle = "Enter your PIN", accent = ProfileLook.accentOf(p),
                    avatar = ProfileLook.avatarOf(p), shakeTrigger = shake, actionLabel = "Unlock",
                    onBack = { stage = GateStage.Picker },
                    onFingerprint = if (p.biometric) ({ promptBiometric(context, "Unlock ${p.name}") { openProfile(p) } }) else null,
                    onSubmit = { if (ProfileStore.checkPin(context, p.id, it)) openProfile(p) else shake++ },
                    footer = { LinkText("Forgot PIN?") { stage = GateStage.Forgot(p) } }
                )
            }
            is GateStage.Forgot -> RecoveryEntry(s.profile, onBack = { stage = GateStage.Unlock(s.profile) }) {
                // The code removed the PIN. Ask for a new one straight away.
                stage = GateStage.SetPin(ProfileStore.profiles(context).first { it.id == s.profile.id })
            }
            is GateStage.SetPin -> SetPinScreen(
                title = "Set a PIN for ${s.profile.name}", accent = ProfileLook.accentOf(s.profile),
                avatar = ProfileLook.avatarOf(s.profile), onBack = { stage = GateStage.Picker }
            ) { pin ->
                val code = ProfileStore.setPin(context, s.profile.id, pin, false)
                stage = if (code != null) GateStage.Code(s.profile, code) else GateStage.Picker
            }
            is GateStage.Code -> Box(Modifier.fillMaxSize().background(SpaceBlack).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PIN saved", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp)
                    Spacer(Modifier.height(16.dp))
                    RecoveryCodeCard(s.code, ProfileLook.accentOf(s.profile))
                    Spacer(Modifier.height(18.dp))
                    KitButton("I wrote it down", accent = ProfileLook.accentOf(s.profile)) { openProfile(s.profile) }
                }
            }
        }
    }
}

@Composable
private fun Picker(profiles: List<Profile>, onPick: (Profile) -> Unit) {
    Box(Modifier.fillMaxSize().background(SpaceBlack), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("Who's watching?", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 30.sp)
            Spacer(Modifier.height(6.dp))
            Text("Tap your profile", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(28.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(120.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.widthIn(max = 560.dp)
            ) {
                items(profiles.size, key = { profiles[it].id }) { i ->
                    val p = profiles[i]
                    Column(Modifier.staggeredEntrance(i), horizontalAlignment = Alignment.CenterHorizontally) {
                        ProfileAvatarView(ProfileLook.avatarOf(p), ProfileLook.accentOf(p), 92.dp) { onPick(p) }
                        Spacer(Modifier.height(8.dp))
                        Text(p.name, color = TextBright, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
                        if (p.kind == ProfileKind.KIDS) Text("Kids", color = ProfileLook.kidsAccent, fontSize = 11.sp)
                        else if (p.hasPin) Icon(Icons.Rounded.Lock, null, tint = TextMuted, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(text, color = AmberCore, fontSize = 13.sp) }
}

@Composable
private fun RecoveryEntry(profile: Profile, onBack: () -> Unit, onRecovered: () -> Unit) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(SpaceBlack).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Recovery code", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp)
            Spacer(Modifier.height(6.dp))
            Text("Type the code you wrote down. The PIN is removed and you set a new one.", color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = code, onValueChange = { code = it.uppercase().take(11); bad = false }, singleLine = true, isError = bad,
                label = { Text("Code") }
            )
            if (bad) Text("That code is not right", color = androidx.compose.material3.MaterialTheme.colorScheme.error, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            KitButton("Recover", accent = ProfileLook.accentOf(profile), enabled = code.length >= 10) {
                if (ProfileStore.recoverWithCode(context, profile.id, code)) onRecovered() else bad = true
            }
        }
    }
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
