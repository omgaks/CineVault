package com.sole.cinevault

import com.sole.cinevault.library.*
import com.sole.cinevault.collections.CollectionPageV2
import com.sole.cinevault.collections.CollectionSource
import com.sole.cinevault.collections.CustomCollections
import com.sole.cinevault.collections.CustomCollectionsScreen
import com.sole.cinevault.collections.WantlistScreen
import com.sole.cinevault.collections.UniverseCatalog
import com.sole.cinevault.collections.loadCollectionPageV2Enabled
import com.sole.cinevault.network.*
import com.sole.cinevault.smb.loadSmbShares
import com.sole.cinevault.tvmode.TelevisionModeDetector
import com.sole.cinevault.tvmode.TvHomeScreen
import com.sole.cinevault.tvmode.TvShelf
import com.sole.cinevault.tvmode.TvShelfItem
import com.sole.cinevault.glasses.AppCinemaVoidPad
import com.sole.cinevault.glasses.GlassesFilmOwner
import com.sole.cinevault.glasses.BrowseRoute
import com.sole.cinevault.glasses.ProvideAppGlassesSession
import com.sole.cinevault.glasses.browseRouteFromSession
import com.sole.cinevault.glasses.shouldFollowMirror
import com.sole.cinevault.glasses.tutorial.GlassesFirstRunTutorial
import com.sole.cinevault.glasses.tutorial.GlassesGestureTutorialScreen
import com.sole.cinevault.glasses.tutorial.hasSeenGlassesFirstRunTutorial
import com.sole.cinevault.glasses.tutorial.markGlassesFirstRunTutorialSeen

import android.os.Build
import android.os.Bundle
import android.app.Activity
import android.content.Intent
import android.content.Context
import android.content.res.Configuration
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.ui.theme.CineVaultTheme
import com.sole.cinevault.ui.theme.usesSideRail
import com.sole.cinevault.glasses.display.CineVaultTabletSessionHost
import com.sole.cinevault.glasses.display.CineVaultRenderDestination
import com.sole.cinevault.glasses.display.LocalCineVaultComposeAppState
import com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination
import com.sole.cinevault.glasses.display.CineVaultNavigationKeyFactory
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.sole.cinevault.subtitles.SubtitleImportEngine
import com.sole.cinevault.subtitles.GeneratedSubtitleStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { /* no-op either way — the foreground service still runs without it, it just won't show a visible notification until granted */ }

    /** Asks for the notification permission once, the first time a video plays. */
    fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = getSharedPreferences("cinevault_prompts", MODE_PRIVATE)
        if (prefs.getBoolean("notification_permission_asked", false)) return
        prefs.edit().putBoolean("notification_permission_asked", true).apply()
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        android.widget.Toast.makeText(
            this,
            "Allow notifications to get playback controls in your notification shade",
            android.widget.Toast.LENGTH_LONG
        ).show()
        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.sole.cinevault.library.VideoThumbnailHelper.applyBudget(DeviceCapabilities.budget(this))

        // Crash logger — writes any uncaught exception's full stack trace to
        // an app-internal file (filesDir, always readable by the app itself
        // regardless of Android version — no adb, no file-manager access,
        // no permissions needed). Settings > About > View Crash Log reads it
        // back so a crash can actually be diagnosed from a tablet-only
        // workflow instead of guessing blind. Still calls the real default
        // handler afterward so the OS crash behavior is unchanged.
        installCrashLogger(applicationContext)
        // Session diagnostics from launch (Settings › You & app › About › Diagnostics).
        com.sole.cinevault.glasses.GlassesTrace.attach(applicationContext)
        com.sole.cinevault.glasses.GlassesTrace.event("lifecycle create restored=${savedInstanceState != null}")

        // Cleans up imported subtitle files older than a week — see
        // SubtitleImportEngine.cleanOldCache() for why this exists (that
        // directory only ever grew, never shrank, before this). Launched
        // on lifecycleScope/IO so it never blocks app startup and cancels
        // itself automatically if the Activity doesn't survive long enough
        // to finish, which is fine for a disposable-cache cleanup pass.
        lifecycleScope.launch(Dispatchers.IO) {
            SubtitleImportEngine.cleanOldCache(applicationContext)
            GeneratedSubtitleStore.cleanOldGenerated(applicationContext)
        }

        // Required for the lock-screen/media notification (CineVaultPlaybackService.kt)
        // to actually be visible on Android 13+. The service itself still runs and
        // keeps playback alive without this permission — it just has no visible
        // controls until granted.
        // Asked at first playback instead (see requestNotificationPermissionOnce)
        // so the request arrives with a reason, not cold at launch.

        // Previously forced screenBrightness = 1.0f here at app launch,
        // app-wide — same anti-pattern already removed from the video
        // player and from ForceCineVaultBrightness() in Screens.kt (see
        // that file for the full explanation). This was actually the root
        // cause of "Library looks dim compared to Home": Home/Search were
        // artificially forcing max brightness the whole time they were on
        // screen and only reverting it on exit, so leaving them just
        // revealed the real (non-inflated) brightness for the first time.
        // Removing all three forcing points means the app now consistently
        // respects whatever the person's actual device brightness is,
        // everywhere, all the time — and stops silently burning battery on
        // Home/Search too.

        // Required: allows player to draw behind system bars for true immersive mode
        WindowCompat.setDecorFitsSystemWindows(window, false)

        handleIncomingIntent(intent)

        setContent {
            CineVaultTheme {
                CineVaultTabletSessionHost()
            }
        }
    }

    // "Open with CineVault" (file managers, browsers, other apps sharing a
    // link) and "Share to CineVault" both arrive as a fresh Intent here.
    // android:launchMode="singleTask" (AndroidManifest.xml) routes a second
    // VIEW/SEND intent while the app is already running through THIS
    // callback instead of spawning a duplicate MainActivity instance.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri: android.net.Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    text?.let { android.net.Uri.parse(it) }
                } else {
                    // A shared video FILE (not a link) arrives as a content:// stream Uri here.
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            IncomingIntentHolder.pendingUri = uri
        }
        if (intent.action == com.sole.cinevault.widget.WidgetPlayRequest.ACTION_TAB) {
            com.sole.cinevault.widget.WidgetPlayRequest.pendingTab =
                intent.getIntExtra(com.sole.cinevault.widget.WidgetPlayRequest.EXTRA_TAB, 0)
        }
        if (intent.action == com.sole.cinevault.widget.WidgetPlayRequest.ACTION) {
            com.sole.cinevault.widget.WidgetPlayRequest.pendingPath =
                intent.getStringExtra(com.sole.cinevault.widget.WidgetPlayRequest.EXTRA_PATH)
        }
    }

    // CineVault is a video-first player: leaving the app or locking the
    // screen pauses normal playback so audio never continues unexpectedly
    // in the background. Explicit Picture-in-Picture is the exception —
    // PiP remains a visible playback mode and is allowed to continue.
    private var stallProbe: kotlinx.coroutines.Job? = null

    private var projectedBeforePause = false
    private var resumeProjection: (() -> Boolean)? = null
    private var unlockJob: kotlinx.coroutines.Job? = null

    override fun onPause() {
        com.sole.cinevault.glasses.GlassesTrace.event("lifecycle pause")
        unlockJob?.cancel()
        projectedBeforePause = com.sole.cinevault.glasses.PlayerOutput.external != null
        super.onPause()
    }

    override fun onResume() {
        com.sole.cinevault.glasses.GlassesTrace.event("lifecycle resume")
        super.onResume()
        val restore = resumeProjection ?: return
        resumeProjection = null
        unlockJob = lifecycleScope.launch {
            repeat(40) {
                if (restore()) return@launch
                delay(125)
            }
            com.sole.cinevault.glasses.GlassesTrace.event("unlock projection unavailable; retained pause")
        }
    }

    // B11-01 diagnostics: the activity handles every configuration change itself (manifest
    // configChanges), so a mirror-mode storm on the tablet would re-lay-out the UI silently.
    private var lastConfigLine: String? = null
    private var configChanges = 0
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        configChanges++
        val line = hostConfigLine(newConfig.orientation, newConfig.screenWidthDp, newConfig.screenHeightDp,
            newConfig.smallestScreenWidthDp, newConfig.densityDpi, newConfig.uiMode, newConfig.screenLayout)
        if (line != lastConfigLine) {
            lastConfigLine = line
            com.sole.cinevault.glasses.GlassesTrace.event("host config changed $line count=$configChanges")
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        com.sole.cinevault.glasses.GlassesTrace.event("host window focus=$hasFocus")
    }

    override fun onStart() {
        com.sole.cinevault.glasses.GlassesTrace.event("lifecycle start")
        super.onStart()
        stallProbe = com.sole.cinevault.glasses.monitorForeground()
    }

    override fun onStop() {
        stallProbe?.cancel()
        stallProbe = null
        com.sole.cinevault.glasses.GlassesTrace.event("lifecycle stop finishing=$isFinishing changingConfig=$isChangingConfigurations")
        if (isFinishing && !isChangingConfigurations) {
            // Explicit exit (not minimize, not process death, which runs no code). CineVault's
            // presentation is released with this activity; what the glasses show next is
            // Android's own mirror, which the app can't control. If they were left in 3D, say so.
            // The pre-exit prompt (B11-03) has already warned about 3D; this only records it.
            val in3d = com.sole.cinevault.glasses.display.GlassesDisplay3d.wideDetected
            com.sole.cinevault.glasses.GlassesTrace.event("app exit explicit glassesIn3d=$in3d")
        }
        // Photo and video capture end here; Record Trace is separate and runs until the user stops it.
        com.sole.cinevault.glasses.capture.GlassesCapture.stop("host stopped")
        if (!isInPictureInPictureMode && !CineVaultPlayerHolder.isInPipMode) {
            resumeProjection = null
            val player = CineVaultPlayerHolder.currentPlayer
            val locked = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true ||
                getSystemService(android.os.PowerManager::class.java)?.isInteractive == false
            if (locked && projectedBeforePause && player != null && player.isPlaying &&
                player.receiverTransport()?.remote != true && player.currentMediaItem != null) {
                val item = player.currentMediaItem
                val profile = com.sole.cinevault.profiles.ProfileStore.activeProfileId()
                resumeProjection = restore@{
                    if (CineVaultPlayerHolder.currentPlayer !== player || player.currentMediaItem != item ||
                        player.playerError != null || player.playWhenReady || player.receiverTransport()?.remote == true ||
                        profile != com.sole.cinevault.profiles.ProfileStore.activeProfileId()) return@restore true
                    if (!mayResumeProjection(true, player.currentMediaItem == item,
                        getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false,
                        com.sole.cinevault.glasses.PlayerOutput.external != null,
                        player.receiverTransport()?.remote == true)) return@restore false
                    com.sole.cinevault.glasses.GlassesTrace.event("unlock projection restored")
                    player.play()
                    true
                }
            }
            player?.pause()
        }
        // Keep the home-screen widget's films current once playback has saved its position.
        com.sole.cinevault.widget.ContinueWatchingWidgetProvider.refresh(this)
        super.onStop()
    }

    // FIX: this override didn't exist at all before — meaning the app
    // could ENTER PiP mode (see the explicit enterPictureInPictureMode()
    // calls in VideoPlayerScreen.kt) but had no way to react once there.
    // Combined with the configChanges gap in AndroidManifest.xml (missing
    // smallestScreenSize, now fixed — that gap could make Android
    // recreate the whole Activity on a PiP transition, which is what was
    // actually behind "movie stopped playing and went to home screen"),
    // this bridges the mode change into Compose via
    // CineVaultPlayerHolder.isInPipMode so VideoPlayerScreen.kt can hide
    // its overlay chrome and show just the bare video, the correct look
    // for a PiP window rather than a cramped full player UI.
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        CineVaultPlayerHolder.isInPipMode = isInPictureInPictureMode
    }

    override fun onDestroy() {
        com.sole.cinevault.glasses.GlassesTrace.event("lifecycle destroy finishing=$isFinishing")
        // FIX: this only ever called .pause() — never .release() or
        // cleared CineVaultPlayerHolder. In the NORMAL teardown path this
        // doesn't actually leak: VideoPlayerScreen.kt's own
        // DisposableEffect already calls exoPlayer.release() and clears
        // currentPlayer/onNextRequested/onPreviousRequested when the
        // composable is disposed, which happens as part of Compose's own
        // lifecycle binding to this Activity's onDestroy. This is
        // defense-in-depth for the abnormal case — if that composable's
        // onDispose doesn't get a chance to run for some reason, the
        // ExoPlayer instance and its native MediaCodec resources would
        // otherwise stay referenced by the static CineVaultPlayerHolder
        // object indefinitely. release() is safe to call twice (idempotent
        // per Media3), so this costs nothing even when the normal path
        // already handled it.
        CineVaultPlayerHolder.currentPlayer?.apply {
            stop()
            release()
        }
        CineVaultPlayerHolder.currentPlayer = null
        CineVaultPlayerHolder.onNextRequested = null
        CineVaultPlayerHolder.onPreviousRequested = null
        super.onDestroy()
    }
}

@Composable
fun CineVaultRoot() {
    val host = LocalCineVaultRenderDestination.current == CineVaultRenderDestination.HOST_DISPLAY
    var showSplash by remember { mutableStateOf(host) }

    LaunchedEffect(Unit) {
        if (!host) return@LaunchedEffect
        delay(2200)
        showSplash = false
    }

    // One glasses session for the whole app: it starts when glasses are plugged in,
    // wherever the person is, and is shared with the player.
    ProvideAppGlassesSession {
        Crossfade(
            targetState = showSplash,
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            label = "cinevaultRootFade"
        ) { splashVisible ->
            if (splashVisible) {
                CineVaultSplashScreen()
            } else {
                com.sole.cinevault.profiles.ProfileGate { CineVaultApp() }
            }
        }
    }
}

@Composable
fun CineVaultSplashScreen() {
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(120)
        started = true
    }

    val logoAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        label = "logoAlpha"
    )

    val logoRise by animateFloatAsState(
        targetValue = if (started) 0f else 60f,
        animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        label = "logoRise"
    )

    val taglineAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = 900,
            delayMillis = 600,
            easing = FastOutSlowInEasing
        ),
        label = "taglineAlpha"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "glowBreathe")

    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.50f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080808)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(320.dp)
                .graphicsLayer { alpha = glowAlpha * logoAlpha }
                .blur(80.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE8A020).copy(alpha = 0.9f),
                            Color(0xFFB07818).copy(alpha = 0.4f),
                            Color.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(160.dp)
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .graphicsLayer {
                        alpha = logoAlpha
                        translationY = logoRise
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.cinevault_circle_logo),
                    contentDescription = "CineVault Logo",
                    modifier = Modifier.size(148.dp)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            androidx.compose.material3.Text(
                text = "CINEVAULT",
                color = Color.White.copy(alpha = logoAlpha),
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 6.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            androidx.compose.material3.Text(
                text = "Your Personal Cinema",
                color = Color(0xFFE8A020).copy(alpha = taglineAlpha),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 60.dp)
                .graphicsLayer { alpha = taglineAlpha }
        ) {
            Box(
                modifier = Modifier
                    .width(180.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFE8A020).copy(alpha = 0.6f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

// ── Navigation ───────────────────────────────────────────────────────────────
// Real back-stack, replacing the previous flat set of nullable state flags
// (selectedVideo / selectedDetail / selectedTvGroup with a hardcoded priority
// order in BackHandler). That approach happened to work for simple two-deep
// paths but wasn't actually tracking navigation history — it couldn't
// correctly express "TV show -> episode player -> back -> back" or any
// deeper chain, which is needed once Actor/Director/Genre/Collection pages
// (coming next) can push several layers deep from a Detail screen.
//
// Tab is always the BOTTOM of the stack for whichever tab is active; pushing
// a new destination (Detail, TvShow, Player, and — next round — Actor/
// Director/Genre/Collection) adds on top of it. Switching tabs via the
// bottom bar resets the stack to just that tab's root, matching standard
// bottom-nav behavior (each tab keeps its own root, not a deep independent
// history when you jump tabs).
sealed class Destination {
    data class Tab(val index: Int) : Destination()
    data class Detail(val item: VideoWithMetadata, val origin: FilmOrigin = FilmOrigin.FILM) : Destination()
    data class TvShow(val group: TvGroup) : Destination()
    data class Player(val video: VideoFile, val mediaType: String, val episodeList: List<VideoWithMetadata>) : Destination()
    data class GenrePage(val genreName: String) : Destination()
    data class DirectorPage(val directorName: String) : Destination()
    data class ActorPage(val actorId: Int, val actorName: String, val profilePath: String?) : Destination()
    data class NativeCollectionPage(val collectionId: Int, val collectionName: String) : Destination()
    data class CuratedCollectionPage(val collectionName: String) : Destination()
    data class UniversePage(val universeId: String) : Destination()
    data class RestrictedFolderPage(val folderId: String, val folderName: String, val lastPlayedVideoPath: String? = null) : Destination()
    data object GlassesGestureTutorial : Destination()
    data object NetworkHub : Destination()
    data class RemoteLibrary(val source: NetworkSource) : Destination()
    data object ShareLibrary : Destination()
    data object LibraryTools : Destination()
    data object MediaInfo : Destination()
    data object Wantlist : Destination()
    data object MyCollections : Destination()
    data class CustomCollectionPage(val collectionId: Long, val collectionName: String) : Destination()
}

private fun validLibraryVideoEntry(item: VideoWithMetadata): Boolean =
    runCatching { item.video.path.isNotBlank() }.getOrDefault(false)

private fun sanitizeLibraryVideos(items: List<VideoWithMetadata>): List<VideoWithMetadata> =
    items.filter(::validLibraryVideoEntry)

@Composable
fun CineVaultApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTelevision = remember(context) { TelevisionModeDetector.isRunningOnTelevision(context) }
    // Needed now that loadLibraryCache/saveLibraryCache/clearLibraryCache
    // are suspend (see PlaybackMemory.kt) — several call sites below are
    // plain callback lambdas (onClick, onSecretChanged), not coroutines
    // themselves.
    val scope = rememberCoroutineScope()

    // CONNECT UX: observe the application-scoped Nearby runtime at the app root.
    // This keeps the Network Library shortcut alive across normal navigation.
    val nearbyRuntime = remember(context) { CineVaultNearbyRuntime.get(context) }
    val nearbyConnectState by nearbyRuntime.connectState.collectAsState()
    val remoteConnection = nearbyConnectState.remoteConnection

    // The host gates first-run setup. The active Presentation draws it above the movie.
    val externalSession = com.sole.cinevault.glasses.LocalAppGlassesSession.current
    val generation = com.sole.cinevault.glasses.LocalWindowGeneration.current
    val isHostCopy = LocalCineVaultRenderDestination.current == CineVaultRenderDestination.HOST_DISPLAY
    var showGlassesFirstRunTutorial by remember {
        mutableStateOf(false)
    }
    // First-run Onboarding: only a brand-new install sees it. Decided once,
    // off the main thread, after the saved library has been looked at.
    var showOnboarding by remember { mutableStateOf(false) }
    var replayWelcome by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!isHostCopy) return@LaunchedEffect
        val show = withContext(Dispatchers.IO) {
            val done = isOnboardingDone(context)
            if (done) false else {
                val hasLibrary = loadLibraryCache(context)?.videos?.isNotEmpty() == true
                val hasName = loadDisplayName(context).isNotBlank()
                val should = shouldShowOnboarding(done, hasLibrary, hasName)
                // An existing user is marked done so this never reconsiders.
                if (!should) markOnboardingDone(context)
                should
            }
        }
        showOnboarding = show
    }

    // Settings -> "Show intro again".
    val introReplayStamp = com.sole.cinevault.glasses.GlassesReplay.introStamp


    LaunchedEffect(externalSession, externalSession?.active) {
        if (isHostCopy) {
            showGlassesFirstRunTutorial = externalSession?.active == true && !hasSeenGlassesFirstRunTutorial(context)
            externalSession?.intro = showGlassesFirstRunTutorial
        }
    }

    // D1-18: first real shared-state migration.
    // Keep CineVault's existing Destination/backStack navigation intact, but
    // move the tab identity + Search query to the canonical display session.
    // This lets tablet and external display observe the same lightweight app
    // state without attempting the risky full route migration in one slice.
    val sessionAppState = LocalCineVaultComposeAppState.current
    val sessionSnapshot by sessionAppState.snapshot.collectAsState()
    val sessionKeys = remember { CineVaultNavigationKeyFactory() }

    var backStack by remember {
        mutableStateOf<List<Destination>>(
            listOf(Destination.Tab(sessionSnapshot.selectedTab))
        )
    }
    val fallbackLibrary = remember { mutableStateOf<List<VideoWithMetadata>>(emptyList()) }
    var allLibraryVideos by (externalSession?.library ?: fallbackLibrary)
    // A Kids profile only ever sees what passes its rules. The full list stays untouched for saving.
    val ratingsVersion = com.sole.cinevault.profiles.RatingCache.version
    val libraryVideos = remember(allLibraryVideos, ratingsVersion, com.sole.cinevault.profiles.ParentalPolicy.isKids) {
        com.sole.cinevault.profiles.ParentalPolicy.filter(context, allLibraryVideos)
    }
    // Folder or NAS sync runs quietly once the library is known, when it is set up.
    LaunchedEffect(allLibraryVideos.isNotEmpty()) {
        if (isHostCopy && allLibraryVideos.isNotEmpty()) {
            kotlinx.coroutines.delay(5_000)
            com.sole.cinevault.sync.FolderSync.autoRun(context)
            com.sole.cinevault.sync.WifiSync.autoRun(context)
        }
    }
    LaunchedEffect(allLibraryVideos.size) {
        if (allLibraryVideos.isNotEmpty() && com.sole.cinevault.profiles.ProfileStore.hasKidsProfile(context)) {
            withContext(Dispatchers.IO) { com.sole.cinevault.profiles.RatingCache.fetchMissing(context, allLibraryVideos) }
        }
    }

    val current = backStack.last()
    val remoteLibraryStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val activeRemoteLibraryKeys = backStack.filterIsInstance<Destination.RemoteLibrary>().map { it.source.id }.toSet()
    var previousRemoteLibraryKeys by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(activeRemoteLibraryKeys) {
        (previousRemoteLibraryKeys - activeRemoteLibraryKeys).forEach { remoteLibraryStateHolder.removeState(it) }
        previousRemoteLibraryKeys = activeRemoteLibraryKeys
    }
    val activeTabIndex = (backStack.firstOrNull() as? Destination.Tab)?.index ?: 0

    // Keep the composable owning playback at a stable call site, independent
    // of browse navigation while the tablet is used beside a projected film.
    var movie by remember { mutableStateOf<Destination.Player?>(null) }
    var useTablet by remember(externalSession?.display?.displayId, externalSession?.active) {
        mutableStateOf(false)
    }
    var consumedIntro by remember { mutableStateOf(0L) }
    LaunchedEffect(introReplayStamp, externalSession?.active) {
        if (isHostCopy && introReplayStamp != consumedIntro) {
            consumedIntro = introReplayStamp
            showGlassesFirstRunTutorial = true
            useTablet = false
        }
    }
    var receiverActive by remember { mutableStateOf(false) }
    var browsingWhileCasting by remember { mutableStateOf(false) }
    fun leaveTransport() {
        if (receiverActive) browsingWhileCasting = true else movie = null
    }
    val tablet = com.sole.cinevault.glasses.TabletNavigation(movie != null, externalSession?.active == true, useTablet)
    val visibleRoute = movie?.takeIf { tablet.showPlayerRoute && !browsingWhileCasting } ?: current

    // A Presentation may disappear at any time. Only the host owns a player route.
    fun push(dest: Destination) {
        // Areas a Kids profile can never open.
        if (com.sole.cinevault.profiles.ParentalPolicy.isKids &&
            (dest is Destination.NetworkHub || dest is Destination.RemoteLibrary ||
                dest is Destination.ShareLibrary || dest is Destination.LibraryTools ||
                dest is Destination.MediaInfo)
        ) return
        if (dest is Destination.Player) {
            if (isHostCopy) {
                if (receiverActive) {
                    browsingWhileCasting = false
                    useTablet = false
                    PlayerConnectUi.visible = true
                    return
                }
                movie = dest
                useTablet = false
            } else {
                GlassesFilmOwner.submit(generation, dest.video, dest.mediaType, dest.episodeList)
            }
        } else {
            backStack = backStack + dest
        }
    }
    fun pop() { if (backStack.size > 1) backStack = backStack.dropLast(1) }
    // Slice B: a collection that belongs to a franchise "universe" (Jurassic Park + Jurassic
    // World, The Hobbit + The Lord of the Rings, ...) opens the merged page. Universes only
    // exist on the new collection page, so the Settings switch governs them too.
    UniverseCatalog.groupingEnabled = loadCollectionPageV2Enabled(context)
    fun openNativeCollection(id: Int, name: String) {
        val universe = UniverseCatalog.forCollectionName(name)
        if (universe != null) push(Destination.UniversePage(universe.id))
        else push(Destination.NativeCollectionPage(id, name))
    }
    fun switchTab(index: Int) {
        sessionAppState.onTabSelected(index)
        backStack = listOf(Destination.Tab(index))
    }
    fun replaceTop(dest: Destination) {
        when {
            dest is Destination.Player -> push(dest)
            visibleRoute is Destination.Player -> {
                // Voice "open" replaces the visible player, preserving the browse stack.
                if (tablet.connected) useTablet = true else leaveTransport()
                push(dest)
            }
            else -> backStack = backStack.dropLast(1) + dest
        }
    }

    // Consume only a fresh request from the currently attached presentation.
    val pendingFilm = GlassesFilmOwner.request
    LaunchedEffect(pendingFilm) {
        if (isHostCopy && pendingFilm != null) {
            GlassesFilmOwner.take(pendingFilm)?.let {
                val next = Destination.Player(it.video, it.mediaType, it.episodeList)
                if (visibleRoute is Destination.Player) replaceTop(next) else push(next)
            }
        }
    }

    // A tab change coming from the other render surface must move this
    // composition to the same top-level tab. Do not touch deeper destinations
    // unless the shared tab identity actually changed.
    LaunchedEffect(sessionSnapshot.selectedTab) {
        if (visibleRoute !is Destination.Player && activeTabIndex != sessionSnapshot.selectedTab) {
            backStack = listOf(Destination.Tab(sessionSnapshot.selectedTab))
        }
    }

    // D1-19: project the canonical CineVault routes into the shared session.
    // This is intentionally ONE-WAY for Detail/TV/Player in this slice:
    // the existing backStack remains the source of truth while the display
    // session learns what CineVault is showing. We do not reconstruct model
    // objects from keys or create a second navigation stack for glasses.
    val firstRoutePublish = remember { booleanArrayOf(true) }
    val routeChurn = remember { com.sole.cinevault.glasses.RouteChurnMeter() }
    LaunchedEffect(visibleRoute) {
        val localRoute = when (val top = visibleRoute) {
            is Destination.Tab -> com.sole.cinevault.glasses.BrowseRoute.Tab(top.index)
            is Destination.Detail -> com.sole.cinevault.glasses.BrowseRoute.Detail(top.item.video.path)
            is Destination.TvShow -> com.sole.cinevault.glasses.BrowseRoute.TvGroup(top.group.showName)
            else -> null
        }
        val now = sessionAppState.snapshot.value
        val sessionRoute = com.sole.cinevault.glasses.browseRouteFromSession(
            now.selectedTab, now.selectedVideoKey, now.selectedDetailKey, now.selectedTvGroupKey)
        val origin = if (isHostCopy) "tablet" else "glasses"
        val first = firstRoutePublish[0]
        firstRoutePublish[0] = false
        routeChurn.record(android.os.SystemClock.elapsedRealtime())?.let {
            com.sole.cinevault.glasses.GlassesTrace.event("browse route churn origin=$origin changes=$it inMs=3000")
        }
        if (com.sole.cinevault.glasses.shouldAdoptSessionRoute(isHostCopy, first, localRoute, sessionRoute)) {
            com.sole.cinevault.glasses.GlassesTrace.event(
                "browse route adopt origin=$origin local=${com.sole.cinevault.glasses.routeLabel(localRoute)} " +
                    "session=${com.sole.cinevault.glasses.routeLabel(sessionRoute)}")
            return@LaunchedEffect
        }
        if (localRoute != null && localRoute != sessionRoute) {
            com.sole.cinevault.glasses.GlassesTrace.event(
                "browse route publish origin=$origin route=${com.sole.cinevault.glasses.routeLabel(localRoute)} first=$first")
        }
        when (val destination = visibleRoute) {
            is Destination.Detail ->
                sessionAppState.onDetailSelected(
                    sessionKeys.detail(destination.item.video.path)
                )

            is Destination.TvShow ->
                sessionAppState.onTvGroupSelected(
                    sessionKeys.tvGroup(destination.group.showName)
                )

            is Destination.Player ->
                sessionAppState.onVideoSelected(
                    sessionKeys.video(destination.video.path)
                )

            // Back on a tab: clear the stale detail/TV key so the other screen follows.
            is Destination.Tab -> sessionAppState.onTabSelected(destination.index)

            // Deep metadata/library pages stay owned by CineVault's real
            // backStack. D1 does not invent parallel route models for them.
            else -> Unit
        }
    }

    // Phase 1 mirroring: when the other screen (phone <-> glasses) opens a film page, a TV
    // show page, or goes back to a tab, follow it. Playing a film is NOT mirrored: one
    // player owns playback.
    LaunchedEffect(
        sessionSnapshot.selectedTab,
        sessionSnapshot.selectedDetailKey,
        sessionSnapshot.selectedTvGroupKey,
        sessionSnapshot.selectedVideoKey,
        libraryVideos.size,
    ) {
        if (visibleRoute is Destination.Player) return@LaunchedEffect
        val target = browseRouteFromSession(
            selectedTab = sessionSnapshot.selectedTab,
            videoKey = sessionSnapshot.selectedVideoKey,
            detailKey = sessionSnapshot.selectedDetailKey,
            tvGroupKey = sessionSnapshot.selectedTvGroupKey,
        )
        val local = when (val top = visibleRoute) {
            is Destination.Tab -> BrowseRoute.Tab(top.index)
            is Destination.Detail -> BrowseRoute.Detail(top.item.video.path)
            is Destination.TvShow -> BrowseRoute.TvGroup(top.group.showName)
            else -> null
        }
        if (!shouldFollowMirror(local, target)) return@LaunchedEffect
        com.sole.cinevault.glasses.GlassesTrace.event(
            "browse route follow origin=${if (isHostCopy) "tablet" else "glasses"} " +
                "from=${com.sole.cinevault.glasses.routeLabel(local)} to=${com.sole.cinevault.glasses.routeLabel(target)}")
        when (target) {
            is BrowseRoute.Detail -> libraryVideos.firstOrNull { it.video.path == target.videoPath }
                ?.let { backStack = backStack.filterIsInstance<Destination.Tab>().take(1) + Destination.Detail(it) }
            is BrowseRoute.TvGroup -> groupTvShows(libraryVideos).firstOrNull { it.showName == target.showName }
                ?.let { backStack = backStack.filterIsInstance<Destination.Tab>().take(1) + Destination.TvShow(it) }
            is BrowseRoute.Tab -> backStack = listOf(Destination.Tab(target.index))
            null -> Unit
        }
    }

    // "Open with CineVault" / "Share to CineVault" — reacts whenever
    // MainActivity writes a new Uri into IncomingIntentHolder (onCreate or
    // onNewIntent). Jumps straight into the player, same as the existing
    // Stream URL flow in Settings, rather than requiring the video to
    // already be scanned into the library.
    LaunchedEffect(IncomingIntentHolder.pendingUri) {
        val uri = IncomingIntentHolder.pendingUri ?: return@LaunchedEffect
        IncomingIntentHolder.pendingUri = null
        // A file opened from another app bypasses the library, so Kids profiles cannot use it.
        if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return@LaunchedEffect
        val isNetworkStream = uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)
        val displayName = resolveOpenedVideoDisplayName(context, uri)
        val video = VideoFile(path = uri.toString(), name = displayName)
        push(Destination.Player(video, if (isNetworkStream) "stream" else "local", emptyList()))
    }

    suspend fun reloadAfterSecretChange() {
        val cached = loadLibraryCache(context)
        if (cached != null) allLibraryVideos = sanitizeLibraryVideos(cached.videos)
    }

    // FIX: loadLibraryCache() was previously called directly inside this
    // LaunchedEffect, which runs on the main-safe dispatcher by default —
    // meaning a synchronous SharedPreferences/file read of a large cached
    // library (hundreds of videos with full metadata) could cause a brief
    // main-thread hitch right at cold start, exactly the kind of startup
    // jank a cache-first strategy is supposed to avoid. Wrapped in
    // Dispatchers.IO so the read itself happens off the main thread; only
    // the resulting state assignment (libraryVideos = ...) touches Compose,
    // which is safe since withContext resumes back on the calling context.
    LaunchedEffect(externalSession?.library) {
        if (!isHostCopy) return@LaunchedEffect
        val cached = withContext(Dispatchers.IO) { loadLibraryCache(context) }
        if (cached != null && cached.videos.isNotEmpty()) {
            allLibraryVideos = sanitizeLibraryVideos(cached.videos)
        }
    }

    // Home-visible subset — excludes BOTH Secret-folder content and
    // restricted-folder content. This is also the actual fix for a
    // pre-existing leak: HomeScreen previously received the raw, unfiltered
    // libraryVideos directly. The hidden/secret filtering only ever existed
    // INSIDE LocalVideoLibraryScreen for its own local display and was never
    // propagated back up — so Secret-folder items could already have been
    // showing up in Home's Continue Watching / Featured rows this whole
    // time. Computed fresh (not remembered) on every recomposition — cheap
    // enough for a personal media library, and avoids any staleness risk
    // from a memoization key that doesn't actually track secret-folder
    // changes made via SharedPreferences.
    val secretVideoPaths = loadSecretVideoPaths(context)
    val secretFolderPaths = loadSecretFolderPaths(context)
    val isHiddenFromPlaylist: (VideoWithMetadata) -> Boolean = { item ->
        isSecretItem(item, secretVideoPaths, secretFolderPaths) || isRestrictedFolderItem(item)
    }
    val homeVisibleVideos = libraryVideos.filter { item ->
        runCatching { item.video.path }.getOrNull() ?: return@filter false
        !isSecretItem(item, secretVideoPaths, secretFolderPaths) &&
            !isRestrictedFolderItem(item)
    }

    // B12-03: starting a chosen version. A native 3D version on glasses still in their own 2D
    // mode shows the optional preparation panel first.
    var prepare3d by remember { mutableStateOf<VideoWithMetadata?>(null) }
    fun startFilm(item: VideoWithMetadata) {
        push(Destination.Player(item.video, item.type, buildPlaybackPlaylist(item, libraryVideos, isHiddenFromPlaylist)))
    }
    fun playVersion(item: VideoWithMetadata, native3d: Boolean) {
        val guide = needs3dSwitchGuide(native3d, externalSession?.active == true,
            com.sole.cinevault.glasses.display.GlassesDisplay3d.active)
        if (guide) prepare3d = item else startFilm(item)
    }
    prepare3d?.let { film ->
        Prepare3dDialog(
            onPlay = { prepare3d = null; startFilm(film) },
            onCancel = { prepare3d = null }
        )
    }

    // Home / Library buttons on the home-screen widget.
    LaunchedEffect(com.sole.cinevault.widget.WidgetPlayRequest.pendingTab) {
        val tab = com.sole.cinevault.widget.WidgetPlayRequest.pendingTab ?: return@LaunchedEffect
        com.sole.cinevault.widget.WidgetPlayRequest.pendingTab = null
        switchTab(tab)
    }

    // A film tapped on the home-screen widget: open it in the player once the library is loaded.
    // Looked up in the home-visible list, so a private film can never be opened this way.
    LaunchedEffect(com.sole.cinevault.widget.WidgetPlayRequest.pendingPath, homeVisibleVideos.size) {
        val path = com.sole.cinevault.widget.WidgetPlayRequest.pendingPath ?: return@LaunchedEffect
        if (homeVisibleVideos.isEmpty()) return@LaunchedEffect
        com.sole.cinevault.widget.WidgetPlayRequest.pendingPath = null
        val item = homeVisibleVideos.firstOrNull { it.video.path == path } ?: return@LaunchedEffect
        push(Destination.Player(item.video, item.type, buildPlaybackPlaylist(item, libraryVideos, isHiddenFromPlaylist)))
    }

    // FIX: previously, swiping back at the root of ANY tab (Library, Search,
    // Settings) exited the app immediately. Now: pop any pushed screen first
    // (unchanged), then if sitting at a tab's root and it's not Home, fall
    // back to Home instead of exiting — only Home's own root actually exits.
    BackHandler(enabled = movie != null || backStack.size > 1 || activeTabIndex != 0) {
        when {
            visibleRoute is Destination.Player -> leaveTransport()
            backStack.size > 1 -> pop()
            activeTabIndex != 0 -> switchTab(0)
            else -> { browsingWhileCasting = false; useTablet = false }
        }
    }

    // FIX: Only the player screen should be immersive (nav bar hidden).
    // Every other screen (Home/Library/Search/Settings) must show normal system bars.
    val activity = context.findCineActivity()
    val isPlayerActive = visibleRoute is Destination.Player

    // B11-03: Back on Home's root normally goes to Android, which since Android 12 only sends the
    // app to the background (no finish), so the b10 exit reminder never ran. While the glasses
    // are in their own 3D mode, ask first; Exit anyway really finishes the activity, releasing
    // CineVault's presentation and player. Minimize, lock and app switching are untouched.
    val atExitRoot = movie == null && backStack.size <= 1 && activeTabIndex == 0
    val glassesIn3d = com.sole.cinevault.glasses.display.GlassesDisplay3d.wideDetected
    var exitPrompt by remember { mutableStateOf(false) }
    BackHandler(enabled = isHostCopy && atExitRoot && glassesIn3d && !exitPrompt) {
        com.sole.cinevault.glasses.GlassesTrace.event("exit prompt shown glassesIn3d=true")
        exitPrompt = true
    }
    LaunchedEffect(exitPrompt, glassesIn3d) {
        if (exitPrompt && !glassesIn3d) {
            // Glasses back in 2D while asking: nothing to warn about any more.
            com.sole.cinevault.glasses.GlassesTrace.event("exit prompt resolved glasses now 2D")
            exitPrompt = false
        }
    }
    if (exitPrompt && isHostCopy) {
        androidx.compose.ui.window.Dialog(onDismissRequest = {
            com.sole.cinevault.glasses.GlassesTrace.event("exit prompt cancel")
            exitPrompt = false
        }) {
            CineExperiencePanel(
                icon = androidx.compose.material.icons.Icons.Rounded.ViewInAr,
                accent = com.sole.cinevault.ui.theme.GelGold,
                title = "Your glasses are in 3D mode",
                body = "CineVault can't switch them for you. After CineVault closes, Android may show the tablet on the glasses in 3D.",
                steps = listOf("Use the glasses' own control to switch to 2D", "Then close CineVault"),
                actions = listOf(
                    ExperienceAction("Cancel") {
                        com.sole.cinevault.glasses.GlassesTrace.event("exit prompt cancel")
                        exitPrompt = false
                    },
                    ExperienceAction("Exit anyway", primary = true) {
                        com.sole.cinevault.glasses.GlassesTrace.event("exit prompt exit anyway")
                        exitPrompt = false
                        activity?.finish()
                    },
                ),
            )
        }
    }


    LaunchedEffect(isPlayerActive) {
        // The glasses copy shares the tablet's activity; its film must not hide the tablet's bars.
        if (!isHostCopy) return@LaunchedEffect
        if (isPlayerActive) {
            (activity as? MainActivity)?.requestNotificationPermissionOnce()
            activity?.enterImmersiveModeForPlayer()
        } else {
            activity?.exitImmersiveModeForPlayer()
        }
    }

    // Wide or landscape windows get a side rail instead of the bottom dock.
    val windowConfig = com.sole.cinevault.ui.responsive.rememberCineWindowSizeInfo()
    val useSideRail = usesSideRail(windowConfig.widthDp.value.toInt(), windowConfig.heightDp.value.toInt())

    Scaffold(
        containerColor = Color(0xFF080808),
        bottomBar = {
            if (!isPlayerActive && !useSideRail) {
                CineBottomBar(activeTabIndex) { tab -> switchTab(tab) }
            }
        }
    ) { padding ->

      Row(modifier = Modifier.fillMaxSize().padding(padding)) {
        if (!isPlayerActive && useSideRail) {
            CineSideRail(activeTabIndex) { tab -> switchTab(tab) }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            movie?.let { playing ->
                VideoPlayerScreen(
                    video = playing.video,
                    episodeList = playing.episodeList,
                    mediaType = playing.mediaType,
                    onBack = { leaveTransport() },
                    onReceiverChanged = { active ->
                        receiverActive = active
                        if (!active) browsingWhileCasting = false
                    },
                    onPlayNext = { nextVideo ->
                        movie = Destination.Player(nextVideo.video, nextVideo.type, playing.episodeList)
                    },
                )
            }
            when (val dest = visibleRoute) {
                is Destination.Player -> Unit
                is Destination.TvShow -> {
                    TvShowDetailScreen(
                        group = dest.group,
                        onBack = { pop() },
                        onEpisodeClick = { episode ->
                            push(Destination.Player(episode.video, episode.type, dest.group.episodes))
                        },
                        onSecretChanged = { scope.launch { reloadAfterSecretChange() } }
                    )
                }

                is Destination.Detail -> {
                    DetailScreen(
                        item = dest.item,
                        onBack = { pop() },
                        origin = dest.origin,
                        onPlay = { chosen ->
                            val native3d = filmVersions(context, chosen, listOf(chosen)).first().native3d
                            playVersion(chosen, native3d)
                        },
                        onGenreClick = { genreName -> push(Destination.GenrePage(genreName)) },
                        onDirectorClick = { directorName -> push(Destination.DirectorPage(directorName)) },
                        onActorClick = { actorId, actorName, profilePath -> push(Destination.ActorPage(actorId, actorName, profilePath)) },
                        onNativeCollectionClick = { id, name -> openNativeCollection(id, name) },
                        onCuratedCollectionClick = { name -> push(Destination.CuratedCollectionPage(name)) },
                        libraryVideos = homeVisibleVideos,
                        onOpenFilm = { film -> push(Destination.Detail(film)) },
                        onUniverseClick = { id -> push(Destination.UniversePage(id)) },
                        onSearchLibrary = { query ->
                            LibrarySearchRequest.pending = query
                            switchTab(1)
                        },
                        onMetadataUpdated = { updated ->
                            // Refresh what's on screen right now, no back-out needed
                            replaceTop(dest.copy(item = updated))
                            // Patch the in-memory library so Library/Home/Search
                            // rows also show the corrected title/poster immediately,
                            // not just after the next full rescan.
                            allLibraryVideos = allLibraryVideos.mapNotNull { v ->
                                val path = runCatching { v.video.path }.getOrNull()
                                    ?: return@mapNotNull null
                                if (path == updated.video.path) updated else v
                            }
                        }
                    )
                }

                is Destination.GenrePage -> {
                    val items = libraryVideos.filter { v -> v.genres.any { it.equals(dest.genreName, ignoreCase = true) } }
                    GenreScreen(
                        genreName = dest.genreName,
                        videos = libraryVideos,
                        onBack = { pop() },
                        onItemClick = { item -> push(Destination.Detail(item)) },
                        onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) }
                    )
                }

                is Destination.DirectorPage -> {
                    val items = libraryVideos.filter { it.director?.equals(dest.directorName, ignoreCase = true) == true }
                    DirectorScreen(
                        directorName = dest.directorName,
                        videos = libraryVideos,
                        onBack = { pop() },
                        onItemClick = { item -> push(Destination.Detail(item)) },
                        onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) }
                    )
                }

                is Destination.ActorPage -> {
                    val items = libraryVideos.filter { v -> v.cast.orEmpty().any { it.id == dest.actorId || ((it.name as String?)?.equals(dest.actorName, ignoreCase = true) == true) } }
                    ActorScreen(
                        actorId = dest.actorId,
                        actorName = dest.actorName,
                        profilePath = dest.profilePath,
                        videos = libraryVideos,
                        onBack = { pop() },
                        onItemClick = { item -> push(Destination.Detail(item)) },
                        onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) }
                    )
                }

                is Destination.NativeCollectionPage -> {
                    if (loadCollectionPageV2Enabled(context)) {
                        // Collections V2: owned films in release order + the films you
                        // don't own yet. homeVisibleVideos already excludes Secret and
                        // restricted-folder content, so hidden films never count as owned.
                        val owned = homeVisibleVideos.filter { it.collectionId == dest.collectionId }
                        CollectionPageV2(
                            source = CollectionSource.Tmdb(dest.collectionId),
                            title = dest.collectionName,
                            ownedItems = owned,
                            onBack = { pop() },
                            onItemClick = { item -> push(Destination.Detail(item)) },
                            onPlay = { item, ordered -> push(Destination.Player(item.video, item.type, ordered)) },
                            onSearchLibrary = { query ->
                                LibrarySearchRequest.pending = query
                                switchTab(1)
                            },
                            isTelevision = isTelevision
                        )
                    } else {
                        val items = libraryVideos.filter { it.collectionId == dest.collectionId }
                        CollectionScreen(
                            title = dest.collectionName,
                            items = items,
                            onBack = { pop() },
                            onItemClick = { item -> push(Destination.Detail(item)) },
                            onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) }
                        )
                    }
                }

                is Destination.UniversePage -> {
                    val universe = UniverseCatalog.byId(dest.universeId)
                    if (universe == null) {
                        LaunchedEffect(dest) { pop() }
                    } else {
                        // Owned films from every member collection. homeVisibleVideos already
                        // excludes Secret and restricted-folder content.
                        val owned = homeVisibleVideos.filter { universe.ownsCollectionName(it.collectionName) }
                        // Ids we already know from the user's own films save TMDB name lookups.
                        val knownIds = owned.mapNotNull { v ->
                            val cid = v.collectionId
                            val cname = v.collectionName
                            if (cid != null && cname != null) UniverseCatalog.key(cname) to cid else null
                        }.toMap()
                        CollectionPageV2(
                            source = CollectionSource.UniverseSource(universe, knownIds),
                            title = universe.name,
                            ownedItems = owned,
                            onBack = { pop() },
                            onItemClick = { item -> push(Destination.Detail(item)) },
                            onPlay = { item, ordered -> push(Destination.Player(item.video, item.type, ordered)) },
                            onSearchLibrary = { query ->
                                LibrarySearchRequest.pending = query
                                switchTab(1)
                            },
                            isTelevision = isTelevision
                        )
                    }
                }

                is Destination.CuratedCollectionPage -> {
                    if (loadCollectionPageV2Enabled(context)) {
                        // Curated groups (e.g. the MCU keyword group) have no TMDB list, so the
                        // new page shows the user's own films, release-dated, with Next up and
                        // Marathon. Unlike the classic page it never includes hidden videos.
                        val owned = homeVisibleVideos.filter { it.curatedCollections.contains(dest.collectionName) }
                        CollectionPageV2(
                            source = CollectionSource.OwnedOnly,
                            title = dest.collectionName,
                            ownedItems = owned,
                            onBack = { pop() },
                            onItemClick = { item -> push(Destination.Detail(item)) },
                            onPlay = { item, ordered -> push(Destination.Player(item.video, item.type, ordered)) },
                            onSearchLibrary = { query ->
                                LibrarySearchRequest.pending = query
                                switchTab(1)
                            },
                            isTelevision = isTelevision
                        )
                    } else {
                        val items = libraryVideos.filter { it.curatedCollections.contains(dest.collectionName) }
                        CollectionScreen(
                            title = dest.collectionName,
                            items = items,
                            onBack = { pop() },
                            onItemClick = { item -> push(Destination.Detail(item)) },
                            onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) }
                        )
                    }
                }

                is Destination.RestrictedFolderPage -> {
                    val items = libraryVideos.filter { folderIdFromRestrictedMarker(it.video.folderPath) == dest.folderId }
                    CollectionScreen(
                        title = dest.folderName,
                        items = items,
                        onBack = { pop() },
                        onItemClick = { item -> push(Destination.Detail(item)) },
                        onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) },
                        initialScrollTargetVideoPath = dest.lastPlayedVideoPath
                    )
                }

                Destination.GlassesGestureTutorial -> {
                    GlassesGestureTutorialScreen(onBack = { pop() })
                }

                Destination.ShareLibrary -> {
                    ShareLibraryScreen(
                        onBack = { pop() },
                        hostDeviceId = "cinevault-local",
                        hostDeviceName = "CineVault"
                    )
                }

                Destination.LibraryTools -> {
                    LibraryToolsScreen(
                        videos = libraryVideos,
                        onVideosUpdated = { allLibraryVideos = sanitizeLibraryVideos(it) },
                        onBack = { pop() },
                        onOpenWantlist = { push(Destination.Wantlist) },
                        onOpenMyCollections = { push(Destination.MyCollections) },
                        onOpenMediaInfo = { push(Destination.MediaInfo) },
                    )
                }

                // Home-visible list: Secret and restricted files never enter the scan or an export.
                Destination.MediaInfo -> com.sole.cinevault.mediainfo.MediaInfoStudioScreen(homeVisibleVideos, onBack = { pop() })

                Destination.Wantlist -> {
                    WantlistScreen(
                        videos = homeVisibleVideos,
                        onBack = { pop() },
                        onOpenCollection = { collectionId ->
                            val name = libraryVideos.firstOrNull { it.collectionId == collectionId }?.collectionName ?: "Collection"
                            openNativeCollection(collectionId, name)
                        },
                    )
                }

                Destination.MyCollections -> {
                    CustomCollectionsScreen(
                        videos = homeVisibleVideos,
                        onBack = { pop() },
                        onOpen = { id, name -> push(Destination.CustomCollectionPage(id, name)) },
                    )
                }

                is Destination.CustomCollectionPage -> {
                    val allCollections by remember { CustomCollections.collections(context) }.collectAsState(initial = emptyList())
                    val allMembers by remember { CustomCollections.members(context) }.collectAsState(initial = emptyMap())
                    val entity = allCollections.firstOrNull { it.id == dest.collectionId }
                    val items = if (entity == null) emptyList()
                    else CustomCollections.resolve(entity, allMembers[entity.id].orEmpty(), homeVisibleVideos)
                    CollectionScreen(
                        title = entity?.name ?: dest.collectionName,
                        items = items,
                        onBack = { pop() },
                        onItemClick = { item -> push(Destination.Detail(item)) },
                        onPlayClick = { item -> push(Destination.Player(item.video, item.type, items)) }
                    )
                }

                Destination.NetworkHub -> {
                    NetworkHubIntegratedScreen(
                        onBack = { pop() },
                        onShareLibrary = { push(Destination.ShareLibrary) },
                        onOpenSource = { source ->
                            push(Destination.RemoteLibrary(source))
                        },
                    )
                }

                is Destination.RemoteLibrary -> {
                    remoteLibraryStateHolder.SaveableStateProvider(dest.source.id) {
                    NetworkRemoteLibraryDestination(
                        source = dest.source,
                        onBack = { pop() },
                        onPlayVideo = { video ->
                            push(
                                Destination.Player(
                                    video = video,
                                    // Remote-library entries expose playable network URIs.
                                    // Mark HTTP(S) items as stream media so the player does not
                                    // run the local File.exists() guard before Media3 can open them.
                                    mediaType = if (
                                        video.path.startsWith("http://", ignoreCase = true) ||
                                        video.path.startsWith("https://", ignoreCase = true)
                                    ) "stream" else "movie",
                                    episodeList = emptyList(),
                                )
                            )
                        },
                    )
                    }
                }

                is Destination.Tab -> {
                    when (dest.index) {
                        3 -> if (com.sole.cinevault.profiles.ParentalPolicy.isKids) {
                            com.sole.cinevault.profiles.KidsLockedScreen()
                        } else SettingsScreen(
                            onFolderGranted = { folder ->
                                scope.launch {
                                    val incoming = scanRestrictedFolder(context, folder)
                                    if (com.sole.cinevault.profiles.ParentalPolicy.isKids ||
                                        loadRestrictedFolders(context).none { it.id == folder.id }) return@launch
                                    val existing = allLibraryVideos.associateBy { it.video.path }
                                    val updates = incoming.distinctBy { it.video.path }.map { row ->
                                        existing[row.video.path]?.copy(video = row.video) ?: row
                                    }
                                    val paths = updates.mapTo(hashSetOf()) { it.video.path }
                                    allLibraryVideos = allLibraryVideos.filterNot { it.video.path in paths } + updates
                                    val message = try {
                                        if (updates.isNotEmpty()) withContext(Dispatchers.IO) {
                                            val gson = com.google.gson.Gson()
                                            LibraryCacheDatabase.getInstance(context.applicationContext)
                                                .libraryCacheDao().appendFolder(updates.map {
                                                    LibraryCacheVideoEntity(it.video.path, gson.toJson(it))
                                                })
                                        }
                                        if (updates.isEmpty()) "No readable videos found. Check folder access."
                                        else "Folder scanned · ${updates.size} videos"
                                    } catch (_: android.database.sqlite.SQLiteException) {
                                        "Folder added. Rescan Library when storage is available."
                                    }
                                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                                }
                            },
                            onOpenScanSources = { switchTab(1) },
                            onOpenNetworkHub = { push(Destination.NetworkHub) },
                            onOpenGlassesGestureTutorial = { push(Destination.GlassesGestureTutorial) },
                            onOpenLibraryTools = { push(Destination.LibraryTools) },
                            onReplayWelcome = { replayWelcome = true },
                            // FIX: previously just switched to the Library tab and
                            // discarded the typed URL entirely — Play did nothing.
                            // Now it actually pushes a Player destination for it.
                            onOpenStreamUrl = { url ->
                                val streamName = url.substringAfterLast("/").substringBefore("?").ifBlank { "Stream" }
                                push(Destination.Player(VideoFile(path = url, name = streamName), "stream", emptyList()))
                            }
                        )

                        2 -> SearchScreen(
                            videos = libraryVideos,
                            query = sessionSnapshot.searchQuery,
                            onQueryChange = sessionAppState::onSearchQueryChanged,
                            onVideoClick = { item -> push(Destination.Detail(item)) }
                        )

                        1 -> LocalVideoLibraryScreen(
                            videos = libraryVideos,
                            onVideosLoaded = { loadedVideos ->
                                allLibraryVideos = sanitizeLibraryVideos(loadedVideos)
                                // FIX: saveLibraryCache is now suspend
                                // (see PlaybackMemory.kt) — onVideosLoaded
                                // itself is a plain non-suspend callback
                                // type, invoked from both coroutine and
                                // non-coroutine contexts depending on the
                                // caller, so this specific call needs its
                                // own launch rather than relying on
                                // whatever context invoked the lambda.
                                scope.launch { saveLibraryCache(context = context, videos = sanitizeLibraryVideos(loadedVideos)) }
                            },
                            onItemClick = { item -> push(Destination.Detail(item, FilmOrigin.EXACT_FILE)) },
                            onPlayClick = { item -> push(Destination.Player(item.video, item.type, buildPlaybackPlaylist(item, libraryVideos, isHiddenFromPlaylist))) },
                            onFilmClick = { item, origin -> push(Destination.Detail(item, origin)) },
                            onFilmPlay = { item, origin ->
                                val start = startVersion(context, item, filmVersions(context, item, homeVisibleVideos), origin,
                                    hardware3d = externalSession?.active == true && com.sole.cinevault.glasses.display.GlassesDisplay3d.active)
                                playVersion(start.item, start.native3d)
                            },
                            onTvGroupClick = { group -> push(Destination.TvShow(group)) },
                            onSecretChanged = { scope.launch { reloadAfterSecretChange() } },
                            onGenreClick = { genreName -> push(Destination.GenrePage(genreName)) },
                            onNativeCollectionClick = { id, name -> openNativeCollection(id, name) },
                            onCuratedCollectionClick = { name -> push(Destination.CuratedCollectionPage(name)) },
                            onRestrictedFolderClick = { folder -> push(Destination.RestrictedFolderPage(folder.id, folder.displayName, folder.lastPlayedVideoPath)) }
                        )

                        else -> if (isTelevision) {
                            val continueWatching = loadWatchHistoryItems(context, homeVisibleVideos)
                            val movies = homeVisibleVideos.filter { it.type == "movie" }
                            val tvGroups = groupTvShows(homeVisibleVideos)

                            TvHomeScreen(
                                shelves = listOfNotNull(
                                    if (continueWatching.isNotEmpty()) {
                                        TvShelf(
                                            title = "Continue Watching",
                                            items = continueWatching.take(20).map { item ->
                                                TvShelfItem(
                                                    id = "continue:${item.video.path}",
                                                    title = item.title,
                                                    posterUrl = item.posterUrl,
                                                    onClick = {
                                                        push(
                                                            Destination.Player(
                                                                item.video,
                                                                item.type,
                                                                homeVisibleVideos,
                                                            )
                                                        )
                                                    },
                                                )
                                            },
                                        )
                                    } else null,
                                    if (movies.isNotEmpty()) {
                                        TvShelf(
                                            title = "Movies",
                                            items = movies.map { item ->
                                                TvShelfItem(
                                                    id = "movie:${item.video.path}",
                                                    title = item.title,
                                                    posterUrl = item.posterUrl,
                                                    onClick = { push(Destination.Detail(item)) },
                                                )
                                            },
                                        )
                                    } else null,
                                    if (tvGroups.isNotEmpty()) {
                                        TvShelf(
                                            title = "TV Shows",
                                            items = tvGroups.map { group ->
                                                TvShelfItem(
                                                    id = "tvgroup:${group.showName}",
                                                    title = group.showName,
                                                    posterUrl = group.posterUrl,
                                                    onClick = { push(Destination.TvShow(group)) },
                                                )
                                            },
                                        )
                                    } else null,
                                ),
                                backdropUrl = (
                                    continueWatching.firstOrNull()
                                        ?: homeVisibleVideos.firstOrNull()
                                    )?.backdropUrl,
                                onScanRequest = { switchTab(1) },
                                onOpenNetwork = { push(Destination.NetworkHub) },
                            )
                        } else {
                            HomeScreen(
                                videos = homeVisibleVideos,
                                onScanRequest = { switchTab(1) },
                                onItemClick = { item -> push(Destination.Detail(item)) },
                                onPlayClick = { item ->
                                    push(Destination.Player(item.video, item.type, buildPlaybackPlaylist(item, libraryVideos, isHiddenFromPlaylist)))
                                },
                                onVideosLoaded = { loadedVideos ->
                                    allLibraryVideos = sanitizeLibraryVideos(loadedVideos)
                                    scope.launch {
                                        saveLibraryCache(
                                            context = context,
                                            videos = sanitizeLibraryVideos(loadedVideos),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            NetworkLibraryRootOverlay(
                connection = remoteConnection,
                isPlayerActive = isPlayerActive,
                isRemoteLibraryActive = visibleRoute is Destination.RemoteLibrary,
                onOpenLibrary = { connection ->
                    val source = CineVaultDirectNetworkSource(
                        displayName = connection.device.displayName,
                        endpoint = connection.endpoint,
                        session = connection.session,
                    )
                    push(Destination.RemoteLibrary(source))
                },
            )

            // Voice (beta): tap-to-talk microphone on Home and Library.
            val talkFilms = remember(homeVisibleVideos) {
                homeVisibleVideos
                    .filter { it.type != "tv" && it.title.isNotBlank() }
                    .groupBy { it.title.trim().lowercase() }
                    .map { (_, copies) -> copies.maxByOrNull { qualityRank(it.video.name) }!! }
                    .map { TitleCandidate(it.video.path, it.title.trim()) }
            }
            VoiceTalkHost(
                films = talkFilms,
                buttonVisible = LocalCineVaultRenderDestination.current == CineVaultRenderDestination.HOST_DISPLAY &&
                    ((isPlayerActive && !isTelevision && VoicePlayerRegistry.current != null) ||
                    (!isPlayerActive && !isTelevision && visibleRoute is Destination.Tab &&
                        (activeTabIndex == 0 || activeTabIndex == 1))),
                onPlay = { key ->
                    homeVisibleVideos.firstOrNull { it.video.path == key }?.let { item ->
                        val target = Destination.Player(item.video, item.type, buildPlaybackPlaylist(item, libraryVideos, isHiddenFromPlaylist))
                        if (isPlayerActive) replaceTop(target) else push(target)
                    }
                },
                onOpen = { key ->
                    homeVisibleVideos.firstOrNull { it.video.path == key }?.let { item ->
                        val target = Destination.Detail(item)
                        if (isPlayerActive) replaceTop(target) else push(target)
                    }
                }
            )
        }
      }
    }

    // Voice (beta): off unless switched on in Settings. See VoiceWakeHost.
    LaunchedEffect(Unit) { VoiceRuntime.loadFrom(context) }
    // Microphone features belong to the phone's copy only; the glasses copy must not
    // start a second listener.
    if (LocalCineVaultRenderDestination.current == CineVaultRenderDestination.HOST_DISPLAY) {
        VoiceWakeHost()
    }

    if (showOnboarding || replayWelcome) {
        OnboardingScreen(
            videos = libraryVideos,
            replay = replayWelcome,
            onVideosLoaded = { loadedVideos ->
                allLibraryVideos = sanitizeLibraryVideos(loadedVideos)
                scope.launch { saveLibraryCache(context = context, videos = sanitizeLibraryVideos(loadedVideos)) }
            },
            onFinished = { showOnboarding = false; replayWelcome = false }
        )
    }

    val introVisible = showGlassesFirstRunTutorial && !showOnboarding && !replayWelcome
    val finishIntro: () -> Unit = {
        markGlassesFirstRunTutorialSeen(context)
        showGlassesFirstRunTutorial = false
    }
    if (isHostCopy) androidx.compose.runtime.SideEffect {
        externalSession?.intro = showGlassesFirstRunTutorial || showOnboarding || replayWelcome
        externalSession?.showTutorial = introVisible
        externalSession?.finishTutorial = finishIntro
        externalSession?.pad = tablet.showPad && !showOnboarding && !replayWelcome
    }
    if (isHostCopy && externalSession?.active != true) {
        GlassesFirstRunTutorial(visible = introVisible, onDismiss = finishIntro)
    }
    if (isHostCopy && !showOnboarding && !replayWelcome) {
        AppCinemaVoidPad(tablet) { useTablet = it }
        if (browsingWhileCasting && receiverActive) {
            Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 80.dp, end = 16.dp),
                contentAlignment = Alignment.BottomEnd) {
                androidx.compose.material3.Button(onClick = {
                    browsingWhileCasting = false
                    useTablet = false
                }) { androidx.compose.material3.Text("TV remote") }
            }
        }
    }
}

/** One host configuration line for the trace; sizes only, nothing about content. */
internal fun hostConfigLine(orientation: Int, widthDp: Int, heightDp: Int, smallestDp: Int,
                            densityDpi: Int, uiMode: Int, screenLayout: Int): String =
    "orientation=$orientation size=${widthDp}x${heightDp}dp sw=${smallestDp}dp dpi=$densityDpi " +
        "uiMode=0x${Integer.toHexString(uiMode)} layout=0x${Integer.toHexString(screenLayout)}"

