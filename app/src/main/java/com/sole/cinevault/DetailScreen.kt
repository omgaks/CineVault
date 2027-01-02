package com.sole.cinevault

import com.sole.cinevault.metadata.*
import com.sole.cinevault.metadata.artworkstudio.*
import com.sole.cinevault.library.*

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.border
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sole.cinevault.tvmode.TelevisionModeDetector
import com.sole.cinevault.tvmode.TvFocusableSlot
import com.sole.cinevault.ui.theme.*

// Persists Detail screen scroll position per movie across navigation —
// FIX: tapping into an Actor/Genre/Director/Collection page and then Back
// used to always land back at the very top of Detail, because that push
// removes DetailScreen from composition entirely (only the top of the nav
// stack renders); a fresh instance means rememberScrollState() has no
// memory of where you were. Keyed by video path so different movies don't
// share a scroll position, but returning to the SAME movie lands you right
// back where you tapped away from (e.g. the Cast & Crew row).
private object DetailScrollState {
    private val positions = mutableMapOf<String, Int>()
    fun get(key: String): Int = positions[key] ?: 0
    fun set(key: String, value: Int) { positions[key] = value }
}

@Composable
fun DetailScreen(
    item: VideoWithMetadata,
    onBack: () -> Unit,
    // Receives the version to play: the item itself unless the film has other versions.
    onPlay: (VideoWithMetadata) -> Unit,
    onGenreClick: (String) -> Unit = {},
    onDirectorClick: (String) -> Unit = {},
    onActorClick: (Int, String, String?) -> Unit = { _, _, _ -> },
    onNativeCollectionClick: (Int, String) -> Unit = { _, _ -> },
    onCuratedCollectionClick: (String) -> Unit = {},
    // Franchise strip: the rest of this film's collection / universe.
    libraryVideos: List<VideoWithMetadata> = emptyList(),
    onOpenFilm: (VideoWithMetadata) -> Unit = {},
    onUniverseClick: (String) -> Unit = {},
    onSearchLibrary: (String) -> Unit = {},
    // Called after a manual "Fix Match" is applied, with the freshly
    // re-matched metadata. The caller (wherever this screen is invoked from,
    // e.g. MainActivity's nav stack) should update whatever it holds for
    // this destination so `item` comes back in as the new value on the next
    // recomposition — DetailScreen itself doesn't own that state.
    onMetadataUpdated: (VideoWithMetadata) -> Unit = {},
    origin: FilmOrigin = FilmOrigin.FILM
) {
    val context = LocalContext.current
    // B12-03: the film's versions. Everything about the file (resume, tracks, path, Trakt)
    // follows the selected version; everything about the film stays on [item].
    val confirmedRevision = com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedRevision
    val versions = remember(item, libraryVideos, confirmedRevision) { filmVersions(context, item, libraryVideos) }
    // Without connected glasses the film is watched on the tablet, whatever the 3D setting says.
    val glasses3d = com.sole.cinevault.glasses.LocalAppGlassesSession.current?.active == true &&
        com.sole.cinevault.glasses.display.GlassesDisplay3d.active
    var pickedHere by remember(item.video.path, origin) { mutableStateOf<String?>(null) }
    val sharedPick = FilmVersionPicks.get(item, origin)
    val started = remember(versions, origin, glasses3d, sharedPick) { startVersion(context, item, versions, origin, glasses3d) }
    val version = versions.firstOrNull { it.path == pickedHere } ?: started
    val recommended = remember(versions, origin, glasses3d) {
        recommendedVersion(versions, item.video.path, want3d = glasses3d || origin == FilmOrigin.CINEMA_3D)
    }
    val playItem = version.item
    val playSelected = { onPlay(playItem) }
    val fullPath = detailLocation(playItem.video.path)
    val tracks by key(playItem.video.path) {
        produceState<List<String>>(emptyList(), playItem.video.path) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { detailTracks(playItem.video.path) }
        }
    }
    val savedPosition = remember(playItem.video.path) { loadPlaybackPosition(context, playItem.video.path) }
    val hasResumePosition = savedPosition > 15_000L
    val trailerSearchUrl = remember(item.title) { "https://www.youtube.com/results?search_query=${Uri.encode("${item.title} official trailer")}" }

    // Phase 5 of TV support: the Play/Resume button (and its neighbors —
    // Trailer, Fix Match, Metadata Studio) are now a real D-pad focus group,
    // reusing the exact TvFocusableSlot built for the player's transport row
    // (phase 4) rather than a second, screen-specific implementation. This
    // closes the gap phase 2 left open: TV Home's Movies/TV Shows shelves
    // push here, and before this phase there was nothing focusable on this
    // screen at all — a real dead end for a remote, not just an unpolished
    // one. Genre chips, director/collection links, and the cast row are
    // deliberately NOT covered by this phase — see this screen's TV support
    // status further down for why.
    val isTelevision = remember { TelevisionModeDetector.isRunningOnTelevision(context) }
    val focusManager = LocalFocusManager.current
    val playFocusRequester = remember { FocusRequester() }

    if (isTelevision) {
        LaunchedEffect(item.video.path) {
            playFocusRequester.requestFocus()
        }
    }

    // "Fix Match" — manual re-match flow for items TMDB matched incorrectly
    // or not at all (e.g. "Akira 30th Anniversary" before the filename
    // cleaner handled edition tags). See RematchDialog.kt / RematchViewModel.kt.
    var showRematch by remember { mutableStateOf(false) }
    var showMetadataStudio by remember { mutableStateOf(false) }
    var showMediaInfo by remember { mutableStateOf(false) }

    // Cast list — keyed consistently on item.tmdbId/item.type now (the
    // original had remember() keyed on item.video.path but the effect keyed
    // on tmdbId/type — harmless today, but a latent bug if a path is ever
    // re-matched to a different TMDB entry). The synchronous cache read in
    // remember{} is kept deliberately: the cast payload here is at most 16
    // actors, a small enough SharedPreferences read + parse that it's
    // imperceptible on the main thread, and it means a revisit to an
    // already-cached title renders the cast row instantly instead of
    // flashing "Loading cast..." for a frame — which, for a screen you
    // revisit constantly, matters more than the near-zero real cost of the
    // synchronous read. The one actual bug fixed here: the effect no longer
    // re-reads the cache a second time and reassigns state with what's
    // already there — it just checks what remember{} already loaded.
    var castList by remember(item.tmdbId, item.type) { mutableStateOf(loadCastCache(context, item.tmdbId, item.type)) }
    var castLoading by remember(item.tmdbId, item.type) { mutableStateOf(castList.isEmpty()) }

    LaunchedEffect(item.tmdbId, item.type) {
        val id = item.tmdbId
        if (id == null) { castLoading = false; return@LaunchedEffect }

        // Cache already checked synchronously above — only hit the network
        // if that came up empty. No redundant second cache read.
        if (castList.isNotEmpty()) { castLoading = false; return@LaunchedEffect }

        castLoading = true
        val freshCast = try {
            val credits = if (item.type == "tv") TmdbClient.api.getTvCredits(BuildConfig.TMDB_TOKEN, id) else TmdbClient.api.getMovieCredits(BuildConfig.TMDB_TOKEN, id)
            credits.cast.take(16)
        } catch (e: Exception) { emptyList() }

        castList = freshCast
        // Saving (unlike the read) happens after the network call already
        // completed, so dispatching it to IO here adds zero visible delay —
        // no flash risk, same reasoning that made the read revert worth it.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            saveCastCache(context, id, item.type, freshCast)
        }
        castLoading = false
    }

    // Dynamic theming — extracts the hero image's dominant dark-muted color
    // and tints the gradient overlay below with it, so each title gets a
    // subtle ambient color mood instead of an identical flat-black wash for
    // every movie. Runs on Dispatchers.IO since Palette.generate() does real
    // CPU work walking every pixel of the sampled bitmap — cheap at the tiny
    // size requested here, but still not something to run on the main/UI
    // thread. allowHardware(false) on this ONE dedicated image load is
    // required: Coil can hand back a "hardware bitmap" (GPU-only memory) for
    // normal display, which Palette can't read pixels from at all — the
    // AsyncImage composables elsewhere on this screen are untouched and keep
    // using Coil's normal (faster) hardware-bitmap path.
    var paletteAccentColor by remember(item.video.path) { mutableStateOf<Color?>(null) }
    val heroImageForPalette = item.backdropUrl ?: item.posterUrl
    LaunchedEffect(heroImageForPalette) {
        val url = heroImageForPalette
        if (url.isNullOrBlank()) { paletteAccentColor = null; return@LaunchedEffect }
        paletteAccentColor = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val request = coil.request.ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(120, 120) // Palette doesn't need full resolution — small and fast
                    .build()
                val result = coil.Coil.imageLoader(context).execute(request)
                val bitmap = (result as? coil.request.SuccessResult)?.drawable?.let { drawable ->
                    (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: run {
                        // Fallback for the rare non-bitmap drawable — draws it
                        // into a plain bitmap so Palette still has pixels to read.
                        val w = drawable.intrinsicWidth.coerceAtLeast(1)
                        val h = drawable.intrinsicHeight.coerceAtLeast(1)
                        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                        val canvas = android.graphics.Canvas(bmp)
                        drawable.setBounds(0, 0, w, h)
                        drawable.draw(canvas)
                        bmp
                    }
                } ?: return@withContext null
                // Prefers a dark-muted swatch so the tint stays moody and
                // cinematic rather than garish, falling back progressively if
                // this particular poster doesn't have one.
                val palette = androidx.palette.graphics.Palette.from(bitmap).generate()
                val swatch = palette.darkMutedSwatch ?: palette.mutedSwatch ?: palette.dominantSwatch
                swatch?.rgb?.let { Color(it) }
            } catch (e: Exception) {
                null
            }
        }
    }
    val animatedPaletteAccent by androidx.compose.animation.animateColorAsState(
        targetValue = paletteAccentColor ?: SpaceBlack,
        animationSpec = tween(700),
        label = "detailPaletteAccent"
    )

    Box(modifier = Modifier.fillMaxSize().background(SpaceBlack)) {
        val heroImage = item.backdropUrl ?: item.posterUrl
        if (!heroImage.isNullOrBlank()) {
            // Enlarged 30% (520 -> 676) and brightened — less darkening in the
            // background wash so the backdrop reads richer instead of murky.
            AsyncImage(model = heroImage, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(676.dp).blur(32.dp))
        }
        // Tinted with the extracted palette color instead of flat black —
        // falls back to SpaceBlack (a no-op tint) until extraction finishes
        // or if it fails, so this never blocks or breaks the existing look.
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colors = listOf(animatedPaletteAccent.copy(alpha = 0.30f), animatedPaletteAccent.copy(alpha = 0.55f), SpaceBlack), startY = 0f, endY = 1400f)))

        // FIX: rememberScrollState(initial = X) alone wasn't enough — it
        // seeds the position before the page has actually laid out, and
        // this page's height depends on the cast row, which loads
        // asynchronously. If the restored offset is taller than the page
        // is AT THAT INSTANT (before cast data arrives), Compose clamps it
        // straight back down near zero — looks identical to "the fix isn't
        // working" even though it's running. Explicitly re-scrolling once
        // cast data has settled (its size actually changes the page's
        // final height) fixes it for real. Only done once per visit via
        // the flag, so it doesn't yank the user's position if they're
        // already scrolling while cast data streams in.
        val detailScrollState = rememberScrollState()
        var hasRestoredDetailScroll by remember(item.video.path) { mutableStateOf(false) }
        LaunchedEffect(item.video.path, castList) {
            if (!hasRestoredDetailScroll) {
                val target = DetailScrollState.get(item.video.path)
                if (target > 0) detailScrollState.scrollTo(target)
                hasRestoredDetailScroll = true
            }
        }
        LaunchedEffect(detailScrollState) {
            snapshotFlow { detailScrollState.value }.collect { DetailScrollState.set(item.video.path, it) }
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(detailScrollState)) {
            // Small poster thumbnail removed — the big hero backdrop is the
            // only poster now, enlarged 30% (380 -> 494) and brightened to
            // match, since it no longer has to share visual weight.
            Box(modifier = Modifier.fillMaxWidth().height(494.dp)) {
                if (!heroImage.isNullOrBlank()) { AsyncImage(model = heroImage, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f), SpaceBlack))))
                Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 22.dp, bottom = 18.dp)) {
                    Text(text = item.title, color = TextBright, fontSize = 26.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (item.subtitle.isNotBlank()) { Spacer(modifier = Modifier.height(4.dp)); Text(text = item.subtitle, color = TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                Spacer(modifier = Modifier.height(14.dp))

                // Rating badges — real logo marks, matching the player screen, now with a breathing amber glow
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    if ((item.rating ?: 0.0) > 0.0) TmdbBadge(value = formatRating(item.rating))
                    val imdbRating = item.imdbRating
                    if (!imdbRating.isNullOrBlank() && imdbRating != "N/A") ImdbBadge(value = imdbRating)
                    val rtRating = item.rottenTomatoesRating
                    if (!rtRating.isNullOrBlank() && rtRating != "N/A") RottenTomatoesBadge(value = rtRating)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tech badges — uniform height, glowing amber-glass border, small icon per type
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    TechBadge(text = item.type.uppercase(), icon = if (item.type.equals("tv", ignoreCase = true)) Icons.Rounded.Tv else Icons.Rounded.Movie)
                    detailExtension(playItem.video.name)?.let {
                        TechBadge(text = it, icon = Icons.Rounded.InsertDriveFile)
                    }
                }
                if (tracks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(tracks.joinToString("\n"), color = TextMuted, fontSize = 15.sp, lineHeight = 22.sp)
                }

                // Genre chips — tappable into a filtered library view of everything
                // else you own in that genre.
                if (item.genres.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .then(
                                if (isTelevision) {
                                    Modifier.onKeyEvent { keyEvent ->
                                        if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
                                        when (keyEvent.key) {
                                            Key.DirectionLeft -> {
                                                focusManager.moveFocus(FocusDirection.Left)
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                focusManager.moveFocus(FocusDirection.Right)
                                                true
                                            }
                                            else -> false
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        item.genres.forEach { genre ->
                            TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(50), onActivate = { onGenreClick(genre) }) {
                                GenreChip(text = genre, onClick = { onGenreClick(genre) })
                            }
                        }
                    }
                }

                // Director + collection — tappable into their own filtered pages.
                // A movie can belong to both a native TMDB collection and a
                // curated one (e.g. MCU) at once, so both render if present.
                if (!item.director.isNullOrBlank() || item.collectionName != null || item.curatedCollections.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.then(
                            if (isTelevision) {
                                Modifier.onKeyEvent { keyEvent ->
                                    if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
                                    when (keyEvent.key) {
                                        Key.DirectionUp -> {
                                            focusManager.moveFocus(FocusDirection.Up)
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            focusManager.moveFocus(FocusDirection.Down)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                    ) {
                        val director = item.director
                        if (!director.isNullOrBlank()) {
                            TvFocusableSlot(isTelevision = isTelevision, onActivate = { onDirectorClick(director) }) {
                                Text(
                                    text = "Directed by $director",
                                    color = AmberCore, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { onDirectorClick(director) }
                                )
                            }
                        }
                        val collectionId = item.collectionId
                        val collectionName = item.collectionName
                        if (collectionId != null && collectionName != null) {
                            TvFocusableSlot(isTelevision = isTelevision, onActivate = { onNativeCollectionClick(collectionId, collectionName) }) {
                                Text(
                                    text = "Part of the $collectionName",
                                    color = AmberCore, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { onNativeCollectionClick(collectionId, collectionName) }
                                )
                            }
                        }
                        item.curatedCollections.forEach { curated ->
                            TvFocusableSlot(isTelevision = isTelevision, onActivate = { onCuratedCollectionClick(curated) }) {
                                Text(
                                    text = "Part of the $curated",
                                    color = AmberCore, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { onCuratedCollectionClick(curated) }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action buttons — Resume shrunk down so it no longer competes visually with Play
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .then(
                            if (isTelevision) {
                                Modifier.onKeyEvent { keyEvent ->
                                    if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
                                    when (keyEvent.key) {
                                        Key.DirectionLeft -> {
                                            focusManager.moveFocus(FocusDirection.Left)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            focusManager.moveFocus(FocusDirection.Right)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    TvFocusableSlot(
                        isTelevision = isTelevision,
                        focusRequester = playFocusRequester,
                        shape = RoundedCornerShape(40.dp),
                        onActivate = playSelected
                    ) {
                    Button(
                        onClick = playSelected, shape = RoundedCornerShape(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGlow, contentColor = Color.Black),
                        contentPadding = PaddingValues(
                            horizontal = if (hasResumePosition) 18.dp else 24.dp,
                            vertical = if (hasResumePosition) 9.dp else 12.dp
                        )
                    ) {
                        Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(if (hasResumePosition) 15.dp else 18.dp))
                        Spacer(modifier = Modifier.width(if (hasResumePosition) 5.dp else 6.dp))
                        Text(
                            if (hasResumePosition) "Resume · ${formatResumeTime(savedPosition)}" else "Play",
                            fontWeight = FontWeight.Black,
                            fontSize = if (hasResumePosition) 12.5.sp else 14.sp
                        )
                    }
                    }
                    // Trailer — custom clapperboard mark instead of a generic library
                    // icon, with the same strong breathing amber glow as the rating pills
                    val trailerGlow = rememberPillGlowAlpha()
                    val onTrailerClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trailerSearchUrl))) }
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(40.dp), onActivate = onTrailerClick) {
                    Button(onClick = onTrailerClick,
                        shape = RoundedCornerShape(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GlassSurface, contentColor = TextBright),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                        modifier = Modifier.strongPillGlow(glow = trailerGlow, cornerRadius = 40.dp, glowRadius = 40.dp)) {
                        ClapperboardIcon(size = 16.dp, tint = AmberCore)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Trailer", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    }
                    // Fix Match — opens RematchDialog to manually correct a
                    // wrong or missing TMDB match (e.g. special-edition
                    // filenames that slipped past the automatic cleaner).
                    val rematchGlow = rememberPillGlowAlpha()
                    val onFixMatchClick = { showRematch = true }
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(40.dp), onActivate = onFixMatchClick) {
                    Button(onClick = onFixMatchClick,
                        shape = RoundedCornerShape(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GlassSurface, contentColor = TextBright),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                        modifier = Modifier.strongPillGlow(glow = rematchGlow, cornerRadius = 40.dp, glowRadius = 40.dp)) {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null, tint = AmberCore, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fix Match", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    }
                    val metadataStudioGlow = rememberPillGlowAlpha()
                    val onMetadataStudioClick = { showMetadataStudio = true }
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(40.dp), onActivate = onMetadataStudioClick) {
                    Button(
                        onClick = onMetadataStudioClick,
                        shape = RoundedCornerShape(40.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GlassSurface,
                            contentColor = TextBright
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                        modifier = Modifier.strongPillGlow(
                            glow = metadataStudioGlow,
                            cornerRadius = 40.dp,
                            glowRadius = 40.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Collections,
                            contentDescription = null,
                            tint = AmberCore,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Metadata Studio", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    }
                    val onMediaInfoClick = { showMediaInfo = true }
                    TvFocusableSlot(isTelevision = isTelevision, shape = RoundedCornerShape(40.dp), onActivate = onMediaInfoClick) {
                    Button(
                        onClick = onMediaInfoClick,
                        shape = RoundedCornerShape(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GlassSurface, contentColor = TextBright),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.InsertDriveFile, contentDescription = null, tint = AmberCore, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Media info", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    }
                }

                if (versions.size > 1) {
                    Spacer(modifier = Modifier.height(20.dp))
                    FilmVersionPanel(
                        versions = versions, selectedPath = version.path, recommendedPath = recommended.path,
                        isTelevision = isTelevision
                    ) { chosen ->
                        pickedHere = chosen.path
                        FilmVersionPicks.pick(item, origin, chosen.path)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                val overview = item.overview
                if (!overview.isNullOrBlank()) {
                    SectionTitle("Overview")
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = overview, color = TextMuted, fontSize = 15.sp, lineHeight = 22.sp)
                    Spacer(modifier = Modifier.height(26.dp))
                }

                SectionTitle("Cast & Crew")
                Spacer(modifier = Modifier.height(12.dp))
                when {
                    castLoading && castList.isEmpty() -> CastRowShimmer()
                    castList.isEmpty() -> Text(text = "Cast info not available.", color = TextFaint, fontSize = 14.sp)
                    else -> LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.then(
                            if (isTelevision) {
                                Modifier.onKeyEvent { keyEvent ->
                                    if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
                                    when (keyEvent.key) {
                                        Key.DirectionLeft -> {
                                            focusManager.moveFocus(FocusDirection.Left)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            focusManager.moveFocus(FocusDirection.Right)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                    ) {
                        items(castList) { cast ->
                            // Same fallback CastCard's own onCardClick uses
                            // internally (DetailScreenVisualComponents.kt) —
                            // duplicated here rather than restructured,
                            // since CastCard doesn't accept a modifier param
                            // and is used elsewhere; this keeps that file
                            // completely untouched.
                            val actorId = cast.id
                            val castName = cast.name
                            val onActivateCastCard = {
                                if (actorId != null && !castName.isNullOrBlank()) {
                                    onActorClick(actorId, castName, cast.profile_path)
                                } else {
                                    val safeName = castName ?: "Unknown"
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode("$safeName ${item.title}")}")))
                                }
                            }
                            TvFocusableSlot(isTelevision = isTelevision, shape = CircleShape, onActivate = onActivateCastCard) {
                                CastCard(cast = cast, movieName = item.title, onActorClick = onActorClick)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                com.sole.cinevault.collections.FranchiseStrip(
                    item = item,
                    libraryVideos = libraryVideos,
                    isTelevision = isTelevision,
                    onOpenFilm = onOpenFilm,
                    onOpenCollection = onNativeCollectionClick,
                    onOpenUniverse = onUniverseClick,
                    onSearchLibrary = onSearchLibrary
                )

                Spacer(modifier = Modifier.height(28.dp))
                Text(text = "File", color = TextFaint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = fullPath, color = TextFaint.copy(alpha = 0.7f), fontSize = 13.sp, lineHeight = 19.sp)
                MovieIdentityExport(playItem)
                TraktPanel(playItem)
                Spacer(modifier = Modifier.height(110.dp))
            }
        }

        // Back button — glass circle
        TvFocusableSlot(
            isTelevision = isTelevision,
            modifier = Modifier.align(Alignment.TopStart),
            shape = CircleShape,
            onActivate = onBack
        ) {
            Box(modifier = Modifier.padding(14.dp).size(42.dp).clip(CircleShape).background(GlassSurfaceStrong).clickable { onBack() }, contentAlignment = Alignment.Center) {
                Icon(imageVector = Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextBright, modifier = Modifier.size(22.dp))
            }
        }

        if (showMediaInfo) {
            com.sole.cinevault.mediainfo.MediaInfoDialog(
                title = item.title, path = playItem.video.path, item = playItem,
                // libraryVideos leaves out Secret and restricted files; nothing is stored for those.
                store = libraryVideos.any { it.video.path == playItem.video.path }
            ) { showMediaInfo = false }
        }

        if (showMetadataStudio) {
            ArtworkStudioDialog(
                items = listOf(item),
                initialTool = ArtworkStudioTool.OVERVIEW,
                onDismiss = { showMetadataStudio = false },
                onApplied = { updatedItems ->
                    updatedItems.firstOrNull()?.let(onMetadataUpdated)
                }
            )
        }

        if (showRematch) {
            RematchDialog(
                currentItem = item,
                onDismiss = { showRematch = false },
                onApplied = { updated ->
                    showRematch = false
                    onMetadataUpdated(updated)
                }
            )
        }
    }
}

private fun formatResumeTime(positionMs: Long): String { val s = positionMs / 1000; val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60; return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec) }

@Composable

private fun formatRating(rating: Double?): String = if (rating == null || rating <= 0.0) "N/A" else String.format("%.1f", rating)

private fun castCacheKey(tmdbId: Int?, type: String) = "cast_${type}_${tmdbId ?: 0}"

// FIX: Phase 4 of the SharedPreferences-as-database migration — see
// CastCacheDatabase.kt for the full reasoning. Same one-time migration
// pattern as previous phases: guarded by a persisted flag so the legacy
// prefs file only ever gets scanned once.
private const val CAST_CACHE_MIGRATION_DONE_KEY = "cast_cache_room_migration_done"
private var castCacheMigrationChecked = false

private fun ensureCastCacheMigratedToRoom(context: Context) {
    if (castCacheMigrationChecked) return
    castCacheMigrationChecked = true
    val settingsPrefs = context.getSharedPreferences("cinevault_cast_cache_settings", Context.MODE_PRIVATE)
    if (settingsPrefs.getBoolean(CAST_CACHE_MIGRATION_DONE_KEY, false)) return

    val legacyPrefs = context.getSharedPreferences("cinevault_cast_cache", Context.MODE_PRIVATE)
    val legacyEntries = legacyPrefs.all
    if (legacyEntries.isNotEmpty()) {
        val dao = CastCacheDatabase.getInstance(context).castCacheDao()
        val migrated = legacyEntries.mapNotNull { (cacheKey, rawValue) ->
            val json = rawValue as? String ?: return@mapNotNull null
            try {
                val cast = Gson().fromJson<List<TmdbCastMember>>(json, object : TypeToken<List<TmdbCastMember>>() {}.type)
                CastCacheEntity(cacheKey, cast ?: emptyList())
            } catch (_: Exception) {
                // Skip a corrupted individual entry rather than fail the
                // whole migration over one bad row.
                null
            }
        }
        if (migrated.isNotEmpty()) dao.upsertAll(migrated)
        legacyPrefs.edit().clear().apply()
    }
    settingsPrefs.edit().putBoolean(CAST_CACHE_MIGRATION_DONE_KEY, true).apply()
}

private fun saveCastCache(context: Context, tmdbId: Int, type: String, cast: List<TmdbCastMember>) {
    ensureCastCacheMigratedToRoom(context)
    try {
        CastCacheDatabase.getInstance(context).castCacheDao()
            .upsert(CastCacheEntity(castCacheKey(tmdbId, type), cast))
    } catch (_: Exception) {
    }
}

private fun loadCastCache(context: Context, tmdbId: Int?, type: String): List<TmdbCastMember> {
    if (tmdbId == null) return emptyList()
    ensureCastCacheMigratedToRoom(context)
    return try {
        CastCacheDatabase.getInstance(context).castCacheDao().getEntity(castCacheKey(tmdbId, type))?.castMembers ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }
}
