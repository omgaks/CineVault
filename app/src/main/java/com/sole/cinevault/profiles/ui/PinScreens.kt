package com.sole.cinevault.profiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.ui.theme.NewsreaderFamily
import com.sole.cinevault.ui.theme.SpaceBlack
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

private const val PIN_MIN = 4
private const val PIN_MAX = 8

/** Full-screen number pad. The parent bumps [shakeTrigger] when the PIN was wrong. */
@Composable
fun PinEntryScreen(
    title: String,
    subtitle: String,
    accent: Color,
    avatar: String,
    shakeTrigger: Int,
    actionLabel: String = "Continue",
    onSubmit: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    onFingerprint: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null
) {
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(shakeTrigger) { pin = "" }
    Box(Modifier.fillMaxSize().background(SpaceBlack)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth()) { if (onBack != null) PageHeaderBackOnly(onBack) }
            Spacer(Modifier.height(8.dp))
            ProfileAvatarView(avatar, accent, 84.dp, selected = true)
            Spacer(Modifier.height(14.dp))
            Text(title, color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            PinDots(filled = pin.length, accent = accent, shakeTrigger = shakeTrigger, total = PIN_MIN)
            Spacer(Modifier.height(26.dp))
            NumberPad(
                accent = accent,
                onDigit = { if (pin.length < PIN_MAX) pin += it },
                onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                onFingerprint = onFingerprint
            )
            Spacer(Modifier.height(22.dp))
            KitButton(actionLabel, accent = accent, enabled = pin.length >= PIN_MIN) { onSubmit(pin) }
            if (footer != null) {
                Spacer(Modifier.height(10.dp))
                footer()
            }
        }
    }
}

/** Choose a PIN, then type it again. A mismatch shakes and starts the second step over. */
@Composable
fun SetPinScreen(title: String, accent: Color, avatar: String, onBack: (() -> Unit)?, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var shake by remember { mutableIntStateOf(0) }
    val f = first
    if (f == null) {
        PinEntryScreen(
            title = title, subtitle = "Choose 4 to 8 digits", accent = accent, avatar = avatar,
            shakeTrigger = shake, onBack = onBack, onSubmit = { first = it }
        )
    } else {
        PinEntryScreen(
            title = "Once more", subtitle = "Type the same PIN again", accent = accent, avatar = avatar,
            shakeTrigger = shake, actionLabel = "Save PIN",
            onBack = { first = null },
            onSubmit = { if (it == f) onDone(it) else shake++ }
        )
    }
}

/** Small back arrow row for full-screen pages that have no title bar. */
@Composable
fun PageHeaderBackOnly(onBack: () -> Unit) {
    PageHeader(title = "", subtitle = "", onBack = onBack)
}
