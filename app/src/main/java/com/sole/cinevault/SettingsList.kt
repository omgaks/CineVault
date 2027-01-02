package com.sole.cinevault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sole.cinevault.ui.theme.CineToggle
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

internal enum class SettingsGroup(val title: String, val detail: String, val icon: ImageVector, val gel: Color) {
    Library("Library", "Folders, style, details", Icons.Rounded.VideoLibrary, Color(0xFFFF6E8C)),
    Network("Network", "Devices, servers, links", Icons.Rounded.Hub, Color(0xFF6FC3FF)),
    Playback("Playback", "Sound, picture, motion", Icons.Rounded.PlayCircle, Color(0xFFC792FF)),
    Glasses("Glasses and voice", "3D, gestures, Hey CineVault", Icons.Rounded.Headset, Color(0xFF7CE0C3)),
    You("You and app", "Profiles, backup, about", Icons.Rounded.Person, Color(0xFFFFC24D)),
}

/**
 * One line in Settings. It shows its value and does one of three things: flips a switch, opens a page,
 * or unfolds its choices right there. [words] are extra words people may search for.
 */
internal class SettingItem(
    val group: SettingsGroup,
    val title: String,
    val detail: String,
    val value: String? = null,
    val words: String = "",
    val checked: Boolean? = null,
    val onCheck: (Boolean) -> Unit = {},
    val onOpen: (() -> Unit)? = null,
    val body: (@Composable () -> Unit)? = null,
)

/** Every word typed must be somewhere in the setting's own words. */
internal fun settingMatches(title: String, detail: String, words: String, query: String): Boolean {
    val text = "$title $detail $words".lowercase()
    return query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.all { it in text }
}

/** True where a section is unfolded inside a row, so it doesn't draw a second frame and title. */
internal val LocalPlainSection = staticCompositionLocalOf { false }

@Composable
internal fun SettingsSearchField(query: String, onQuery: (String) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(shape).background(Color.White.copy(alpha = 0.07f))
            .border(1.2.dp, Color(0xFFFFC24D).copy(alpha = 0.55f), shape).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Color(0xFFFFC24D), modifier = Modifier.size(24.dp))
        BasicTextField(
            query, onQuery, singleLine = true, textStyle = TextStyle(color = TextBright, fontSize = 15.sp), cursorBrush = SolidColor(Color(0xFFFFC24D)),
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp).semantics { contentDescription = "Find a setting" },
            decorationBox = { field ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Find a setting", color = TextMuted, fontSize = 15.sp)
                    field()
                }
            },
        )
        if (query.isNotEmpty()) Box(Modifier.size(48.dp).clickable(role = Role.Button) { onQuery("") }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Clear", tint = TextMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun SettingsGroupTile(group: SettingsGroup, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).semantics { this.selected = selected },
        shape = RoundedCornerShape(18.dp), contentColor = TextBright, color = group.gel.copy(alpha = if (selected) 0.26f else 0.09f),
        border = BorderStroke(if (selected) 2.dp else 1.dp, group.gel.copy(alpha = if (selected) 1f else 0.4f)),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(group.gel), contentAlignment = Alignment.Center) {
                Icon(group.icon, null, tint = Color(0xFF14100A), modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(group.title, fontSize = CineType.Body, fontWeight = FontWeight.Bold)
                Text(group.detail, color = TextMuted, fontSize = CineType.Caption)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = group.gel, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun SettingsBackRow(title: String, onBack: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onBack).heightIn(min = 48.dp).padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "All settings", tint = Color(0xFFFFC24D), modifier = Modifier.size(24.dp))
        Text(title, color = TextBright, fontSize = CineType.Section, fontWeight = FontWeight.Bold)
    }
}

/** The rows of one group, or of a search. */
@Composable
internal fun SettingsRows(items: List<SettingItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item -> androidx.compose.runtime.key(item.title) { SettingsRow(item) } }
    }
}

@Composable
private fun SettingsRow(item: SettingItem) {
    var open by rememberSaveable(item.title) { mutableStateOf(false) }
    val gel = item.group.gel
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.05f))
        .border(1.dp, gel.copy(alpha = if (open) 0.8f else 0.25f), shape)) {
        Row(
            Modifier.fillMaxWidth().then(when {
                item.checked != null -> Modifier
                else -> Modifier.clickable(role = Role.Button) { item.onOpen?.invoke() ?: run { open = !open } }
            }).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(item.title, color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Bold)
                if (item.detail.isNotEmpty()) Text(item.detail, color = TextMuted, fontSize = CineType.Caption, lineHeight = 17.sp)
            }
            if (item.checked != null) CineToggle(item.checked, item.onCheck, Modifier.semantics { contentDescription = item.title }, showLabel = true)
            else {
                if (item.value != null) Text(item.value, color = gel, fontSize = CineType.Label, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(end = 4.dp))
                Icon(if (item.onOpen != null) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.Rounded.KeyboardArrowDown, null, tint = gel, modifier = Modifier.size(22.dp))
            }
        }
        if (item.body != null) AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                CompositionLocalProvider(LocalPlainSection provides true) { item.body.invoke() }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
