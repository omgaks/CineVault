package com.sole.cinevault.profiles.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.profiles.Profile
import com.sole.cinevault.profiles.ProfileKind
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.NewsreaderFamily
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextFaint
import com.sole.cinevault.ui.theme.TextMuted
import kotlinx.coroutines.delay

/** Colours and avatars. Kids get a brighter look than adults. */
object ProfileLook {
    val kidsAccent = Color(0xFF4FC3F7)
    val kidsAccentWarm = Color(0xFFFF8A65)
    val adultAccent = AmberCore

    val adultAvatars = listOf("🎬", "🍿", "🎧", "🌴", "🦁", "🚀", "⭐", "🎮")
    val kidsAvatars = listOf("🧸", "🦄", "🐼", "🦖", "🐙", "🌈", "🚂", "🐯")

    private val palette = listOf(
        Color(0xFFE8A020), Color(0xFF4FC3F7), Color(0xFFFF8A65), Color(0xFFBA68C8),
        Color(0xFF81C784), Color(0xFFF06292), Color(0xFFFFD54F), Color(0xFF7986CB)
    )

    fun defaultAvatar(kind: ProfileKind) = if (kind == ProfileKind.KIDS) kidsAvatars.first() else adultAvatars.first()
    fun avatarOf(p: Profile) = p.avatar.ifBlank { defaultAvatar(p.kind) }

    fun accentFor(avatar: String, kind: ProfileKind): Color {
        val all = adultAvatars + kidsAvatars
        val i = all.indexOf(avatar)
        return if (i >= 0) palette[i % palette.size] else if (kind == ProfileKind.KIDS) kidsAccent else adultAccent
    }

    fun accentOf(p: Profile) = accentFor(avatarOf(p), p.kind)
}

/** Items glide in and fade up, one after another. */
@Composable
fun Modifier.staggeredEntrance(index: Int): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(index * 70L); shown = true }
    val progress by animateFloatAsState(if (shown) 1f else 0f, tween(520, easing = FastOutSlowInEasing), label = "entrance")
    return this.graphicsLayer { alpha = progress; translationY = (1f - progress) * 28f }
}

/** A circle with an emoji and a soft glow. Bounces when tapped. */
@Composable
fun ProfileAvatarView(
    avatar: String,
    accent: Color,
    size: Dp,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) 0.88f else if (selected) 1.08f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "avatarScale"
    )
    LaunchedEffect(pressed) { if (pressed) { delay(120); pressed = false } }
    val clickable = if (onClick != null) Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null
    ) { pressed = true; onClick() } else Modifier
    Box(
        Modifier.size(size).scale(scale)
            .background(accent.copy(alpha = if (selected) 0.30f else 0.16f), CircleShape)
            .border(if (selected) 2.5.dp else 1.dp, accent.copy(alpha = if (selected) 0.95f else 0.35f), CircleShape)
            .then(clickable),
        contentAlignment = Alignment.Center
    ) {
        Text(avatar, fontSize = (size.value * 0.5f).sp)
    }
}

@Composable
fun GlassPanel(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .background(Color(0xFF121317), RoundedCornerShape(22.dp))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        if (title != null) {
            Text(title, color = TextBright, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

/** The same row the Network hub uses: soft tinted card, icon tile, title and subtitle. */
@Composable
fun KitRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color = AmberCore,
    index: Int = 0,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().staggeredEntrance(index)
            .background(accent.copy(alpha = 0.055f), RoundedCornerShape(16.dp))
            .border(1.dp, accent.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).background(accent.copy(alpha = 0.12f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
        trailing?.invoke()
    }
}

@Composable
fun PageHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(AmberCore.copy(alpha = 0.10f), RoundedCornerShape(14.dp)).clickable(onClick = onBack).padding(10.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = AmberCore)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = TextBright, fontFamily = NewsreaderFamily, fontSize = CineType.Display)
            Text(subtitle, color = TextMuted, fontSize = 13.sp)
        }
    }
}

/** A pill button in the app's amber style. */
@Composable
fun KitButton(text: String, accent: Color = AmberCore, enabled: Boolean = true, filled: Boolean = true, onClick: () -> Unit) {
    val bg = if (filled) accent.copy(alpha = if (enabled) 1f else 0.3f) else accent.copy(alpha = 0.10f)
    Box(
        Modifier.background(bg, RoundedCornerShape(50))
            .border(if (filled) BorderStroke(0.dp, Color.Transparent) else BorderStroke(1.dp, accent.copy(alpha = 0.4f)), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (filled) Color(0xFF1A1205) else accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Dots that fill as digits are typed. They shake when the PIN is wrong. */
@Composable
fun PinDots(filled: Int, accent: Color, shakeTrigger: Int, total: Int = 4) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            repeat(3) { shake.animateTo(18f, tween(45)); shake.animateTo(-18f, tween(45)) }
            shake.animateTo(0f, tween(45))
        }
    }
    Row(Modifier.graphicsLayer { translationX = shake.value }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(maxOf(total, filled)) { i ->
            val on = i < filled
            val s by animateFloatAsState(if (on) 1.15f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "dot")
            Box(
                Modifier.size(16.dp).scale(s)
                    .background(if (on) accent else Color.Transparent, CircleShape)
                    .border(1.5.dp, accent.copy(alpha = if (on) 1f else 0.45f), CircleShape)
            )
        }
    }
}

/** 1 to 9, 0, delete, and an optional fingerprint key. */
@Composable
fun NumberPad(accent: Color, onDigit: (Char) -> Unit, onDelete: () -> Unit, onFingerprint: (() -> Unit)? = null) {
    val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { PadKey(accent, it.toString()) { onDigit(it) } } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (onFingerprint != null) PadKey(accent, null, Icons.Rounded.Fingerprint) { onFingerprint() } else Spacer(Modifier.size(68.dp))
            PadKey(accent, "0") { onDigit('0') }
            PadKey(accent, "⌫") { onDelete() }
        }
    }
}

@Composable
private fun PadKey(accent: Color, label: String?, icon: ImageVector? = null, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "key")
    LaunchedEffect(pressed) { if (pressed) { delay(100); pressed = false } }
    Box(
        Modifier.size(68.dp).scale(scale)
            .background(accent.copy(alpha = 0.08f), CircleShape)
            .border(1.dp, accent.copy(alpha = 0.18f), CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pressed = true; onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) Icon(icon, null, tint = accent, modifier = Modifier.size(28.dp))
        else Text(label.orEmpty(), color = TextBright, fontSize = 24.sp, fontWeight = FontWeight.Medium)
    }
}

/** The recovery code, shown once, with a Copy button. */
@Composable
fun RecoveryCodeCard(code: String, accent: Color = AmberCore) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1800); copied = false } }
    GlassPanel {
        Text("Recovery code", color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Text(code, color = accent, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Spacer(Modifier.height(8.dp))
        Text("Write it down. It is shown only once. If you forget the PIN, this code is the only way back in without erasing the app's data.", color = TextFaint, fontSize = 12.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.background(accent.copy(alpha = 0.10f), RoundedCornerShape(50)).clickable { clipboard.setText(AnnotatedString(code)); copied = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.ContentCopy, null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (copied) "Copied" else "Copy", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A tick that pops in when something has worked. */
@Composable
fun SuccessTick(accent: Color = AmberCore, size: Dp = 88.dp) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val s by animateFloatAsState(if (shown) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "tick")
    Box(Modifier.size(size).scale(s).background(accent.copy(alpha = 0.16f), CircleShape).border(2.dp, accent, CircleShape), contentAlignment = Alignment.Center) {
        Text("✓", color = accent, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold)
    }
}

/** Small progress dots for the wizard. The current step stretches. */
@Composable
fun StepDots(count: Int, current: Int, accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val w by animateFloatAsState(if (i == current) 26f else 8f, tween(300), label = "stepDot")
            Box(Modifier.height(8.dp).width(w.dp).background(accent.copy(alpha = if (i <= current) 1f else 0.25f), RoundedCornerShape(50)))
        }
    }
}

/** A chip used for ratings and tabs. Lights up when selected. */
@Composable
fun KitChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val bg by animateFloatAsState(if (selected) 0.9f else 0.08f, tween(220), label = "chip")
    Box(
        Modifier.background(accent.copy(alpha = bg), RoundedCornerShape(50))
            .border(1.dp, accent.copy(alpha = if (selected) 1f else 0.3f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(label, color = if (selected) Color(0xFF1A1205) else accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
