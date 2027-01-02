package com.sole.cinevault

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sole.cinevault.ui.theme.CineButton
import com.sole.cinevault.ui.theme.CineButtonStyle
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

/** What is chosen in the library tools, and the callbacks the Library gives them. */
internal class LibraryToolsModel(
    val query: String,
    val onQuery: (String) -> Unit,
    val onSubmit: () -> Unit,
    val recents: List<String>,
    val scanning: Boolean,
    val scanStatus: String,
    val lastScan: String?,
    val onScan: () -> Unit,
    val onRebuild: () -> Unit,
    val category: String,
    val onCategory: (String) -> Unit,
    val sort: LibrarySort,
    val reversed: Boolean,
    val onSort: (LibrarySort) -> Unit,
    /** Genre name, how many films, and one film's picture. */
    val genres: List<GenreTile>,
    val genre: String?,
    val onGenre: (String) -> Unit,
    val filters: SearchFilters,
    val onFilters: (SearchFilters) -> Unit,
    val style: LibraryViewMode,
    val onStyle: (LibraryViewMode) -> Unit,
    val upright: Boolean,
)

internal data class GenreTile(val name: String, val count: Int, val picture: String?)

private enum class ToolSection { SORT, GENRE, ONLY, STYLE }

private val ToolGold = Color(0xFFFFC24D)
private val ToolViolet = Color(0xFFC792FF)
private val ToolMint = Color(0xFF7CE0C3)
private val ToolCoral = Color(0xFFFF9F6E)
private val ToolSky = Color(0xFF6FC3FF)

/** Loads and keeps the chosen look of the Library. */
internal object LibraryStyleStore {
    private fun prefs(context: Context) = context.getSharedPreferences("cinevault_library_ui", Context.MODE_PRIVATE)
    fun load(context: Context): LibraryViewMode =
        LibraryViewMode.entries.firstOrNull { it.name == prefs(context).getString("style", null) } ?: LibraryViewMode.Classic
    fun save(context: Context, mode: LibraryViewMode) = prefs(context).edit().putString("style", mode.name).apply()
}

/** Everything for finding and arranging films, in one window opened by the blue button. */
@Composable
internal fun LibraryTools(model: LibraryToolsModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var section by remember { mutableStateOf<ToolSection?>(null) }
    var more by remember { mutableStateOf(false) }
    Column(modifier.lumenFrame(ToolSky).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
        SearchAndScan(model)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 10.dp)) {
            ScanNote(model)
            if (model.query.isBlank() && model.recents.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                model.recents.take(3).forEach { recent -> LumenChip(recent, false, ToolSky, Modifier.weight(1f, fill = false)) { model.onQuery(recent) } }
            }
            Categories(model, more) { more = it }
            Spacer(Modifier.height(8.dp))
            val on = listOf(model.filters.unwatched, model.filters.fourKOrHdr, model.filters.rating7).count { it }
            val toggle = { s: ToolSection -> section = if (section == s) null else s; more = false }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Icons.Rounded.SwapVert, "Sort", model.sort.label, ToolGold, section == ToolSection.SORT, Modifier.weight(1f)) { toggle(ToolSection.SORT) }
                ToolTile(Icons.Rounded.TheaterComedy, "Genre", model.genre ?: "Any", ToolViolet, section == ToolSection.GENRE, Modifier.weight(1f)) { toggle(ToolSection.GENRE) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Icons.Rounded.FilterAlt, "Only", if (on == 0) "All films" else "$on on", ToolMint, section == ToolSection.ONLY, Modifier.weight(1f)) { toggle(ToolSection.ONLY) }
                ToolTile(Icons.Rounded.Dashboard, "Style", model.style.label, ToolCoral, section == ToolSection.STYLE, Modifier.weight(1f)) { toggle(ToolSection.STYLE) }
            }
            when (section) {
                ToolSection.SORT -> SortTiles(model)
                ToolSection.GENRE -> GenreTiles(model)
                ToolSection.ONLY -> OnlyTiles(model)
                ToolSection.STYLE -> StyleTiles(model)
                null -> Unit
            }
            Text("Close", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClose).padding(vertical = 15.dp))
        }
    }
}

@Composable
private fun SearchAndScan(model: LibraryToolsModel) {
    val motion = rememberMotionEnabled()
    var focused by remember { mutableStateOf(false) }
    val sway by rememberLoop(motion && !focused && model.query.isEmpty(), -12f, 12f, 1500, rest = 0f)
    val radar by rememberCycle(motion, if (model.scanning) 900 else 3600)
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(56.dp).clip(shape).background(ToolSky.copy(alpha = if (focused) 0.22f else 0.12f))
                .border(if (focused) 2.dp else 1.3.dp, ToolSky.copy(alpha = if (focused) 1f else 0.7f), shape).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = ToolSky, modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = sway })
            BasicTextField(
                value = model.query, onValueChange = model.onQuery, singleLine = true,
                textStyle = TextStyle(color = TextBright, fontSize = 15.sp), cursorBrush = SolidColor(ToolSky),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { model.onSubmit() }),
                modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = "Search films" },
                decorationBox = { field ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        if (model.query.isEmpty()) Text("Search", color = TextMuted, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        field()
                    }
                },
            )
            if (model.query.isNotEmpty()) Box(Modifier.size(48.dp).clickable(role = Role.Button) { model.onQuery("") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, "Clear search", tint = TextMuted, modifier = Modifier.size(20.dp))
            }
        }
        // The split gives its room to the words while someone is typing.
        Row(
            Modifier.then(if (focused || model.query.isNotEmpty()) Modifier.width(60.dp) else Modifier.weight(1f)).height(56.dp).clip(shape)
                .background(ToolMint.copy(alpha = if (model.scanning) 0.28f else 0.12f)).border(1.3.dp, ToolMint.copy(alpha = 0.8f), shape)
                .clickable(role = Role.Button, enabled = !model.scanning, onClick = model.onScan)
                .semantics { contentDescription = if (model.scanning) "Scanning" else "Scan for new films" }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Canvas(Modifier.size(32.dp)) {
                val r = size.minDimension / 2
                drawCircle(ToolMint.copy(alpha = 0.6f), r - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                drawCircle(ToolMint.copy(alpha = 0.35f), r * 0.55f, style = Stroke(1.2.dp.toPx()))
                drawArc(Brush.sweepGradient(listOf(Color.Transparent, ToolMint)), radar * 360f, 70f, true, Offset(1f, 1f), Size(size.width - 2f, size.height - 2f), alpha = 0.8f)
                drawCircle(ToolMint, 2.5.dp.toPx())
            }
            if (!focused && model.query.isEmpty()) Text(if (model.scanning) "Scanning" else "Scan", color = TextBright, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
        }
    }
}

@Composable
private fun ScanNote(model: LibraryToolsModel) {
    var confirm by remember { mutableStateOf(false) }
    if (model.scanning) {
        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth(), color = ToolMint, trackColor = Color.White.copy(alpha = 0.12f))
        Text(model.scanStatus.ifBlank { "Looking for films" } + ". You can close this; the scan goes on.", color = TextMuted, fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 6.dp))
        return
    }
    val line = model.scanStatus.ifBlank { model.lastScan?.let { "Last scan $it" }.orEmpty() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(line, color = TextMuted, fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f))
        Text(if (confirm) "Keep my list" else "Rebuild list", color = ToolMint, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(role = Role.Button) { confirm = !confirm }.padding(vertical = 17.dp, horizontal = 4.dp))
    }
    if (confirm) {
        Text("Clears the saved list and scans again. Your files, favourites and watch history are not touched.", color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
        CineButton("Rebuild now", { confirm = false; model.onRebuild() }, Modifier.padding(vertical = 8.dp), style = CineButtonStyle.Danger)
    }
}

@Composable
private fun Categories(model: LibraryToolsModel, open: Boolean, onOpen: (Boolean) -> Unit) {
    val front = frontCategories(model.upright)
    val rest = LIBRARY_CATEGORIES - front.toSet()
    val inRest = model.category in rest
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        front.forEach { category ->
            LumenChip(categoryLabel(category), model.category == category, ToolSky, Modifier.weight(1f)) { onOpen(false); model.onCategory(category) }
        }
        LumenChip((if (inRest) categoryLabel(model.category) else "More") + if (open) " ▴" else " ▾", inRest, ToolSky, Modifier.weight(1.2f)) { onOpen(!open) }
    }
    AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Column(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))) {
            rest.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth()) {
                    pair.forEach { category ->
                        val on = model.category == category
                        Row(Modifier.weight(1f).heightIn(min = 48.dp).background(if (on) ToolSky.copy(alpha = 0.25f) else Color.Transparent)
                            .semantics { selected = on }
                            .clickable(role = Role.Button) { onOpen(false); model.onCategory(category) }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(categoryIcon(category), null, tint = ToolSky, modifier = Modifier.size(20.dp))
                            Text(categoryLabel(category), color = TextBright, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun categoryIcon(category: String): ImageVector = when (category) {
    CATEGORY_ANIME -> Icons.Rounded.Animation
    CATEGORY_ANIMATION -> Icons.Rounded.Toys
    "Favorites" -> Icons.Rounded.Favorite
    "Folders" -> Icons.Rounded.Folder
    "Secret" -> Icons.Rounded.Lock
    "Continue Watching" -> Icons.Rounded.History
    else -> Icons.Rounded.Dashboard
}

@Composable
private fun ToolTile(icon: ImageVector, title: String, value: String, accent: Color, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 64.dp), shape = RoundedCornerShape(16.dp), contentColor = TextBright,
        color = accent.copy(alpha = if (open) 0.30f else 0.14f), border = BorderStroke(if (open) 2.dp else 1.2.dp, accent.copy(alpha = if (open) 1f else 0.6f))) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(accent), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color(0xFF14100A), modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(value, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = accent, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
    }
}

@Composable
private fun <T> ToolGrid(items: List<T>, columns: Int, tile: @Composable (T, Modifier) -> Unit) {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { tile(it, Modifier.weight(1f)) }
                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun OptionTile(icon: ImageVector, title: String, detail: String?, accent: Color, on: Boolean, modifier: Modifier, arrow: ImageVector? = null, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 84.dp).semantics { selected = on }, shape = RoundedCornerShape(14.dp), contentColor = TextBright,
        color = accent.copy(alpha = if (on) 0.30f else 0.08f), border = BorderStroke(if (on) 2.dp else 1.dp, accent.copy(alpha = if (on) 1f else 0.4f))) {
        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(26.dp))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            if (detail != null) Row(verticalAlignment = Alignment.CenterVertically) {
                if (arrow != null) Icon(arrow, null, tint = accent, modifier = Modifier.size(14.dp))
                Text(detail, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SortTiles(model: LibraryToolsModel) = ToolGrid(LibrarySort.entries, 3) { sort, cell ->
    val on = model.sort == sort
    OptionTile(when (sort) {
        LibrarySort.TITLE -> Icons.Rounded.SortByAlpha
        LibrarySort.ADDED -> Icons.Rounded.AutoAwesome
        LibrarySort.YEAR -> Icons.Rounded.CalendarMonth
        LibrarySort.RATING -> Icons.Rounded.Star
        LibrarySort.LENGTH -> Icons.Rounded.Timer
        LibrarySort.SIZE -> Icons.Rounded.Save
    }, sort.label, if (on) "Turn round" else sort.first, ToolGold, on, cell,
        arrow = if (!on) null else if (model.reversed) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward) { model.onSort(sort) }
}

@Composable
private fun GenreTiles(model: LibraryToolsModel) {
    if (model.genres.isEmpty()) {
        Text("Genres appear here once your films have online details.", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        return
    }
    ToolGrid(model.genres, 2) { genre, cell ->
        val on = model.genre == genre.name
        val shape = RoundedCornerShape(14.dp)
        Box(cell.height(72.dp).clip(shape).background(ToolViolet.copy(alpha = 0.25f))
            .border(if (on) 2.5.dp else 1.dp, if (on) ToolGold else Color.White.copy(alpha = 0.25f), shape)
            .semantics { selected = on }.clickable(role = Role.Button) { model.onGenre(genre.name) }) {
            if (genre.picture != null) AsyncImage(genre.picture, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))))
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(genre.name, color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${genre.count}", color = ToolGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun OnlyTiles(model: LibraryToolsModel) {
    val f = model.filters
    val items = listOf(
        Triple(Icons.Rounded.VisibilityOff, "Not watched", f.unwatched) to { model.onFilters(f.copy(unwatched = !f.unwatched)) },
        Triple(Icons.Rounded.AutoAwesome, "4K or HDR", f.fourKOrHdr) to { model.onFilters(f.copy(fourKOrHdr = !f.fourKOrHdr)) },
        Triple(Icons.Rounded.Star, "7 or more", f.rating7) to { model.onFilters(f.copy(rating7 = !f.rating7)) },
    )
    ToolGrid(items, 3) { (tile, flip), cell -> OptionTile(tile.first, tile.second, null, ToolMint, tile.third, cell, onClick = flip) }
}

private val PreviewColours = listOf(Color(0xFFFFC24D), Color(0xFFC792FF), Color(0xFF6FC3FF), Color(0xFFFF6E8C), Color(0xFF7CE0C3), Color(0xFFFF9F6E))

@Composable
private fun StyleTiles(model: LibraryToolsModel) = ToolGrid(LibraryViewMode.entries, 3) { mode, cell ->
    val on = model.style == mode
    Surface(onClick = { model.onStyle(mode) }, modifier = cell.semantics { selected = on }, shape = RoundedCornerShape(14.dp), contentColor = TextBright,
        color = ToolCoral.copy(alpha = if (on) 0.28f else 0.07f), border = BorderStroke(if (on) 2.dp else 1.dp, ToolCoral.copy(alpha = if (on) 1f else 0.4f))) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(58.dp)) { stylePreview(mode) }
            Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** A tiny drawing of each look: even posters, a gapless wall, or rows with long names. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.stylePreview(mode: LibraryViewMode) {
    val w = size.width
    val h = size.height
    fun block(i: Int, x: Float, y: Float, bw: Float, bh: Float) = drawRect(PreviewColours[i % PreviewColours.size], Offset(w * x, h * y), Size(w * bw, h * bh))
    when (mode) {
        LibraryViewMode.Classic -> repeat(8) { i -> block(i * 5 + i / 4, 0.02f + (i % 4) * 0.25f, if (i < 4) 0f else 0.53f, 0.21f, 0.47f) }
        LibraryViewMode.Mosaic -> {
            block(0, 0f, 0f, 0.22f, 0.6f); block(1, 0.22f, 0f, 0.56f, 0.6f); block(2, 0.78f, 0f, 0.22f, 0.6f)
            block(3, 0f, 0.6f, 0.4f, 0.4f); block(4, 0.4f, 0.6f, 0.2f, 0.4f); block(5, 0.6f, 0.6f, 0.4f, 0.4f)
        }
        LibraryViewMode.List -> repeat(3) { i ->
            block(i * 2, 0f, i * 0.35f, 0.14f, 0.3f)
            drawRect(Color.White.copy(alpha = 0.7f), Offset(w * 0.2f, h * (i * 0.35f + 0.05f)), Size(w * (0.75f - i * 0.12f), h * 0.07f))
            drawRect(Color.White.copy(alpha = 0.3f), Offset(w * 0.2f, h * (i * 0.35f + 0.18f)), Size(w * 0.45f, h * 0.06f))
        }
    }
}

/** Shows what the Library is narrowed to; one tap clears it. */
@Composable
internal fun FilterLabel(text: String, onClear: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(ToolSky.copy(alpha = 0.2f)).border(1.3.dp, ToolSky, RoundedCornerShape(50))
        .clickable(role = Role.Button, onClickLabel = "Clear filters", onClick = onClear).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, color = TextBright, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        Icon(Icons.Rounded.Close, null, tint = ToolSky, modifier = Modifier.size(20.dp))
    }
}
