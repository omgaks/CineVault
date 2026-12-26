package com.sole.cinevault

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sole.cinevault.glasses.display.GlassesDisplay3d
import com.sole.cinevault.glasses.display.ProjectedDialog
import com.sole.cinevault.glasses.stereo.StereoEvidenceKind
import com.sole.cinevault.glasses.stereo.StereoModePrefs
import com.sole.cinevault.library.FilmOrigin
import com.sole.cinevault.library.FilmVersion
import com.sole.cinevault.library.PlaybackProgressCache
import com.sole.cinevault.library.VersionFacts
import com.sole.cinevault.library.filmVersion
import com.sole.cinevault.library.initialVersion
import com.sole.cinevault.library.readVersionFacts
import com.sole.cinevault.library.versionSummary
import com.sole.cinevault.library.versionsOf
import com.sole.cinevault.mediainfo.MediaInfoStore
import com.sole.cinevault.tvmode.TvFocusableSlot
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.CineBadge
import com.sole.cinevault.ui.theme.CineType
import com.sole.cinevault.ui.theme.GelMint
import com.sole.cinevault.ui.theme.GelViolet
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextFaint
import com.sole.cinevault.ui.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The version picked on a film page, for this session. Shared by the tablet and the glasses so
 * both show the same choice. The permanent choice stays "Make this the main one". Picks made from
 * 3D Cinema are kept apart: choosing 2D on the tablet yesterday must not make 3D Cinema open in 2D.
 */
internal object FilmVersionPicks {
    private val picks = mutableStateMapOf<String, String>()
    internal fun key(profile: String, tmdbId: Int?, origin: FilmOrigin) =
        "$profile|$tmdbId|" + if (origin == FilmOrigin.CINEMA_3D) "3d" else "film"
    private fun key(item: VideoWithMetadata, origin: FilmOrigin) =
        key(com.sole.cinevault.profiles.ProfileStore.activeProfileId(), item.tmdbId, origin) +
            // Films without an online match must not share one remembered pick.
            if (item.tmdbId == null) "|" + (com.sole.cinevault.library.filmNameKey(item.video.name)?.toString() ?: item.video.path) else ""
    fun get(item: VideoWithMetadata, origin: FilmOrigin): String? = picks[key(item, origin)]
    fun pick(item: VideoWithMetadata, origin: FilmOrigin, path: String) { picks[key(item, origin)] = path }
}

internal fun filmVersions(context: Context, item: VideoWithMetadata, library: List<VideoWithMetadata>): List<FilmVersion> {
    val confirmed = StereoModePrefs.confirmedLookup(context)
    return versionsOf(item, library).map { filmVersion(it, confirmed(it.video.path), MediaInfoStore.stereoFacts(it.video.path)) }
}

/** The version Play uses for [item] before the user touches the selector. */
internal fun startVersion(
    context: Context, item: VideoWithMetadata, versions: List<FilmVersion>, origin: FilmOrigin, hardware3d: Boolean
): FilmVersion = initialVersion(
    versions, item.video.path, origin, hardware3d = hardware3d,
    picked = if (origin == FilmOrigin.EXACT_FILE) null else FilmVersionPicks.get(item, origin),
    mainChoices = loadMainCopyChoices(context),
    inProgress = PlaybackProgressCache.positions.filterValues { it > 15_000L }.keys.toSet()
)

/** B12-03: shown on the film page only when the film has more than one version. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilmVersionPanel(
    versions: List<FilmVersion>, selectedPath: String, recommendedPath: String,
    isTelevision: Boolean, onPick: (FilmVersion) -> Unit
) {
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${versions.size} versions", color = TextBright, fontSize = CineType.Title, fontWeight = FontWeight.Bold)
        versions.forEach { version ->
            key(version.path) {
                val facts by produceState<VersionFacts?>(null, version.path) {
                    value = withContext(Dispatchers.IO) {
                        // The media database first, when it still describes this file.
                        val file = java.io.File(version.path)
                        MediaInfoStore.records[version.path]?.takeIf { it.matches(file.length(), file.lastModified()) }?.facts()
                            ?: readVersionFacts(version.path)
                    }
                }
                val selected = version.path == selectedPath
                val gel = if (version.native3d) GelViolet else AmberCore
                val shape = RoundedCornerShape(16.dp)
                TvFocusableSlot(isTelevision = isTelevision, shape = shape, onActivate = { onPick(version) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .heightIn(min = 64.dp)
                            .clip(shape)
                            .background(if (selected) gel.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
                            .border(if (selected) 1.5.dp else 1.dp, if (selected) gel else Color.White.copy(alpha = 0.12f), shape)
                            .selectable(selected = selected, role = Role.RadioButton) { onPick(version) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (version.native3d) Icons.Rounded.ViewInAr else Icons.Rounded.Movie,
                            contentDescription = null, tint = gel, modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(versionTitle(version), color = TextBright, fontSize = CineType.Body, fontWeight = FontWeight.Bold)
                                if (version.path == recommendedPath) CineBadge("Recommended here", gel = GelMint)
                                if ((PlaybackProgressCache.positions[version.path] ?: 0L) > 15_000L) {
                                    CineBadge("Resume ${formatClock(PlaybackProgressCache.positions[version.path] ?: 0L)}", gel = AmberCore)
                                }
                            }
                            val line = versionSummary(facts)
                            if (line.isNotEmpty()) Text(line.joinToString(" · "), color = TextMuted, fontSize = CineType.Label)
                            Text(version.item.video.name, color = TextFaint, fontSize = CineType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** "3D · Half SBS (likely)", "3D · layout unknown" or "2D": the stereo evidence in plain words. */
internal fun versionTitle(version: FilmVersion): String = when {
    version.native3d -> "3D · ${version.layout!!.label}" +
        if (version.evidence.kind == StereoEvidenceKind.LIKELY) " (likely)" else ""
    version.evidence.kind == StereoEvidenceKind.UNKNOWN_PACKING -> "3D · layout unknown"
    version.evidence.kind == StereoEvidenceKind.CONFLICTING -> "3D · conflicting markers"
    else -> "2D"
}

/** Only a native 3D version on connected glasses that are still in their own 2D mode needs the guide. */
internal fun needs3dSwitchGuide(native3d: Boolean, glassesActive: Boolean, hardware3d: Boolean) =
    native3d && glassesActive && !hardware3d

/**
 * Illustrated preparation before a native 3D version starts while the glasses are in 2D. It is
 * optional: Play works either way, and switching on the glasses directly works without it.
 * "3D" is only reported once the glasses' screen really changed shape.
 */
@Composable
internal fun Prepare3dDialog(onPlay: () -> Unit, onCancel: () -> Unit) {
    val ready = GlassesDisplay3d.active
    ProjectedDialog(onDismissRequest = onCancel) {
        CineExperiencePanel(
            icon = Icons.Rounded.ViewInAr,
            accent = if (ready) GelMint else GelViolet,
            title = if (ready) "Your glasses' screen is in 3D" else "This version is native 3D",
            body = if (ready) "The film can start." else
                "CineVault can't switch the glasses for you. The screen may go black for a moment while they change.",
            steps = if (ready) emptyList() else listOf(
                "Use the glasses' own control to switch to 3D",
                "If Android asks about the display, answer it yourself",
                "Then press Play"
            ),
            actions = listOf(
                ExperienceAction("Cancel") { onCancel() },
                ExperienceAction(if (ready) "Play" else "Play now", primary = true) { onPlay() }
            )
        )
    }
}
