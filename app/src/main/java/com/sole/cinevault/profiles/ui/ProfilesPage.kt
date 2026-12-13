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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.library.loadLibraryCache
import com.sole.cinevault.profiles.MAIN_PROFILE_ID
import com.sole.cinevault.profiles.ParentalLogic
import com.sole.cinevault.profiles.ParentalRulesStore
import com.sole.cinevault.profiles.Profile
import com.sole.cinevault.profiles.ProfileKind
import com.sole.cinevault.profiles.ProfileSession
import com.sole.cinevault.profiles.ProfileStore
import com.sole.cinevault.profiles.biometricAvailable
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.SpaceBlack
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextFaint
import com.sole.cinevault.ui.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private sealed class ProfilesRoute {
    data object List : ProfilesRoute()
    data object Wizard : ProfilesRoute()
    data class Edit(val id: String) : ProfilesRoute()
    data class NewPin(val id: String) : ProfilesRoute()
    data class Code(val id: String, val code: String) : ProfilesRoute()
    data class Approved(val id: String) : ProfilesRoute()
}

/** Full-screen Profiles page: a row of avatars, an add button, and pages for each step. */
@Composable
fun ProfilesPage(onClose: () -> Unit) {
    val context = LocalContext.current
    var route by remember { mutableStateOf<ProfilesRoute>(ProfilesRoute.List) }
    var version by remember { mutableIntStateOf(0) }
    val profiles = remember(version) { ProfileStore.profiles(context) }

    BackHandler {
        when (val r = route) {
            ProfilesRoute.List -> onClose()
            is ProfilesRoute.Approved -> route = ProfilesRoute.Edit(r.id)
            else -> { route = ProfilesRoute.List; version++ }
        }
    }

    Box(Modifier.fillMaxSize().background(SpaceBlack)) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                val forward = targetState !is ProfilesRoute.List
                (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
            },
            label = "profilesRoute"
        ) { r ->
            when (r) {
                ProfilesRoute.List -> ProfilesList(
                    profiles = profiles, onClose = onClose,
                    onAdd = { route = ProfilesRoute.Wizard },
                    onEdit = { route = ProfilesRoute.Edit(it.id) }
                )
                ProfilesRoute.Wizard -> ProfileWizard(onClose = { route = ProfilesRoute.List; version++ })
                is ProfilesRoute.Edit -> {
                    val p = profiles.firstOrNull { it.id == r.id }
                    if (p == null) route = ProfilesRoute.List
                    else ProfileEditor(
                        profile = p,
                        onBack = { route = ProfilesRoute.List; version++ },
                        onSetPin = { route = ProfilesRoute.NewPin(p.id) },
                        onApproved = { route = ProfilesRoute.Approved(p.id) },
                        onChanged = { version++ }
                    )
                }
                is ProfilesRoute.NewPin -> {
                    val p = profiles.firstOrNull { it.id == r.id }
                    if (p == null) route = ProfilesRoute.List
                    else SetPinScreen(
                        title = if (p.hasPin) "New PIN for ${p.name}" else "Set a PIN for ${p.name}",
                        accent = ProfileLook.accentOf(p), avatar = ProfileLook.avatarOf(p),
                        onBack = { route = ProfilesRoute.Edit(p.id) }
                    ) { pin ->
                        val code = ProfileStore.setPin(context, p.id, pin, p.biometric)
                        version++
                        route = if (code != null) ProfilesRoute.Code(p.id, code) else ProfilesRoute.Edit(p.id)
                    }
                }
                is ProfilesRoute.Code -> {
                    val p = profiles.firstOrNull { it.id == r.id }
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        SuccessTick(p?.let { ProfileLook.accentOf(it) } ?: AmberCore, 72.dp)
                        Spacer(Modifier.height(14.dp))
                        Text("PIN saved", color = TextBright, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(14.dp))
                        RecoveryCodeCard(r.code, p?.let { ProfileLook.accentOf(it) } ?: AmberCore)
                        Spacer(Modifier.height(16.dp))
                        KitButton("I wrote it down") { route = ProfilesRoute.Edit(r.id) }
                    }
                }
                is ProfilesRoute.Approved -> ApprovedPage(r.id, onBack = { route = ProfilesRoute.Edit(r.id) })
            }
        }
    }
}

@Composable
private fun ProfilesList(profiles: List<Profile>, onClose: () -> Unit, onAdd: () -> Unit, onEdit: (Profile) -> Unit) {
    val context = LocalContext.current
    val active = remember { ProfileStore.active(context) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp)) {
        PageHeader("Profiles", "Separate history, favourites and settings for each person", onClose)
        Spacer(Modifier.height(22.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            items(profiles.size) { i ->
                val p = profiles[i]
                Column(Modifier.staggeredEntrance(i), horizontalAlignment = Alignment.CenterHorizontally) {
                    ProfileAvatarView(ProfileLook.avatarOf(p), ProfileLook.accentOf(p), 88.dp, selected = p.id == active.id) { onEdit(p) }
                    Spacer(Modifier.height(8.dp))
                    Text(p.name, color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        if (p.kind == ProfileKind.KIDS) "Kids" else if (p.hasPin) "Adult · PIN" else "Adult",
                        color = if (p.kind == ProfileKind.KIDS) ProfileLook.kidsAccent else TextMuted, fontSize = 11.sp
                    )
                }
            }
            item {
                Column(Modifier.staggeredEntrance(profiles.size), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(88.dp).background(AmberCore.copy(alpha = 0.07f), CircleShape)
                            .border(1.5.dp, AmberCore.copy(alpha = 0.4f), CircleShape).clickable(onClick = onAdd),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Add, "Add profile", tint = AmberCore, modifier = Modifier.size(36.dp)) }
                    Spacer(Modifier.height(8.dp))
                    Text("Add", color = AmberCore, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        GlassPanel("Using now") {
            KitRow(
                icon = Icons.Rounded.SwapHoriz, title = "Switch profile",
                subtitle = "You are ${active.name}. Go back to Who's watching?", index = 0
            ) { ProfileSession.showPicker() }
            Spacer(Modifier.height(10.dp))
            Text("Tap an avatar above to edit a profile, set its PIN, or choose what a Kids profile can watch.", color = TextFaint, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun ProfileEditor(
    profile: Profile, onBack: () -> Unit, onSetPin: () -> Unit, onApproved: () -> Unit, onChanged: () -> Unit
) {
    val context = LocalContext.current
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var avatar by remember(profile.id) { mutableStateOf(ProfileLook.avatarOf(profile)) }
    var ceiling by remember(profile.id) { mutableIntStateOf(ParentalRulesStore.ceilingOf(context, profile.id)) }
    var biometric by remember(profile.id) { mutableStateOf(profile.biometric) }
    var confirmDelete by remember { mutableStateOf(false) }
    val kidsExist = remember { ProfileStore.hasKidsProfile(context) }
    val accent = ProfileLook.accentFor(avatar, profile.kind)

    fun saveBasics() {
        val latest = ProfileStore.profiles(context).firstOrNull { it.id == profile.id } ?: return
        val clean = com.sole.cinevault.profiles.ProfileLogic.sanitizeName(name)
        ProfileStore.update(context, latest.copy(name = clean.ifBlank { latest.name }, avatar = avatar))
        onChanged()
    }
    BackHandler { saveBasics(); onBack() }
    LaunchedEffect(confirmDelete) { if (confirmDelete) { delay(3000); confirmDelete = false } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp)) {
        PageHeader(profile.name, if (profile.kind == ProfileKind.KIDS) "Kids profile" else "Adult profile") { saveBasics(); onBack() }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { ProfileAvatarView(avatar, accent, 104.dp, selected = true) }
        Spacer(Modifier.height(16.dp))
        GlassPanel("Name and avatar") {
            OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            val options = if (profile.kind == ProfileKind.KIDS) ProfileLook.kidsAvatars else ProfileLook.adultAvatars
            options.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { e -> ProfileAvatarView(e, ProfileLook.accentFor(e, profile.kind), 56.dp, selected = e == avatar) { avatar = e } }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (profile.kind == ProfileKind.ADULT) {
            Spacer(Modifier.height(16.dp))
            GlassPanel("Security") {
                KitRow(Icons.Rounded.Lock, if (profile.hasPin) "Change PIN" else "Set a PIN", if (profile.hasPin) "A PIN is set" else "Keeps others out of this profile", accent, 0,
                    trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = accent) }) { saveBasics(); onSetPin() }
                if (profile.hasPin && biometricAvailable(context)) {
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(Icons.Rounded.Fingerprint, "Unlock with fingerprint", "The PIN always works too", biometric, accent) {
                        biometric = it
                        ProfileStore.profiles(context).firstOrNull { p -> p.id == profile.id }?.let { p -> ProfileStore.update(context, p.copy(biometric = it)) }
                        onChanged()
                    }
                }
                if (profile.hasPin && !kidsExist) {
                    Spacer(Modifier.height(8.dp))
                    KitRow(Icons.Rounded.Delete, "Remove PIN", "Anyone can open this profile", Color(0xFFE57373), 1) {
                        ProfileStore.setPin(context, profile.id, null, false); onChanged()
                    }
                }
            }
        } else {
            Spacer(Modifier.height(16.dp))
            GlassPanel("What they can watch") {
                Text("Highest rating allowed", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ParentalLogic.ceilings.forEach { (label, rank) ->
                        KitChip(label, selected = ceiling == rank, accent = accent) {
                            ceiling = rank
                            ParentalRulesStore.save(context, profile.id, rank, ParentalRulesStore.approvedOf(context, profile.id))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("US ratings from TMDB. Titles without a rating stay hidden unless you approve them.", color = TextFaint, fontSize = 12.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(12.dp))
                KitRow(Icons.Rounded.Search, "Approved titles", "${ParentalRulesStore.approvedOf(context, profile.id).size} chosen. Folders, series and films", accent, 1,
                    trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = accent) }) { saveBasics(); onApproved() }
            }
        }
        if (profile.id != MAIN_PROFILE_ID) {
            Spacer(Modifier.height(16.dp))
            KitRow(
                Icons.Rounded.Delete, if (confirmDelete) "Tap again to delete" else "Delete profile",
                "Its history, favourites and saved settings go. Your files are never touched.", Color(0xFFE57373), 2
            ) {
                if (confirmDelete) { ProfileStore.delete(context, profile.id); onChanged(); onBack() } else confirmDelete = true
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SwitchRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, checked: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    KitRow(icon, title, subtitle, accent, 0, trailing = { Switch(checked = checked, onCheckedChange = onChange) }) { onChange(!checked) }
}

/** Poster grid: tap titles to approve them for a Kids profile. Folders and series cover many files at once. */
@Composable
fun ApprovedPage(profileId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var approved by remember { mutableStateOf(ParentalRulesStore.approvedOf(context, profileId)) }
    var library by remember { mutableStateOf<List<VideoWithMetadata>?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val profile = remember { ProfileStore.profiles(context).firstOrNull { it.id == profileId } }
    val accent = profile?.let { ProfileLook.accentOf(it) } ?: AmberCore

    LaunchedEffect(Unit) {
        library = withContext(Dispatchers.IO) { loadLibraryCache(context)?.videos.orEmpty() }
    }
    fun toggle(key: String) {
        approved = if (key in approved) approved - key else approved + key
        ParentalRulesStore.save(context, profileId, ParentalRulesStore.ceilingOf(context, profileId), approved)
    }
    val items = library
    val q = query.trim().lowercase()

    data class Entry(val key: String, val title: String, val poster: String?)
    val series = remember(items, q) {
        items.orEmpty().filter { it.type == "tv" }.groupBy { it.title }
            .map { (t, eps) -> Entry(ParentalLogic.showKey(t), t, eps.firstNotNullOfOrNull { it.posterUrl }) }
            .filter { q.isEmpty() || it.title.lowercase().contains(q) }.sortedBy { it.title.lowercase() }
    }
    val films = remember(items, q) {
        items.orEmpty().filter { it.type != "tv" }
            .map { Entry(ParentalLogic.filmKey(it.video.path), it.title.ifBlank { it.video.name }, it.posterUrl) }
            .filter { q.isEmpty() || it.title.lowercase().contains(q) }.sortedBy { it.title.lowercase() }
    }
    val folders = remember(items, q) {
        items.orEmpty().map { it.video.folderPath }.filter { it.isNotBlank() }.distinct()
            .map { Entry(ParentalLogic.folderKey(it), it.trimEnd('/').substringAfterLast('/').ifBlank { it }, null) }
            .filter { q.isEmpty() || it.title.lowercase().contains(q) }.sortedBy { it.title.lowercase() }
    }
    val shown = when (tab) { 0 -> series; 1 -> films; else -> folders }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 20.dp)) {
        PageHeader("Approved titles", "${approved.size} chosen for ${profile?.name ?: "this profile"}", onBack)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true, label = { Text("Search") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KitChip("Series", tab == 0, accent) { tab = 0 }
            KitChip("Films", tab == 1, accent) { tab = 1 }
            KitChip("Folders", tab == 2, accent) { tab = 2 }
            Spacer(Modifier.weight(1f))
            val allOn = shown.isNotEmpty() && shown.all { it.key in approved }
            Text(
                if (allOn) "Clear shown" else "Approve shown", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    approved = if (allOn) approved - shown.map { it.key }.toSet() else approved + shown.map { it.key }
                    ParentalRulesStore.save(context, profileId, ParentalRulesStore.ceilingOf(context, profileId), approved)
                }.padding(6.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        when {
            items == null -> Text("Loading your library...", color = TextMuted)
            shown.isEmpty() -> Text(if (items.isEmpty()) "Your library is empty. Scan it first." else "Nothing matches.", color = TextMuted)
            tab == 2 -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEachIndexed { i, e ->
                    val on = e.key in approved
                    KitRow(Icons.Rounded.Search, e.title, if (on) "Approved: everything inside" else "Tap to approve everything inside", accent, i.coerceAtMost(6),
                        trailing = { Text(if (on) "✓" else "", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold) }) { toggle(e.key) }
                }
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(shown, key = { it.key }) { e ->
                    val on = e.key in approved
                    Column(Modifier.clickable { toggle(e.key) }) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Color(0xFF15161A), RoundedCornerShape(12.dp))
                                .border(if (on) 2.5.dp else 1.dp, if (on) accent else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        ) {
                            if (e.poster != null) AsyncImage(e.poster, e.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(2.dp))
                            if (on) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                                Text("✓", color = Color(0xFF1A1205), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(e.title, color = TextBright, fontSize = 12.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}
