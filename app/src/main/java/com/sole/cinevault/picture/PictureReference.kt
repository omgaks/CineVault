package com.sole.cinevault.picture

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.sole.cinevault.ui.theme.AmberCore
import com.sole.cinevault.ui.theme.TextBright
import com.sole.cinevault.ui.theme.TextMuted

/**
 * The film or episode the Studio is tuning. [artwork] is an already-cached library image
 * (poster for films, still or poster for episodes); no new downloads or frame captures.
 */
data class PictureReference(
    val path: String,
    val title: String,
    val detail: String?,
    val artwork: String?,
    /** Profile-local series identity ("tv<tmdbId>") for an episode, else null. */
    val seriesKey: String?,
    /** Shared by every copy of one film (2D, 3D, 4K), so what kind of film it is is chosen once. */
    val filmKey: String? = null,
)

/** Null when the file can't be told apart safely: no online match and no year in its name. */
internal fun pictureFilmKey(tmdbId: Int?, fileName: String): String? =
    tmdbId?.takeIf { it > 0 }?.let { "film$it" }
        ?: com.sole.cinevault.library.filmNameKey(fileName)?.takeIf { it.year != null }?.let { "name" + it.toString().hashCode().toString(16) }

/**
 * Optional series-wide manual content choice, per profile. Only saved when the user picks
 * "Whole series"; an episode's own saved choice always wins over it.
 */
object PictureSeriesMemory {
    private const val PREFS = "cinevault_picture_series"

    fun load(context: Context, seriesKey: String): PictureContent? =
        com.sole.cinevault.profiles.ProfileStore.prefsFor(context, PREFS).getString(seriesKey, null)
            ?.let { runCatching { PictureContent.valueOf(it) }.getOrNull() }
            ?.takeIf { it != PictureContent.AUTO }

    fun save(context: Context, seriesKey: String, content: PictureContent) {
        val editor = com.sole.cinevault.profiles.ProfileStore.prefsFor(context, PREFS).edit()
        if (content == PictureContent.AUTO) editor.remove(seriesKey) else editor.putString(seriesKey, content.name)
        editor.apply()
    }
}

/**
 * When an automatic change (content profile, grain or source quality) may reach the screen.
 * A change that alters the picture waits while enhancement is visibly running mid-playback;
 * it applies before the first frame, while paused, on a seek, or with the Studio open.
 * Custom slider values are never touched by these changes in the first place.
 */
object PictureTransitionPolicy {
    fun mustWait(changesPicture: Boolean, active: Boolean, playing: Boolean, panelOpen: Boolean, firstFrameShown: Boolean): Boolean =
        changesPicture && active && playing && !panelOpen && firstFrameShown
}

/** Pure series-inheritance rules, shared by the controller and its tests. */
object PictureSeriesPolicy {
    /**
     * What an episode opens with: its own saved choice wins; an explicit Auto stays Auto; only an
     * episode with no choice of its own follows a series-wide choice. Returns (content, inherited).
     */
    fun resolve(saved: PictureContent, explicitAuto: Boolean, series: PictureContent?): Pair<PictureContent, PictureContent?> =
        if (saved == PictureContent.AUTO && !explicitAuto && series != null && series != PictureContent.AUTO) series to series
        else saved to null

    /** What to save for the episode: an unchanged inherited choice is saved as "follow the series". */
    fun contentToSave(current: PictureContent, inherited: PictureContent?): PictureContent =
        if (inherited != null && current == inherited) PictureContent.AUTO else current
}

/** "1080p · HEVC · 10-bit · 24 fps", from verified media facts only; null when nothing is known. */
internal fun pictureSourceFacts(profile: PictureSourceQualityProfile): String? {
    val resolution = when (profile.resolution) {
        PictureSourceResolution.SD -> "SD"
        PictureSourceResolution.HD -> "720p"
        PictureSourceResolution.FULL_HD -> "1080p"
        PictureSourceResolution.QHD -> "1440p"
        PictureSourceResolution.UHD -> "4K"
        PictureSourceResolution.UNKNOWN -> null
    }
    val parts = listOfNotNull(
        resolution,
        profile.codec,
        profile.bitDepth?.takeIf { it > 8 }?.let { "$it-bit" },
        profile.frameRate?.let { "${kotlin.math.round(it).toInt()} fps" },
        "HDR".takeIf { profile.hdr },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** "Film · Library · high", "Film · Safe fallback", "Anime · Manual". */
internal fun pictureProfileLine(result: PictureClassification): String = buildString {
    append(result.content.label)
    append(" · ")
    append(result.source.label)
    if (result.source !in setOf(PictureEvidenceSource.MANUAL, PictureEvidenceSource.SERIES, PictureEvidenceSource.SAME_FILM) &&
        result.source != PictureEvidenceSource.FALLBACK) {
        append(" · ")
        append(result.confidence.name.lowercase())
    }
}

/**
 * Compact reference row at the top of the Studio: small artwork, title, source facts and the
 * active profile with where it came from. Shown only for the title that is actually playing,
 * so autoplay never shows the previous film's artwork.
 */
@Composable
internal fun PictureReferenceRow(controller: PictureEnhanceController, modifier: Modifier = Modifier) {
    val reference = controller.reference?.takeIf { controller.isCurrentTitle(it.path) }
    val profileLine = pictureProfileLine(controller.effectiveClassification)
    val facts = pictureSourceFacts(controller.sourceQuality)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = listOfNotNull(reference?.title, reference?.detail, facts, profileLine).joinToString(", ")
        },
    ) {
        Box(
            Modifier.size(width = 34.dp, height = 50.dp).clip(RoundedCornerShape(6.dp))
                .background(TextMuted.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            val artwork = reference?.artwork
            // Reset per title, so a failure on one film never hides the next film's artwork.
            var failed by remember(artwork) { mutableStateOf(false) }
            if (artwork != null && !failed) {
                val context = LocalContext.current
                // Cached artwork only: the library already downloaded it; never fetch or capture here.
                val request = remember(artwork) {
                    ImageRequest.Builder(context).data(artwork)
                        .networkCachePolicy(CachePolicy.DISABLED).build()
                }
                AsyncImage(model = request, contentDescription = null,
                    contentScale = ContentScale.Crop, onError = { failed = true },
                    modifier = Modifier.size(width = 34.dp, height = 50.dp))
            } else {
                // Genuinely no cached artwork: a clear film-strip mark, not an empty tile.
                Icon(Icons.Rounded.Theaters, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(reference?.title ?: "Now playing", color = TextBright, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val second = listOfNotNull(reference?.detail?.takeIf { it.isNotBlank() }, facts).joinToString(" · ")
            if (second.isNotEmpty()) {
                Text(second, color = TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            Text(profileLine, color = AmberCore, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            // "Look at the film" (experimental): one quiet line, a spinner only while it works.
            controller.visualStatus?.let { status ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (status.busy) {
                        CircularProgressIndicator(color = AmberCore, strokeWidth = 1.5.dp, modifier = Modifier.size(10.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(status.label, color = TextMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    val path = controller.titlePath
                    if (!status.busy && status !is com.sole.cinevault.picture.visual.PictureVisualStatus.Off &&
                        path != null && controller.canReanalyse(path)) {
                        Spacer(Modifier.width(6.dp))
                        Text("Look again", color = AmberCore, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { controller.requestReanalysis(path) })
                    }
                }
            }
        }
    }
}

/**
 * After a manual content choice on an episode: apply it to this episode only (the default,
 * already saved) or to the whole series. Never assigned series-wide without this tap.
 */
@Composable
internal fun PictureSeriesScopeRow(controller: PictureEnhanceController, modifier: Modifier = Modifier) {
    if (!controller.offerSeriesScope) return
    val content = controller.settings.content
    val label = if (content == PictureContent.AUTO) "Use Auto for the whole series" else "Use ${content.label} for the whole series"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Text("Saved for this episode.", color = TextMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Box(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(AmberCore.copy(alpha = 0.14f))
                .clickable(role = Role.Button) { controller.applyContentToSeries() }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = AmberCore, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

