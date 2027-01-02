package com.sole.cinevault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import com.sole.cinevault.glasses.display.CineVaultRenderDestination
import com.sole.cinevault.glasses.display.LocalCineVaultRenderDestination
import com.sole.cinevault.glasses.display.ExternalViewportSessionState
import com.sole.cinevault.glasses.stereo.ExternalStereoRenderPlanner
import com.sole.cinevault.glasses.stereo.rememberStereoPlaybackRuntime
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.viewinterop.AndroidView
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.sole.cinevault.glasses.CinemaVoidControllerSurface

/**
 * Player surface shared by local playback and external-display playback.
 *
 * D12-S4:
 * The canonical Player is now observed by the stereo runtime. Detection and
 * source/video-size changes are therefore live on the real playback session,
 * SBS now uses the native full-frame external-display path; ordinary 2D is unchanged.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun PlayerVideoSurface(
    player: Player,
    externalDisplayActive: Boolean,
    screenFit: com.sole.cinevault.glasses.display.ScreenFit,
    videoScale: Float,
    videoOffsetX: Float,
    videoOffsetY: Float,
    onPlayerViewChanged: (PlayerView) -> Unit,
    onResizeModeChanged: (Int) -> Unit,
    onOutputSurfaceSizeChanged: (Int, Int) -> Unit = { _, _ -> },
) {
    val renderDestination = LocalCineVaultRenderDestination.current
    val cinemaVoidHost =
        shouldUseCinemaVoidPlayerSurface(
            externalDisplayActive = externalDisplayActive,
            renderDestination = renderDestination,
        )

    val traceContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(cinemaVoidHost, externalDisplayActive, renderDestination) {
        com.sole.cinevault.glasses.GlassesTrace.log(
            traceContext,
            "video surface: dest=$renderDestination externalActive=$externalDisplayActive tabletIsPad=$cinemaVoidHost",
        )
    }

    // D12-S4: connect stereo state to the SAME canonical player. Keeping the
    // snapshot here makes render-destination policy explicit and gives S4 one
    // bounded handoff point for the actual eye-layout transform.
    val stereoRuntime = rememberStereoPlaybackRuntime(
        player = player,
        externalDisplayDestination =
            renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY,
    )
    val stereoRenderPlan = ExternalStereoRenderPlanner.plan(
        decision = stereoRuntime.decision,
        externalDisplayDestination =
            renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY,
    )

    // Native stereo output is valid only when the physical display is in dual-eye mode.
    val externalOwner = renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY
    val display = com.sole.cinevault.glasses.display.GlassesDisplay3d
    val windowGeneration = com.sole.cinevault.glasses.LocalWindowGeneration.current
    val target = androidx.compose.runtime.remember(windowGeneration) {
        androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero)
    }
    // The measured surface is the most direct evidence of the glasses' screen shape. If it is
    // the full dual-eye width, lay the film out for two eyes even while the app-wide flag is
    // still catching up, and repair the window (below) so the controls follow.
    val surfaceDualEye = externalOwner && com.sole.cinevault.glasses.display.surfaceShowsDualEyeScreen(
        display.autoDetect, target.value.width, target.value.height)
    val request = com.sole.cinevault.glasses.stereo.OutputRequest(
        stereoRenderPlan.mode, externalOwner && (display.active || surfaceDualEye))
    val nativeStereoOutput = request.native
    val pictureOwner = com.sole.cinevault.picture.PictureEnhanceRegistry.current?.takeIf { it.ownsPlayer(player) }
    val topBottomRequested = request.vertical
    val nativeSbsRequested = request.native
    val monoEyeRequested = request.dual
    val computedAspect = stereoRuntime.media.eyeAspect(request.mode, stereoRuntime.packing)
    // Hold the last valid eye shape through the brief 0x0 a pipeline restart reports, so the
    // eyes never jump to a 16:9 default and back (b8 trace 004627, 00:44:30.087).
    // A plain holder, not Compose state: it only remembers, it never triggers recomposition.
    val lastValidAspect = androidx.compose.runtime.remember(player, request.mode) { arrayOfNulls<Float>(1) }
    val sourceKnown = stereoRuntime.media.width > 0 && stereoRuntime.media.height > 0
    val aspect = com.sole.cinevault.glasses.display.PackedEyeGeometry.heldAspect(sourceKnown, computedAspect, lastValidAspect[0])
    if (sourceKnown) lastValidAspect[0] = computedAspect
    if (externalOwner && pictureOwner != null) {
        val token = androidx.compose.runtime.remember(pictureOwner, windowGeneration) { Any() }
        androidx.compose.runtime.DisposableEffect(token) {
            onDispose { pictureOwner.unproject(token) }
        }
        androidx.compose.runtime.LaunchedEffect(token, monoEyeRequested, topBottomRequested, nativeSbsRequested, target.value, aspect,
            com.sole.cinevault.glasses.stereo.StereoModePrefs.confirmedRevision) {
            val size = target.value
            if (monoEyeRequested && (size.width < 2 || size.height <= 0)) return@LaunchedEffect
            ExternalViewportSessionState.eyeAspect = aspect
            if (monoEyeRequested) ExternalViewportSessionState.outputAspect = size.width.toFloat() / size.height / 2f
            pictureOwner.project(token, monoEyeRequested, topBottomRequested, nativeSbsRequested)
        }
    }
    val matchingEyeOutput = monoEyeRequested && pictureOwner?.hasEyeOutput(topBottomRequested, nativeSbsRequested) == true
    val eyes = request.applied(matchingEyeOutput)
    // Native SBS before its eye stage runs is drawn stretched by the decoder; show black until
    // the correctly shaped stage is installed. Never for HDR, protected or failed cases.
    // B13-03: installed isn't shown yet. The old layout's last frame stays on the surface until the
    // new one draws, stretched by the new size, so every layout waits for its own first frame.
    val sbsStartupMask = externalOwner && (pictureOwner?.eyeFramePending == true || (nativeSbsRequested &&
        pictureOwner?.eyeStagePending(topBottomRequested, nativeSbsRequested) == true))
    androidx.compose.runtime.LaunchedEffect(request, aspect, stereoRuntime.media.height, eyes, display.wideDetected, display.enabled, target.value, windowGeneration) {
        if (externalOwner) {
            ExternalViewportSessionState.eyeAspect = aspect
            ExternalViewportSessionState.sourceHeight = stereoRuntime.media.height / if (request.vertical) 2 else 1
            com.sole.cinevault.glasses.GlassesTrace.event("wide=${display.wideDetected} forced=${display.enabled} auto=${display.autoDetect} surface=${target.value.width}x${target.value.height} surfaceDual=$surfaceDualEye request=$request packing=${com.sole.cinevault.glasses.stereo.StereoModePrefs.packing} choice=${com.sole.cinevault.glasses.stereo.StereoModePrefs.choice} aspect=$aspect held=${!sourceKnown} installed=$matchingEyeOutput mask=${eyes.maskSingleEye}")
            if (request.dual && target.value.width > 1) {
                val (left, right) = com.sole.cinevault.glasses.display.PackedEyeGeometry.eyeRects(
                    target.value.width, target.value.height, aspect)
                com.sole.cinevault.glasses.GlassesTrace.event("eyes expected left=$left right=$right film=${stereoRuntime.media.width}x${stereoRuntime.media.height} eyeAspect=${"%.3f".format(java.util.Locale.ROOT, aspect)}")
            }
        }
    }
    // The glasses' screen is dual-eye but the app-wide 3D flag says otherwise (b4/b5: the
    // packed film shrank into a crossed-eye box until unlocking recreated the window). Give the
    // flag a moment to catch up, then recreate the window once for this film.
    val appDualEye = display.active
    androidx.compose.runtime.LaunchedEffect(surfaceDualEye, appDualEye, windowGeneration) {
        if (!com.sole.cinevault.glasses.display.needsDualEyeRepair(appDualEye, surfaceDualEye)) return@LaunchedEffect
        com.sole.cinevault.glasses.GlassesTrace.event(
            "3D mismatch surface=${target.value} wide=${display.wideDetected} window=$windowGeneration: waiting")
        kotlinx.coroutines.delay(1200)
        if (display.active) return@LaunchedEffect
        val film = stereoRuntime.sourcePath
        if (com.sole.cinevault.glasses.display.GlassesWindowRepair.claim(film)) {
            val sent = com.sole.cinevault.glasses.display.GlassesWindowRepair.rebuild("surface dual-eye, app 2D")
            com.sole.cinevault.glasses.GlassesTrace.event("3D mismatch repair requested=$sent")
        } else {
            com.sole.cinevault.glasses.GlassesTrace.event("3D mismatch persists after repair; surface layout kept")
        }
    }
    val dualEyeVideo = eyes.packed

    val convertedStereo = topBottomRequested && matchingEyeOutput
    // Report only the installed layout matching the current request.
    if (renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY) {
        val format = (player as? androidx.media3.exoplayer.ExoPlayer)?.videoFormat
        val hdr = format?.let { com.sole.cinevault.picture.PictureHdrRouting.decide(it) }
        val drm = format?.drmInitData != null || player.currentMediaItem?.localConfiguration?.drmConfiguration != null
        // Matches PictureController: only a real HDR signal blocks the colour-neutral eye stage.
        val protectedHdr = format != null && !com.sole.cinevault.picture.PictureHdrRouting.eyeCopySafe(format)
        val notice = if (eyes.maskSingleEye && (pictureOwner == null || protectedHdr || drm)) {
            com.sole.cinevault.glasses.stereo.StereoNotice(
                GLASSES_3D_BLOCKED_TITLE,
                when {
                    drm -> "This video is copy-protected."
                    hdr?.hdrDetected == true || protectedHdr ->
                        "This ${format?.let { com.sole.cinevault.picture.PictureHdrRouting.hdrKind(it) } ?: "HDR"} video can't be " +
                            "copied to both eyes in 3D mode yet, so playback is paused here."
                    else -> "The picture engine isn't available for this video."
                } + " Your position is kept.",
                steps = listOf(GLASSES_SWITCH_TO_2D, "Then press Play"),
            )
        } else com.sole.cinevault.glasses.stereo.StereoNoticeResolver.resolve(
            stereoRenderPlan,
            convertedTopBottom = convertedStereo,
            hardware3d = com.sole.cinevault.glasses.display.GlassesDisplay3d.active,
        )
        val fullFrame3d = dualEyeVideo
        val swapAvailable = eyes.canSwap && !protectedHdr && !drm
        androidx.compose.runtime.SideEffect {
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.sourceMode = stereoRenderPlan.mode
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.sbs = nativeStereoOutput
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.swapAvailable = swapAvailable
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.fullFrame3d = fullFrame3d
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.maskedDual = eyes.maskSingleEye
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.nativeStereoFilm = nativeStereoOutput || convertedStereo
        }
        androidx.compose.runtime.DisposableEffect(player) {
            onDispose {
                com.sole.cinevault.glasses.display.ExternalPlayerHudState.sbs = false
                com.sole.cinevault.glasses.display.ExternalPlayerHudState.swapAvailable = false
                com.sole.cinevault.glasses.display.ExternalPlayerHudState.fullFrame3d = false
                com.sole.cinevault.glasses.display.ExternalPlayerHudState.maskedDual = false
                com.sole.cinevault.glasses.stereo.Blocked3dSession.incompatibleIn3d = false
                com.sole.cinevault.glasses.display.ExternalPlayerHudState.nativeStereoFilm = false
                com.sole.cinevault.glasses.display.ExternalPlayerHudState.stereoNotice = null
            }
        }
        // HDR in the glasses' 3D mode would be black with sound: pause once per film so the
        // position is kept while the user switches the glasses to 2D. Pressing Play again is
        // respected (no second pause). No glasses mode command is ever sent.
        val hdrBlocked = eyes.maskSingleEye && protectedHdr && !drm
        // One viewing = this player instance + this film; a rebuilt surface or window keeps it.
        val viewing = "${System.identityHashCode(player)}:${player.currentMediaItem?.mediaId}"
        val incompatibleIn3d = protectedHdr || drm
        androidx.compose.runtime.SideEffect {
            // Held through a decoder restart (format briefly null, size 0x0: b9 031057 line 403).
            if (format != null) com.sole.cinevault.glasses.stereo.Blocked3dSession.incompatibleIn3d = incompatibleIn3d
        }
        androidx.compose.runtime.LaunchedEffect(hdrBlocked, viewing) {
            if (hdrBlocked && com.sole.cinevault.glasses.stereo.Blocked3dSession.claimPause(viewing)) {
                val kind = format?.let { com.sole.cinevault.picture.PictureHdrRouting.hdrKind(it) }
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "hdr blocked in hardware 3D kind=$kind " +
                        "positionMs=${player.currentPosition} · paused, manual 2D recovery")
                player.pause()
            }
        }
        val controls = com.sole.cinevault.glasses.display.ExternalPlayerHudState.controlsVisible
        androidx.compose.runtime.LaunchedEffect(controls, eyes, aspect, protectedHdr) {
            com.sole.cinevault.glasses.GlassesTrace.event(
                "controls=$controls output=$eyes eyeAspect=$aspect protectedHdr=$protectedHdr swapAvailable=$swapAvailable")
        }
        androidx.compose.runtime.LaunchedEffect(notice) {
            com.sole.cinevault.glasses.display.ExternalPlayerHudState.stereoNotice = notice
        }
    }

    // A 3D side-by-side film must keep the whole frame: an old saved zoom or pan from a 2D
    // film would leave black edges and break the depth, so it is ignored for 3D.
    val fullFrame3dSurface = dualEyeVideo
    val hostSize = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero)
    }
    val externalViewport = ExternalViewportSessionState.transform
    val surfaceScale =
        if (fullFrame3dSurface) {
            1f
        } else if (renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY) {
            externalViewport.scale
        } else if (screenFit == com.sole.cinevault.glasses.display.ScreenFit.ORIGINAL) {
            // One film pixel per screen pixel, on top of whatever the person pinched.
            val film = stereoRuntime.media
            val area = hostSize.value
            if (film.width <= 0 || film.height <= 0 || area.height <= 0) videoScale
            else videoScale * com.sole.cinevault.glasses.display.fittedScale(screenFit,
                film.width * film.pixelRatio / film.height, area.width.toFloat() / area.height, film.height, area.height)
                .coerceIn(.1f, 5f)
        } else {
            videoScale
        }
    val surfaceOffsetX =
        if (fullFrame3dSurface) {
            0f
        } else if (renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY) {
            externalViewport.panX
        } else {
            videoOffsetX
        }
    val surfaceOffsetY =
        if (fullFrame3dSurface) {
            0f
        } else if (renderDestination == CineVaultRenderDestination.EXTERNAL_DISPLAY) {
            externalViewport.panY
        } else {
            videoOffsetY
        }

    val resolvedResizeMode =
        if (dualEyeVideo || (!externalOwner && screenFit == com.sole.cinevault.glasses.display.ScreenFit.STRETCH) ||
            (externalOwner && !request.dual && ExternalViewportSessionState.fit == com.sole.cinevault.glasses.display.ScreenFit.STRETCH)) {
            // RayNeo native 3D consumes one full-width SBS frame. FILL expands
            // half-SBS sources across that frame while full-SBS remains full.
            AspectRatioFrameLayout.RESIZE_MODE_FILL
        } else if (screenFit == com.sole.cinevault.glasses.display.ScreenFit.FILL && !externalOwner) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }

    // WP1 evidence: the first frame and every later change of decoded/effect output size or
    // of the surface layout, on the glasses only. Dimensions and modes, never names or paths.
    if (externalOwner) {
        val latestLayout = androidx.compose.runtime.rememberUpdatedState(
            "mode=${stereoRenderPlan.mode} packed=$dualEyeVideo mask=${eyes.maskSingleEye} startupMask=$sbsStartupMask resize=$resolvedResizeMode " +
                "scale=${"%.2f".format(java.util.Locale.ROOT, surfaceScale)} surface=${target.value.width}x${target.value.height}")
        androidx.compose.runtime.DisposableEffect(player, windowGeneration) {
            val listener = object : androidx.media3.common.Player.Listener {
                override fun onRenderedFirstFrame() {
                    com.sole.cinevault.glasses.GlassesTrace.event("first frame ${latestLayout.value}")
                }
                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                    com.sole.cinevault.glasses.GlassesTrace.event(
                        "video size=${videoSize.width}x${videoSize.height} par=${videoSize.pixelWidthHeightRatio} ${latestLayout.value}")
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
        androidx.compose.runtime.LaunchedEffect(latestLayout.value) {
            com.sole.cinevault.glasses.GlassesTrace.event("surface layout ${latestLayout.value}")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    com.sole.cinevault.glasses.GlassesTrace.log(traceContext,
                        "surface=$renderDestination target=${size.width}x${size.height} mode=${stereoRenderPlan.mode}")
                    hostSize.value = size
                    // Compose reports physical pixels, not density-independent dp.
                    // A hidden host view must never authorize 4K GPU processing.
                    if (cinemaVoidHost) {
                        onOutputSurfaceSizeChanged(0, 0)
                    } else {
                        onOutputSurfaceSizeChanged(size.width, size.height)
                    }
                    if (
                        renderDestination ==
                            CineVaultRenderDestination.EXTERNAL_DISPLAY
                    ) {
                        target.value = size
                        ExternalViewportSessionState.updateViewportSize(
                            widthPx = size.width,
                            heightPx = size.height,
                        )
                    }
                }
                .graphicsLayer(
                    scaleX = if (cinemaVoidHost) 1f else surfaceScale,
                    scaleY = if (cinemaVoidHost) 1f else surfaceScale,
                    translationX = if (cinemaVoidHost) 0f else surfaceOffsetX,
                    translationY = if (cinemaVoidHost) 0f else surfaceOffsetY,
                    alpha = if (cinemaVoidHost) 0f else 1f,
                ),
            onRelease = { view ->
                pictureOwner?.unbindEyeSurface((view.videoSurfaceView as? android.view.SurfaceView)?.holder)
                view.player = null
                com.sole.cinevault.glasses.GlassesTrace.event("surface detached dest=$renderDestination")
            },
            factory = { context ->
                com.sole.cinevault.glasses.GlassesTrace.event("surface attach dest=$renderDestination")
                StereoSubtitlePlayerView(context).apply {
                    duplicateSubtitleEyes = dualEyeVideo
                    useController = false
                    // Black shutter until the first frame: a transparent shutter let the window
                    // behind the video flash for a split second when a movie opened. Subtitle
                    // changes no longer rebuild the video, so the old keep-last-frame trick that
                    // hid those restarts is not needed any more.
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = resolvedResizeMode
                    subtitleView?.setViewType(SubtitleView.VIEW_TYPE_CANVAS)
                    if (externalOwner) observeSurface(windowGeneration)
                    onPlayerViewChanged(this)
                }
            },
            update = { playerView ->
                playerView.duplicateSubtitleEyes = dualEyeVideo
                playerView.resizeMode = resolvedResizeMode
                if (externalOwner) (playerView.videoSurfaceView as? android.view.SurfaceView)?.holder?.let {
                    pictureOwner?.bindEyeSurface(it)
                }
                if (!cinemaVoidHost && playerView.player !== player) {
                    playerView.player = player
                } else if (cinemaVoidHost && playerView.player != null) {
                    playerView.player = null
                }

                onResizeModeChanged(playerView.resizeMode)
                onPlayerViewChanged(playerView)
            },
        )

        // A SurfaceView is a separate Android layer. Replaying Compose draw
        // commands cannot duplicate its pixels. Cover unsupported output until
        // a matching packed path is available or the display returns to 2D.
        if (eyes.maskSingleEye || sbsStartupMask) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                if (pictureOwner?.eyeFrameDelayed == true) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                        repeat(2) {
                            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                androidx.compose.material3.Text("Video unavailable. Go Back and reopen the film.",
                                    color = androidx.compose.ui.graphics.Color.White)
                            }
                        }
                    }
                }
            }
        }
        if (cinemaVoidHost) {
            CinemaVoidControllerSurface(
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** One wording for every "can't show this in the glasses' 3D mode" message. */
internal const val GLASSES_3D_BLOCKED_TITLE = "Can't show this video in 3D mode"
internal const val GLASSES_SWITCH_TO_2D =
    "Switch the glasses to 2D to watch it (RayNeo: press brightness and volume together)."

internal fun shouldUseCinemaVoidPlayerSurface(
    externalDisplayActive: Boolean,
    renderDestination: CineVaultRenderDestination,
): Boolean =
    externalDisplayActive &&
        renderDestination == CineVaultRenderDestination.HOST_DISPLAY


/**
 * Keep Media3's existing subtitle renderer and styling, but lay it out in one
 * eye and draw the same subtitle canvas into the other eye for native SBS.
 * The video surface and player binding remain untouched.
 */
@OptIn(UnstableApi::class)
private class StereoSubtitlePlayerView(context: android.content.Context) : PlayerView(context) {
    fun observeSurface(window: Long) {
        val surface = videoSurfaceView as? android.view.SurfaceView ?: return
        surface.holder.addCallback(object : android.view.SurfaceHolder.Callback {
            private var generation = 0
            override fun surfaceCreated(holder: android.view.SurfaceHolder) { generation++ }
            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                com.sole.cinevault.glasses.GlassesTrace.event("window=$window surface=$generation destroyed")
            }
            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                val timing = surface.display?.mode
                val dual = com.sole.cinevault.glasses.display.GlassesDisplay3d.active
                val origin = IntArray(2)
                surface.getLocationInWindow(origin)
                val midpoint = if (dual) (width / 2).toString() else "none"
                com.sole.cinevault.glasses.GlassesTrace.event(
                    "window=$window surface=$generation timing=${timing?.physicalWidth}x${timing?.physicalHeight}@${timing?.refreshRate} " +
                        "root=${rootView.width}x${rootView.height} buffer=${width}x$height origin=${origin[0]},${origin[1]} view=${surface.width}x${surface.height} dualPolicy=$dual subtitleDual=$duplicateSubtitleEyes expectedSplit=$midpoint resize=$resizeMode")
            }
        })
    }

    var duplicateSubtitleEyes: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            subtitleEyes?.requestLayout()
            subtitleEyes?.invalidate()
        }

    // Duplicate at the immediate parent so an invalidated cue redraws both
    // eyes in one display list, even when PlayerView itself is cached.
    private val subtitleEyes = subtitleView?.let { cues ->
        val parent = cues.parent as android.view.ViewGroup
        val index = parent.indexOfChild(cues)
        val params = cues.layoutParams
        parent.removeViewAt(index)
        val eyes = object : android.widget.FrameLayout(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                if (duplicateSubtitleEyes) {
                    cues.measure(
                        MeasureSpec.makeMeasureSpec(measuredWidth / 2, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY),
                    )
                }
            }

            override fun dispatchDraw(canvas: android.graphics.Canvas) {
                if (!duplicateSubtitleEyes) return super.dispatchDraw(canvas)
                repeat(2) { eye ->
                    val saved = canvas.save()
                    canvas.translate(eye * (width / 2f), 0f)
                    canvas.clipRect(0, 0, width / 2, height)
                    super.dispatchDraw(canvas)
                    canvas.restoreToCount(saved)
                }
            }
        }
        eyes.layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
        eyes.addView(cues, android.widget.FrameLayout.LayoutParams(-1, -1, android.view.Gravity.START))
        parent.addView(eyes, index, params)
        eyes
    }
}
