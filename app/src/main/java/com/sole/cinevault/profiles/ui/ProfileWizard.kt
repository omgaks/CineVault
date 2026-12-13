package com.sole.cinevault.profiles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.profiles.ParentalLogic
import com.sole.cinevault.profiles.ParentalRulesStore
import com.sole.cinevault.profiles.Profile
import com.sole.cinevault.profiles.ProfileKind
import com.sole.cinevault.profiles.ProfileStore
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.NewsreaderFamily
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextFaint
import com.sole.cinevault.ui.theme.TextMuted

private enum class WizardStep { NAME, KIND, PROTECT, PIN, RATING, APPROVE, DONE }

/**
 * Add a profile in a few taps. Name and avatar, then Adult or Kids.
 * Adults may set a PIN. Kids pick a rating and approve titles; any adult without a PIN is protected first.
 */
@Composable
fun ProfileWizard(onClose: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(WizardStep.NAME) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ProfileKind.ADULT) }
    var avatar by remember { mutableStateOf(ProfileLook.defaultAvatar(ProfileKind.ADULT)) }
    var created by remember { mutableStateOf<Profile?>(null) }
    var pinChoice by remember { mutableStateOf(false) }
    var ceiling by remember { mutableIntStateOf(ParentalLogic.DEFAULT_CEILING) }
    var protectQueue by remember { mutableStateOf<List<Profile>>(emptyList()) }
    val codes = remember { mutableStateListOf<Pair<String, String>>() }
    val accent = ProfileLook.accentFor(avatar, kind)

    fun create(): Profile {
        created?.let { return it }
        return ProfileStore.add(context, name, kind, avatar).also { created = it }
    }
    fun back() {
        when (step) {
            WizardStep.NAME -> onClose()
            WizardStep.KIND -> step = WizardStep.NAME
            WizardStep.PROTECT -> step = WizardStep.KIND
            WizardStep.PIN -> if (pinChoice) pinChoice = false else step = WizardStep.KIND
            WizardStep.RATING -> step = WizardStep.KIND
            WizardStep.APPROVE -> step = WizardStep.RATING
            WizardStep.DONE -> onClose()
        }
    }
    BackHandler { back() }

    val order = if (kind == ProfileKind.KIDS) listOf(WizardStep.NAME, WizardStep.KIND, WizardStep.RATING, WizardStep.APPROVE, WizardStep.DONE)
    else listOf(WizardStep.NAME, WizardStep.KIND, WizardStep.PIN, WizardStep.DONE)
    val dotIndex = order.indexOf(step).let { if (it < 0) 1 else it }

    // PIN screens take the whole page, like the unlock screen.
    if (step == WizardStep.PROTECT && protectQueue.isNotEmpty()) {
        val adult = protectQueue.first()
        SetPinScreen(
            title = "Protect ${adult.name} first", accent = ProfileLook.accentOf(adult), avatar = ProfileLook.avatarOf(adult),
            onBack = { back() }
        ) { pin ->
            ProfileStore.setPin(context, adult.id, pin, false)?.let { codes.add(adult.name to it) }
            protectQueue = protectQueue.drop(1)
            if (protectQueue.isEmpty()) { create(); step = WizardStep.RATING }
        }
        return
    }
    if (step == WizardStep.PIN && pinChoice) {
        SetPinScreen(
            title = "Set a PIN for ${name.ifBlank { "this profile" }}", accent = accent, avatar = avatar, onBack = { back() }
        ) { pin ->
            val p = create()
            ProfileStore.setPin(context, p.id, pin, false)?.let { codes.add(p.name to it) }
            pinChoice = false
            step = WizardStep.DONE
        }
        return
    }
    if (step == WizardStep.APPROVE) {
        val p = created
        if (p != null) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { ApprovedPage(p.id, onBack = { back() }) }
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                    KitButton("Finish", accent = accent) { step = WizardStep.DONE }
                }
            }
            return
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PageHeader("New profile", "Step ${dotIndex + 1} of ${order.size}") { back() }
        }
        Spacer(Modifier.height(10.dp))
        StepDots(order.size, dotIndex, accent)
        Spacer(Modifier.height(24.dp))
        AnimatedContent(
            targetState = step,
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
            label = "wizardStep"
        ) { s ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (s) {
                    WizardStep.NAME -> {
                        ProfileAvatarView(avatar, accent, 104.dp, selected = true)
                        Spacer(Modifier.height(18.dp))
                        OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(16.dp))
                        Text("Pick an avatar", color = TextMuted, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        (ProfileLook.adultAvatars + ProfileLook.kidsAvatars).chunked(4).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                row.forEach { e -> ProfileAvatarView(e, ProfileLook.accentFor(e, kind), 58.dp, selected = e == avatar) { avatar = e } }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        KitButton("Next", accent = accent, enabled = name.isNotBlank()) { step = WizardStep.KIND }
                    }
                    WizardStep.KIND -> {
                        Text("Who is this for?", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp)
                        Spacer(Modifier.height(16.dp))
                        KindCard("🎬", "Adult", "Full app: settings, network, library tools. Can have a PIN.", ProfileLook.adultAccent, 0) {
                            kind = ProfileKind.ADULT; step = WizardStep.PIN
                        }
                        Spacer(Modifier.height(12.dp))
                        KindCard("🧸", "Kids", "Only sees what you approve or what fits their rating. Settings are locked.", ProfileLook.kidsAccent, 1) {
                            kind = ProfileKind.KIDS
                            if (avatar in ProfileLook.adultAvatars) avatar = ProfileLook.defaultAvatar(ProfileKind.KIDS)
                            val unprotected = ProfileStore.adultsWithoutPin(context)
                            if (unprotected.isNotEmpty()) { protectQueue = unprotected; step = WizardStep.PROTECT } else { create(); step = WizardStep.RATING }
                        }
                    }
                    WizardStep.PROTECT -> Unit
                    WizardStep.PIN -> {
                        Text("Add a PIN?", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("A PIN keeps others from opening ${name.ifBlank { "this profile" }}. You can also add one later.", color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(20.dp))
                        KitButton("Set a PIN", accent = accent) { pinChoice = true }
                        Spacer(Modifier.height(10.dp))
                        KitButton("Skip for now", accent = accent, filled = false) { create(); step = WizardStep.DONE }
                    }
                    WizardStep.RATING -> {
                        Text("How old a rating?", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Highest US rating ${name.ifBlank { "they" }} can see. Titles without a rating stay hidden unless you approve them.", color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ParentalLogic.ceilings.forEach { (label, rank) -> KitChip(label, ceiling == rank, accent) { ceiling = rank } }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when (ceiling) { 0 -> "Little kids: G and TV-Y / TV-G"; 1 -> "Kids: up to PG and TV-PG"; 2 -> "Teens: up to PG-13 and TV-14"; else -> "Almost everything except NC-17" },
                            color = accent, fontSize = 13.sp
                        )
                        Spacer(Modifier.height(24.dp))
                        KitButton("Next: choose titles", accent = accent) {
                            created?.let { ParentalRulesStore.save(context, it.id, ceiling, ParentalRulesStore.approvedOf(context, it.id)) }
                            step = WizardStep.APPROVE
                        }
                        Spacer(Modifier.height(10.dp))
                        KitButton("Skip titles", accent = accent, filled = false) {
                            created?.let { ParentalRulesStore.save(context, it.id, ceiling, ParentalRulesStore.approvedOf(context, it.id)) }
                            step = WizardStep.DONE
                        }
                    }
                    WizardStep.APPROVE -> Unit
                    WizardStep.DONE -> {
                        SuccessTick(accent)
                        Spacer(Modifier.height(16.dp))
                        Text("${name.ifBlank { "Profile" }} is ready", color = TextBright, fontFamily = NewsreaderFamily, fontSize = 26.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (kind == ProfileKind.KIDS) "Pick them from Who's watching? any time. Settings stay locked for them." else "Pick them from Who's watching? any time.",
                            color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center
                        )
                        codes.forEach { (who, code) ->
                            Spacer(Modifier.height(16.dp))
                            Text("PIN recovery for $who", color = TextFaint, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            RecoveryCodeCard(code, accent)
                        }
                        Spacer(Modifier.height(22.dp))
                        KitButton("Done", accent = accent) { onClose() }
                    }
                }
            }
        }
    }
}

@Composable
private fun KindCard(emoji: String, title: String, text: String, accent: Color, index: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().staggeredEntrance(index)
            .background(accent.copy(alpha = 0.07f), RoundedCornerShape(20.dp))
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatarView(emoji, accent, 60.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextBright, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(text, color = TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
