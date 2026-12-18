package com.sole.cinevault.casting

import android.content.Context
import android.os.Looper
import com.google.android.gms.cast.framework.CastSession
import com.sole.cinevault.network.CineVaultDirectMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.InetAddress

/** Retain outside transient Connect UI. Enforces live privacy independently of caller policy. */
class CastSessionOwner internal constructor(
    context: () -> Context,
    private val mainThread: () -> Unit,
    private val scope: CoroutineScope,
) : AutoCloseable {
    constructor(context: Context) : this(
        { context.applicationContext }, { check(Looper.myLooper() == Looper.getMainLooper()) },
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )
    enum class Phase { IDLE, PREPARING, LOADING, CONFIRMING, PLAYING, PAUSED, FAILED, DISCONNECTED }
    internal val sessionRevision get() = generation
    private val privacy by lazy { CastLivePrivacy(context()) }
    private val binding = lazy { CastServiceController(context()) }
    private val service by binding
    private val coordinator = lazy { CastPlaybackCoordinator() }
    private val playback by coordinator
    private var bindingTimeout: Job? = null
    private val mutableState = MutableStateFlow(Phase.IDLE)
    val state = mutableState.asStateFlow()
    enum class ReceiverStatus { PLAYING, PAUSED, BUFFERING, IDLE, UNKNOWN }
    data class ReceiverState(
        val status: ReceiverStatus,
        val positionMs: Long,
        val durationMs: Long?,
        val volume: Double?,
        val muted: Boolean?,
    )
    private val mutableReceiverState = MutableStateFlow<ReceiverState?>(null)
    val receiverState = mutableReceiverState.asStateFlow()
    private val mutableFinishedMovie = MutableStateFlow<MovieIdentity?>(null)
    val finishedMovie = mutableFinishedMovie.asStateFlow()
    private val mutableRouteHealth = MutableStateFlow<CastLocalSession.RouteHealth?>(null)
    val routeHealth = mutableRouteHealth.asStateFlow()
    enum class RecoveryStatus { NONE, RECONNECTING, RESTORING }
    private val mutableRecovery = MutableStateFlow(RecoveryStatus.NONE)
    val recoveryStatus = mutableRecovery.asStateFlow()
    data class RecoveryCheckpoint(val movie: MovieIdentity, val positionMs: Long, val wasPlaying: Boolean)
    private val mutableRecoveryCheckpoint = MutableStateFlow<RecoveryCheckpoint?>(null)
    val recoveryCheckpoint = mutableRecoveryCheckpoint.asStateFlow()
    private var lastConfirmedCheckpoint: RecoveryCheckpoint? = null

    private var local: CastLocalSession? = null
    private var preparation: Job? = null
    private var generation = 0L
    private var disposed = false
    private var connectionWatch: Job? = null
    private var receiverSession: CastSession? = null
    private var receiverMediaUrl: String? = null
    private var missingSince: Long? = null
    private var switching = false
    private var navigationPending = false
    private var consumedCompletion: MovieIdentity? = null
    private var returning = false
    private val mutableMediaId = MutableStateFlow<String?>(null)
    val activeMediaId = mutableMediaId.asStateFlow()
    data class MovieIdentity(val id: String, val title: String, val path: String)
    private val mutableMovie = MutableStateFlow<MovieIdentity?>(null)
    val activeMovie = mutableMovie.asStateFlow()

    fun start(
        session: CastSession,
        receiver: InetAddress,
        catalogue: List<CineVaultDirectMedia>,
        selection: CastLibrarySelection,
        mediaId: String,
        positionMs: Long,
        autoplay: Boolean,
        stillShareable: (CineVaultDirectMedia) -> Boolean = { true },
    ) {
        mainThread()
        check(!disposed && preparation == null && local == null && mutableState.value in
            setOf(Phase.IDLE, Phase.FAILED, Phase.DISCONNECTED))
        if (!session.isConnected) {
            mutableState.value = Phase.DISCONNECTED
            return
        }
        mutableRecoveryCheckpoint.value = null
        lastConfirmedCheckpoint = null
        receiverSession = session
        val attempt = ++generation
        mutableState.value = Phase.PREPARING
        connectionWatch = scope.launch {
            var suspendedAt: Long? = null
            var lastRouteCheck = 0L
            var unavailableSince: Long? = null
            var recoveryAttempts = 0
            var stableSince: Long? = null
            while (attempt == generation) {
                delay(500L)
                val nowForRoute = android.os.SystemClock.elapsedRealtime()
                val activeRoute = local
                if (activeRoute != null && nowForRoute - lastRouteCheck >= 2_000L) {
                    lastRouteCheck = nowForRoute
                    val expected = mutableMovie.value
                    val (health, permitted) = withContext(Dispatchers.IO) {
                        activeRoute.routeHealth(receiver) to
                            (expected == null || activeRoute.media(expected.id) != null)
                    }
                    if (attempt != generation) break
                    if (local === activeRoute && mutableMovie.value == expected && !switching && !returning) {
                        if (!permitted) {
                            stop(Phase.FAILED)
                            break
                        }
                        mutableRouteHealth.value = health
                        if (health == CastLocalSession.RouteHealth.UNAVAILABLE) {
                            val since = unavailableSince ?: nowForRoute
                            unavailableSince = since
                            if (nowForRoute - since >= 30_000L) {
                                stop(Phase.DISCONNECTED)
                                break
                            }
                        } else unavailableSince = null
                    }
                }
                if (!session.isConnected) {
                    // Only preserve an established, suspended session, not an explicit disconnect.
                    val recoverable = session.isSuspended && mutableMovie.value != null &&
                        !switching && !returning && !navigationPending
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (recoverable && suspendedAt == null) suspendedAt = now
                    val since = suspendedAt
                    if (!recoverable || since == null || now - since >= 30_000L) {
                        stop(Phase.DISCONNECTED)
                        break
                    }
                    stableSince = null
                    mutableRecovery.value = RecoveryStatus.RECONNECTING
                    // Keep the last confirmed position and existing scoped streaming grant.
                    continue
                }
                if (mutableRouteHealth.value == CastLocalSession.RouteHealth.CHANGED &&
                    !switching && !returning && !navigationPending && controlledClient() != null) {
                    val active = local
                    val movie = mutableMovie.value
                    val snapshot = mutableReceiverState.value
                    if (active != null && movie != null && snapshot != null &&
                        snapshot.status in setOf(ReceiverStatus.PLAYING, ReceiverStatus.PAUSED)) {
                        if (recoveryAttempts >= 2) {
                            stop(Phase.FAILED)
                            break
                        }
                        recoveryAttempts++
                        stableSince = null
                        switching = true
                        mutableRecovery.value = RecoveryStatus.RESTORING
                        mutableState.value = Phase.PREPARING
                        val restored = withContext(Dispatchers.IO) {
                            runCatching { active.restoreEndpoint(receiver, movie.id) }.getOrNull()
                        }
                        if (attempt != generation) break
                        if (restored == null || !session.isConnected ||
                            session.remoteMediaClient?.mediaStatus?.mediaInfo?.contentId != receiverMediaUrl) {
                            stop(Phase.FAILED)
                            break
                        }
                        receiverMediaUrl = restored.url
                        mutableRouteHealth.value = CastLocalSession.RouteHealth.MATCHED
                        suspendedAt = null
                        playback.load(session, restored, movie.title, snapshot.positionMs,
                            snapshot.status != ReceiverStatus.PAUSED) { phase ->
                            if (attempt == generation) {
                                when (phase) {
                                    CastPlaybackCoordinator.Phase.FAILED -> stop(Phase.FAILED)
                                    CastPlaybackCoordinator.Phase.DISCONNECTED -> stop(Phase.DISCONNECTED)
                                    CastPlaybackCoordinator.Phase.PLAYING, CastPlaybackCoordinator.Phase.PAUSED -> {
                                        switching = false
                                        mutableRecovery.value = RecoveryStatus.NONE
                                        mutableState.value = Phase.valueOf(phase.name)
                                        refreshReceiverState()
                                    }
                                    else -> mutableState.value = Phase.valueOf(phase.name)
                                }
                            }
                        }
                        continue
                    }
                }
                if (suspendedAt != null) {
                    // Never adopt unrelated receiver content after reconnecting.
                    if (controlledClient() == null) {
                        val since = suspendedAt ?: break
                        if (android.os.SystemClock.elapsedRealtime() - since >= 30_000L) {
                            stop(Phase.DISCONNECTED)
                            break
                        }
                        continue
                    }
                    suspendedAt = null
                    missingSince = null
                    mutableRecovery.value = RecoveryStatus.NONE
                }
                if (!switching && !returning) {
                    refreshReceiverState()
                    if (expireMissingMedia(attempt, android.os.SystemClock.elapsedRealtime())) break
                    val stable = mutableRouteHealth.value == CastLocalSession.RouteHealth.MATCHED &&
                        mutableReceiverState.value?.status in setOf(ReceiverStatus.PLAYING, ReceiverStatus.PAUSED)
                    if (stable) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        val since = stableSince ?: now.also { stableSince = it }
                        if (now - since >= 30_000L) recoveryAttempts = 0
                    } else stableSince = null
                }
            }
        }
        awaitBinding<CastStreamingRuntime>(attempt, connect = service::connect) { runtime ->
            preparation = scope.launch(start = CoroutineStart.LAZY) {
                var opened: CastLocalSession? = null
                try {
                    val media = withContext(Dispatchers.IO) {
                        opened = CastLocalSession.open(runtime, receiver, catalogue, selection) { item ->
                            privacy.permits(item) && stillShareable(item)
                        }
                        opened?.media(mediaId) ?: error("Movie outside Cast scope")
                    }
                    if (attempt != generation) return@launch
                    val active = opened ?: error("No eligible Cast endpoint")
                    receiverMediaUrl = media.url
                    local = active
                    opened = null
                    val item = catalogue.first { it.id == mediaId }
                    val movie = MovieIdentity(item.id, item.title, item.file.absolutePath)
                    playback.load(session, media, movie.title, positionMs, autoplay) { phase ->
                        acceptInitialPhase(attempt, movie, phase)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (attempt == generation) stop(Phase.FAILED)
                } finally {
                    opened?.close()
                    if (attempt == generation) preparation = null
                }
            }
            preparation?.start()
        }
    }

    /** A service can disconnect after readiness. Only the current lease owns that failure. */
    internal fun <T> awaitBinding(
        attempt: Long,
        wait: suspend () -> Unit = { delay(10_000L) },
        connect: ((T) -> Unit, () -> Unit) -> Unit,
        ready: (T) -> Unit,
    ) {
        mainThread()
        if (disposed || attempt != generation || bindingTimeout != null) return
        val timeout = scope.launch(start = CoroutineStart.LAZY) {
            wait()
            if (attempt == generation && bindingTimeout === coroutineContext[Job]) stop(Phase.FAILED)
        }
        bindingTimeout = timeout
        timeout.start()
        if (attempt != generation || disposed) return
        connect({ runtime ->
            if (!disposed && attempt == generation && bindingTimeout === timeout) {
                bindingTimeout = null
                timeout.cancel()
                ready(runtime)
            }
        }, {
            if (!disposed && attempt == generation) stop(Phase.FAILED)
        })
    }

    // The Cast session can remain connected after another sender replaces the media.
    internal fun expireMissingMedia(attempt: Long, now: Long): Boolean {
        if (attempt != generation) return false
        if (mutableMovie.value == null || switching || returning || mutableReceiverState.value != null) {
            missingSince = null
            return false
        }
        val since = missingSince ?: now.also { missingSince = it }
        if (now - since < 30_000L) return false
        stop(Phase.DISCONNECTED)
        return true
    }

    internal fun acceptInitialPhase(attempt: Long, movie: MovieIdentity, phase: CastPlaybackCoordinator.Phase) {
        if (disposed || attempt != generation || mutableMovie.value != null) return
        when (phase) {
            CastPlaybackCoordinator.Phase.FAILED -> stop(Phase.FAILED)
            CastPlaybackCoordinator.Phase.DISCONNECTED -> stop(Phase.DISCONNECTED)
            CastPlaybackCoordinator.Phase.PLAYING, CastPlaybackCoordinator.Phase.PAUSED -> {
                mutableMediaId.value = movie.id
                mutableMovie.value = movie
                mutableState.value = Phase.valueOf(phase.name)
            }
            else -> mutableState.value = Phase.valueOf(phase.name)
        }
    }

    private fun controlledClient(): com.google.android.gms.cast.framework.media.RemoteMediaClient? {
        mainThread()
        if (mutableState.value !in setOf(Phase.PLAYING, Phase.PAUSED)) return null
        val session = receiverSession?.takeIf { it.isConnected } ?: return null
        val client = session.remoteMediaClient ?: return null
        return client.takeIf { receiverMediaUrl != null && it.mediaStatus?.mediaInfo?.contentId == receiverMediaUrl }
    }

    /** Sample only the confirmed media owned by this session; never publish its tokenized URL. */
    private fun refreshReceiverState() {
        val movie = mutableMovie.value ?: return
        val attempt = generation
        var finished = false
        val sample = runCatching {
            val client = controlledClient() ?: return@runCatching null
            val session = receiverSession ?: return@runCatching null
            val status = client.mediaStatus ?: return@runCatching null
            finished = status.playerState == com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE &&
                status.idleReason == com.google.android.gms.cast.MediaStatus.IDLE_REASON_FINISHED
            val duration = client.streamDuration.takeIf { it > 0L }
            val position = client.approximateStreamPosition.coerceAtLeast(0L)
            ReceiverState(
                status = when (status.playerState) {
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PLAYING -> ReceiverStatus.PLAYING
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_PAUSED -> ReceiverStatus.PAUSED
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_BUFFERING -> ReceiverStatus.BUFFERING
                    com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE -> ReceiverStatus.IDLE
                    else -> ReceiverStatus.UNKNOWN
                },
                positionMs = if (duration != null) position.coerceAtMost(duration) else position,
                durationMs = duration,
                volume = runCatching { session.volume.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) }.getOrNull(),
                muted = runCatching { session.isMute }.getOrNull(),
            )
        }.getOrNull()
        acceptSample(attempt, movie, sample, finished)
    }

    internal fun acceptSample(attempt: Long, movie: MovieIdentity, snapshot: ReceiverState?, finished: Boolean) {
        if (attempt != generation || movie != mutableMovie.value || switching || returning || disposed) return
        if (snapshot != null) missingSince = null
        mutableReceiverState.value = snapshot
        when (snapshot?.status) {
            ReceiverStatus.IDLE -> if (finished) {
                mutableFinishedMovie.value = movie
                lastConfirmedCheckpoint = null
            }
            ReceiverStatus.PLAYING, ReceiverStatus.PAUSED -> {
                if (snapshot.status == ReceiverStatus.PLAYING) {
                    mutableFinishedMovie.value = null
                    consumedCompletion = null
                }
                if (mutableFinishedMovie.value == null) {
                    lastConfirmedCheckpoint = RecoveryCheckpoint(movie, snapshot.positionMs, snapshot.status == ReceiverStatus.PLAYING)
                }
            }
            else -> Unit
        }
    }

    data class Track(val id: Long, val audio: Boolean, val label: String, val selected: Boolean)

    fun tracks(): List<Track> {
        val status = controlledClient()?.mediaStatus ?: return emptyList()
        val selected = status.activeTrackIds?.toSet().orEmpty()
        return status.mediaInfo?.mediaTracks.orEmpty().mapNotNull { track ->
            val audio = track.type == com.google.android.gms.cast.MediaTrack.TYPE_AUDIO
            if (!audio && track.type != com.google.android.gms.cast.MediaTrack.TYPE_TEXT) return@mapNotNull null
            Track(track.id, audio, track.name?.takeIf { it.isNotBlank() } ?: track.language ?: "Track ${track.id}",
                track.id in selected)
        }
    }

    fun selectTrack(expected: MovieIdentity, choice: Track, result: (Boolean) -> Unit) {
        val client = controlledClient()
        val current = tracks()
        if (client == null || switching || returning || expected != mutableMovie.value || choice !in current) {
            result(false)
            return
        }
        val ticket = generation
        val keep = current.filter { it.selected && it.audio != choice.audio }.map { it.id }
        val ids = if (choice.selected && !choice.audio) keep else keep + choice.id
        client.setActiveMediaTracks(ids.toLongArray()).setResultCallback {
            if (ticket == generation && expected == mutableMovie.value && client === controlledClient()) {
                result(it.status.isSuccess)
            }
        }
    }

    fun remotePlay(): Boolean = runCatching {
        val client = controlledClient() ?: return false
        client.play()
        true
    }.getOrDefault(false)

    fun remotePause(): Boolean = runCatching {
        val client = controlledClient() ?: return false
        client.pause()
        true
    }.getOrDefault(false)

    fun remoteSeek(positionMs: Long): Boolean = runCatching {
        val client = controlledClient() ?: return false
        val duration = client.streamDuration
        val target = positionMs.coerceAtLeast(0L).let { if (duration > 0) it.coerceAtMost(duration) else it }
        client.seek(com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(target).build())
        true
    }.getOrDefault(false)

    fun remoteMute(muted: Boolean): Boolean = runCatching {
        if (controlledClient() == null) return false
        val session = receiverSession ?: return false
        session.setMute(muted)
        true
    }.getOrDefault(false)

    fun remoteVolume(volume: Double): Boolean = runCatching {
        if (!volume.isFinite() || controlledClient() == null) return false
        val session = receiverSession ?: return false
        session.setVolume(volume.coerceIn(0.0, 1.0))
        true
    }.getOrDefault(false)

    suspend fun availableMovies(): List<CineVaultDirectMedia> {
        val active = local ?: return emptyList()
        return withContext(Dispatchers.IO) { active.availableMedia() }
    }

    /** Consume a natural completion once, independently of UI recomposition. */
    fun advanceFinishedEpisode(orderedPaths: List<String>, expected: MovieIdentity, onResult: (Boolean) -> Unit) {
        mainThread()
        val status = controlledClient()?.mediaStatus
        if (mutableMovie.value != expected || mutableFinishedMovie.value != expected ||
            consumedCompletion == expected || navigationPending || switching || returning ||
            status?.playerState != com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE ||
            status.idleReason != com.google.android.gms.cast.MediaStatus.IDLE_REASON_FINISHED) {
            onResult(false)
            return
        }
        consumedCompletion = expected
        navigateEpisode(orderedPaths, 1, onResult)
    }

    /** Follow the caller's episode order, never the alphabetical shared catalogue. */
    fun navigateEpisode(orderedPaths: List<String>, direction: Int, onResult: (Boolean) -> Unit) {
        mainThread()
        val current = mutableMovie.value
        if (current == null || direction !in setOf(-1, 1) || navigationPending || switching || returning || controlledClient() == null) {
            onResult(false)
            return
        }
        val paths = orderedPaths.map { java.io.File(it).absolutePath }
        val index = paths.indexOf(current.path)
        val targetPath = if (index >= 0) paths.getOrNull(index + direction) else null
        if (targetPath == null || targetPath == current.path) { onResult(false); return }
        val attempt = generation
        navigationPending = true
        scope.launch {
            val target = try {
                availableMovies().firstOrNull { it.file.absolutePath == targetPath }
            } catch (cancelled: CancellationException) {
                if (attempt == generation) navigationPending = false
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (attempt == generation) navigationPending = false
            if (attempt != generation || mutableMovie.value != current || target == null) {
                onResult(false)
                return@launch
            }
            switchMovie(target.id, onResult = onResult)
        }
    }

    /** Switch only inside the existing grant; publish identity after receiver confirmation. */
    fun switchMovie(mediaId: String, positionMs: Long = 0L, autoplay: Boolean = true, onResult: (Boolean) -> Unit) {
        mainThread()
        val session = receiverSession
        val active = local
        if (navigationPending || switching || returning || session == null || active == null || controlledClient() == null) {
            onResult(false)
            return
        }
        switching = true
        missingSince = null
        val attempt = generation
        scope.launch {
            val target = withContext(Dispatchers.IO) {
                runCatching {
                    val item = active.availableMedia().firstOrNull { it.id == mediaId }
                    item?.let { active.media(it.id)?.let { media -> media to MovieIdentity(item.id, item.title, item.file.absolutePath) } }
                }.getOrNull()
            }
            if (attempt != generation) { onResult(false); return@launch }
            if (target == null || controlledClient() == null) {
                switching = false
                onResult(false)
                return@launch
            }
            val previousUrl = receiverMediaUrl
            val previousPhase = mutableState.value
            receiverMediaUrl = target.first.url
            mutableReceiverState.value = null
            playback.load(session, target.first, target.second.title, positionMs.coerceAtLeast(0L), autoplay) { phase ->
                if (attempt == generation) {
                    when (phase) {
                        CastPlaybackCoordinator.Phase.PLAYING, CastPlaybackCoordinator.Phase.PAUSED -> {
                            mutableFinishedMovie.value = null
                            consumedCompletion = null
                            mutableMediaId.value = mediaId
                            lastConfirmedCheckpoint = null
                            mutableMovie.value = target.second
                            mutableState.value = Phase.valueOf(phase.name)
                            switching = false
                            refreshReceiverState()
                            onResult(true)
                        }
                        CastPlaybackCoordinator.Phase.FAILED -> {
                            switching = false
                            if (session.remoteMediaClient?.mediaStatus?.mediaInfo?.contentId == previousUrl) {
                                receiverMediaUrl = previousUrl
                                mutableState.value = previousPhase
                                refreshReceiverState()
                            } else stop(Phase.FAILED)
                            onResult(false)
                        }
                        CastPlaybackCoordinator.Phase.DISCONNECTED -> { stop(Phase.DISCONNECTED); onResult(false) }
                        else -> mutableState.value = Phase.valueOf(phase.name)
                    }
                }
            }
        }
    }

    /** Explicit return: resume locally only after the owned receiver acknowledges stop. */
    fun returnToLocal(onResult: (ReceiverState?) -> Unit) {
        mainThread()
        if (navigationPending || switching || returning) { onResult(null); return }
        val client = controlledClient()
        if (client == null) { onResult(null); return }
        refreshReceiverState()
        requestReturn(onResult) { finish ->
            client.stop().setResultCallback { result -> finish(result.status.isSuccess) }
        }
    }

    internal fun requestReturn(
        onResult: (ReceiverState?) -> Unit,
        waitForTimeout: suspend () -> Unit = { delay(10_000L) },
        sendStop: ((Boolean) -> Unit) -> Unit,
    ) {
        mainThread()
        if (disposed || returning || switching || navigationPending) { onResult(null); return }
        val snapshot = mutableReceiverState.value?.let {
            when {
                mutableFinishedMovie.value != null -> it.copy(positionMs = 0, status = ReceiverStatus.PAUSED)
                it.status == ReceiverStatus.PLAYING || it.status == ReceiverStatus.PAUSED -> it
                else -> lastConfirmedCheckpoint?.takeIf { checkpoint -> checkpoint.movie == mutableMovie.value }
                    ?.let { checkpoint -> it.copy(positionMs = checkpoint.positionMs, status = ReceiverStatus.PAUSED) }
            }
        }
        if (snapshot == null) { onResult(null); return }
        val attempt = generation
        returning = true
        var completed = false
        val timeout = scope.launch(start = CoroutineStart.LAZY) {
            waitForTimeout()
            if (!completed && attempt == generation) {
                completed = true
                returning = false
                onResult(null)
            }
        }
        fun finish(success: Boolean) {
            if (completed) return
            completed = true
            timeout.cancel()
            if (attempt != generation || disposed) return
            returning = false
            if (!success) onResult(null) else {
                stop()
                onResult(snapshot)
            }
        }
        timeout.start()
        try {
            sendStop(::finish)
        } catch (failure: RuntimeException) {
            if (completed) throw failure
            finish(false)
        }
    }

    fun stop(finalPhase: Phase = Phase.IDLE) {
        mainThread()
        mutableRecoveryCheckpoint.value = if (finalPhase in setOf(Phase.FAILED, Phase.DISCONNECTED)) {
            lastConfirmedCheckpoint?.takeIf { it.movie == mutableMovie.value }
        } else null
        lastConfirmedCheckpoint = null
        generation++
        missingSince = null
        navigationPending = false
        switching = false
        returning = false
        mutableMediaId.value = null
        mutableMovie.value = null
        mutableFinishedMovie.value = null
        mutableRouteHealth.value = null
        mutableRecovery.value = RecoveryStatus.NONE
        consumedCompletion = null
        receiverSession = null
        receiverMediaUrl = null
        mutableReceiverState.value = null
        connectionWatch?.cancel()
        connectionWatch = null
        bindingTimeout?.cancel()
        bindingTimeout = null
        if (coordinator.isInitialized()) playback.close()
        preparation?.cancel()
        local?.close()
        local = null
        if (binding.isInitialized()) service.close()
        mutableState.value = finalPhase
    }

    override fun close() {
        mainThread()
        if (disposed) return
        disposed = true
        stop()
        scope.cancel()
    }
}
