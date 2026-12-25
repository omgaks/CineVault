package com.sole.cinevault.audiofx

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.sole.cinevault.receiverTransport
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.subtitles.AutoSyncAudioExtractor
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * AudioFxController.kt
 *
 * Phase 0 of the audio-enhancement work: android.media.audiofx, not a
 * custom native DSP engine. This is the framework Android itself has
 * shipped since API 9 (Equalizer/BassBoost/Virtualizer/PresetReverb/
 * LoudnessEnhancer) — free, zero native code, zero third-party licensing
 * to reason about, and it attaches directly to any player's audio session
 * ID rather than needing to sit inside the decode pipeline. It won't match
 * a 32-band native engine's precision, but it's real, it's already on
 * every Android device, and it's honestly verifiable against Android's own
 * documented contract for these classes — unlike a native DSP chain, whose
 * correctness genuinely can't be confirmed without listening on real
 * hardware. If a fuller native engine is built later, this controller and
 * its dashboard can be swapped out or layered underneath it without
 * touching the rest of the player.
 *
 * Effects are tied to ExoPlayer's audioSessionId, NOT to a specific
 * MediaItem or the player instance itself. ExoPlayer can generate a new
 * session id when its internal audio track is recreated (format changes,
 * some device/OS-level audio routing changes) — Player.Listener.
 * onAudioSessionIdChanged is the documented signal for this, so this
 * controller listens for it and rebuilds all five effects against the new
 * session rather than assuming the id is stable for the player's whole
 * lifetime.
 *
 * Sound settings are remembered PER FILE (see bindVideo): each film or
 * episode keeps its own on/off, equaliser, bass, virtualiser, reverb,
 * loudness, compressor, limiter, Auto LUFS and Adaptive Audio choices, and a
 * file never opened before starts with everything off. Named presets and the
 * per-output-device assignments stay app-wide, because they are shortcuts
 * that get applied to whichever file is playing.
 */
/**
 * Coarse output-device categories a preset can be auto-assigned to.
 * Deliberately coarse (4 buckets, not one per AudioDeviceInfo.TYPE_*
 * constant) — "my wired earbuds" and "my other wired earbuds" don't need
 * separate profiles for this to be useful; the categories that actually
 * matter for EQ/FX choice are speaker vs. wired vs. Bluetooth vs. USB.
 */
internal enum class AudioOutputProfile(val label: String) {
    SPEAKER("Speaker"),
    WIRED("Wired Headphones"),
    BLUETOOTH("Bluetooth"),
    USB_DAC("USB / USB-C DAC");

    companion object {
        fun fromDeviceType(type: Int): AudioOutputProfile? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> SPEAKER
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> WIRED
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> BLUETOOTH
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> USB_DAC
            else -> null
        }

        // Bluetooth/USB DACs are the ones worth reacting to first — a
        // person plugging in real headphones almost always wants THAT
        // preset over whatever the speaker was doing; speaker is the
        // fallback once nothing higher-priority remains connected.
        val priorityOrder = listOf(BLUETOOTH, USB_DAC, WIRED, SPEAKER)
    }
}

/**
 * A named, complete snapshot of every tunable value this controller
 * exposes — everything needed to reproduce a sound exactly, bundled so
 * "my gym Bluetooth earbuds preset" is one object, not seven separate
 * prefs someone has to remember to set together.
 */
internal data class AudioFxPreset(
    val name: String,
    val enabled: Boolean,
    val bandLevelsDb: List<Int>,
    val bassBoostStrength: Int,
    val virtualizerStrength: Int,
    val reverbPreset: Short,
    val loudnessGainMillibels: Int,
    val compressorAmount: Int,
    val limiterEnabled: Boolean
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("enabled", enabled)
        put("bandLevelsDb", JSONArray(bandLevelsDb))
        put("bassBoostStrength", bassBoostStrength)
        put("virtualizerStrength", virtualizerStrength)
        put("reverbPreset", reverbPreset.toInt())
        put("loudnessGainMillibels", loudnessGainMillibels)
        put("compressorAmount", compressorAmount)
        put("limiterEnabled", limiterEnabled)
    }

    companion object {
        fun fromJson(json: JSONObject): AudioFxPreset? = runCatching {
            val bandsJson = json.getJSONArray("bandLevelsDb")
            AudioFxPreset(
                name = json.getString("name"),
                enabled = json.getBoolean("enabled"),
                bandLevelsDb = (0 until bandsJson.length()).map { bandsJson.getInt(it) },
                bassBoostStrength = json.getInt("bassBoostStrength"),
                virtualizerStrength = json.getInt("virtualizerStrength"),
                reverbPreset = json.getInt("reverbPreset").toShort(),
                loudnessGainMillibels = json.getInt("loudnessGainMillibels"),
                compressorAmount = json.optInt("compressorAmount", 0),
                limiterEnabled = json.optBoolean("limiterEnabled", false)
            )
        }.getOrNull()
    }
}

internal class AudioFxController(private val context: Context) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    // B12-09: the reverb is the output-mix auxiliary effect fed only by CineVault's own track.
    private var auxReverb: ReverbEffectHandle? = null
    var reverbState by mutableStateOf(ReverbState.OFF)
        private set
    private var loudnessEnhancer: LoudnessEnhancer? = null
    // API 28+ only — a real multi-band-EQ -> multi-band-compressor ->
    // limiter mastering chain, built into Android since Oreo. Null below
    // that, and every setter is a safe no-op in that case (checked at the
    // call site, not left to throw) — an older device just doesn't get
    // this tier, same as any other Build.VERSION-gated feature elsewhere
    // in this app.
    private var dynamicsProcessing: DynamicsProcessing? = null
    // Real-time waveform/FFT capture from the actual audio stream — not
    // simulated bars. API 9+, so no version gate needed here.
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    internal var attachedSessionId by mutableStateOf(0)
        private set
    private var lastPcmMs = 0L
    private var tap: ((ByteArray, ByteArray, Int) -> Unit)? = null

    internal fun pathStatus(): String {
        if (bypassed) return "Audio Studio turned off after output failure. Settings retained."
        val effects = listOfNotNull<android.media.audiofx.AudioEffect>(
            equalizer, bassBoost, virtualizer, loudnessEnhancer,
        ).toMutableList()
        if (Build.VERSION.SDK_INT >= 28) dynamicsProcessing?.let(effects::add)
        val count = effects.count {
            try { it.hasControl() && it.enabled } catch (_: IllegalStateException) { false }
        } + if (reverbState == ReverbState.APPLIED) 1 else 0
        return audioPath(enabled, attachedSessionId, count,
            lastPcmMs > 0 && android.os.SystemClock.elapsedRealtime() - lastPcmMs < 1500)
    }

    // App-wide: named presets and per-output-device assignments only.
    private val prefs: SharedPreferences =
        context.getSharedPreferences("cinevault_audio_fx", Context.MODE_PRIVATE)

    // Per file: every sound setting, keyed by the video's path.
    private val titlePrefs: SharedPreferences =
        com.sole.cinevault.profiles.ProfileStore.prefsFor(context, "cinevault_audio_fx_titles")
    private var boundPath: String? = null
    private var titleKey: String? = null

    private fun fieldKey(field: String) = "$titleKey|$field"
    private fun readBool(field: String) = titleKey != null && titlePrefs.getBoolean(fieldKey(field), false)
    private fun readInt(field: String, default: Int) =
        if (titleKey == null) default else titlePrefs.getInt(fieldKey(field), default)
    private fun putBool(field: String, value: Boolean) {
        if (titleKey != null) titlePrefs.edit().putBoolean(fieldKey(field), value).apply()
    }
    private fun putInt(field: String, value: Int) {
        if (titleKey != null) titlePrefs.edit().putInt(fieldKey(field), value).apply()
    }

    // Exposed for the dashboard to react to without needing its own
    // polling — updated on attach() and whenever a setter below runs.
    var enabled by mutableStateOf(false)
        private set
    var bandLevelsDb by mutableStateOf<List<Int>>(emptyList())
        private set
    var bassBoostStrength by mutableStateOf(0)
        private set
    var virtualizerStrength by mutableStateOf(0)
        private set
    var reverbPreset by mutableStateOf(PresetReverb.PRESET_NONE)
        private set
    var loudnessGainMillibels by mutableStateOf(0)
        private set
    // 0-100 — a single overall "how hard should the compressor squeeze"
    // dial, applied uniformly across all MBC bands. DynamicsProcessing
    // exposes far more (per-band threshold/ratio/attack/release/knee/
    // noise-gate/expander independently), but a per-band mixing-console UI
    // is a different, bigger piece of work than this pass — this dial is
    // the genuinely useful 80% of it: 0 = compressor bypassed (bands left
    // at their device-default thresholds), 100 = aggressive.
    var compressorAmount by mutableStateOf(0)
        private set
    var limiterEnabled by mutableStateOf(false)
        private set
    val dynamicsProcessingAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    // Latest captured waveform (PCM8, unsigned) — updated ~20x/second while
    // a Visualizer is attached and enabled. Dashboard reads this directly;
    // no separate polling loop needed since Compose recomposes on read.
    var waveform: ByteArray by mutableStateOf(ByteArray(0))
        private set
    var fft: ByteArray by mutableStateOf(ByteArray(0))
        private set

    // Populated once an Equalizer exists — the number of bands and each
    // band's center frequency are fixed properties of the device's
    // Equalizer implementation, not something this controller invents.
    var bandCount: Short = 0
        private set
    var bandLevelRangeDb: IntRange = 0..0
        private set
    var bandCenterFreqHz: List<Int> = emptyList()
        private set

    // Adaptive Audio (Beta) — automatically nudges the compressor,
    // limiter, and vocal-presence EQ toward a scene-appropriate target
    // based on real-time analysis of the actual audio, rather than
    // requiring the user to guess and manually switch. See
    // AudioSceneAnalyzer.kt for what "real-time analysis" actually means
    // here and its honest limits.
    //
    // CRITICAL DESIGN RULE: adaptive mode NEVER calls the persisting
    // public setters (setBandLevel/setCompressorAmount/setLimiterEnabled)
    // — doing so would silently overwrite the user's own manually-tuned
    // preference in SharedPreferences every time the scene changes,
    // corrupting what they'd get back the moment they turned adaptive
    // mode off. Instead, live adjustments call the native effect objects
    // directly (equalizer?.setBandLevel, the existing applyCompressor
    // Amount/applyLimiterEnabled private helpers) and are interpolated
    // smoothly toward each scene's target rather than snapped, so a scene
    // change is inaudible-transition, not a jump. Turning adaptive mode
    // off calls restoreManualBaseline(), which re-applies the user's
    // actual persisted values and clears the overlay entirely.
    var adaptiveAudioEnabled: Boolean by mutableStateOf(false)
        private set
    var detectedScene: AudioScene by mutableStateOf(AudioScene.NEUTRAL)
        private set
    var sceneDebugText: String by mutableStateOf("")
        private set

    private val sceneAnalyzer = AudioSceneAnalyzer()
    private var liveVocalBoostDb = 0f
    private var liveCompressorAmount = 0f

    // Named presets and per-output-device auto-assignment. Independent of
    // the effects themselves (a preset is just a bundle of the same values
    // above) and independent of the player — registered once for the
    // controller's whole lifetime via startAutoSwitching(), not re-done
    // per audio session.
    var presets: List<AudioFxPreset> by mutableStateOf(loadPresets())
        private set
    var profileAssignments: Map<AudioOutputProfile, String> by mutableStateOf(loadProfileAssignments())
        private set
    // The profile this controller currently believes is active — a
    // heuristic, not a guaranteed-accurate query of Android's actual
    // routing decision (Android doesn't expose one to a normal app).
    // Updated by the same "newly added device wins, priority order on
    // removal" pattern Google's own Wear OS audio guide uses for this
    // exact purpose. Exposed so the dashboard can show what CineVault
    // thinks is currently plugged in.
    var currentOutputProfile: AudioOutputProfile? by mutableStateOf(null)
        private set

    private var audioManager: AudioManager? = null
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val candidate = addedDevices
                .mapNotNull { AudioOutputProfile.fromDeviceType(it.type) }
                .minByOrNull { AudioOutputProfile.priorityOrder.indexOf(it) }
            if (candidate != null) {
                applyOutputProfile(candidate)
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val removedProfiles = removedDevices.mapNotNull { AudioOutputProfile.fromDeviceType(it.type) }
            val active = currentOutputProfile
            if (active != null && active in removedProfiles) {
                applyOutputProfile(resolveActiveOutputProfile())
            }
        }
    }

    /**
     * Registers the output-device watcher. Call once, independent of
     * attachToPlayer() — this reacts to system-level output changes, not
     * anything tied to a specific playback session. Safe to call multiple
     * times; re-registering the same callback instance is a no-op on
     * Android's side per AudioManager's own documented contract.
     */
    fun startAutoSwitching() {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = manager
        runCatching { manager.registerAudioDeviceCallback(audioDeviceCallback, null) }
        // Only note what is plugged in. A preset is applied when the output CHANGES while a
        // file plays, never just because a file opened, so a new file still starts off.
        currentOutputProfile = resolveActiveOutputProfile()
    }

    fun stopAutoSwitching() {
        audioManager?.let { runCatching { it.unregisterAudioDeviceCallback(audioDeviceCallback) } }
        audioManager = null
    }

    private fun resolveActiveOutputProfile(): AudioOutputProfile? {
        val manager = audioManager ?: return null
        val devices = runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull() ?: return null
        val profiles = devices.mapNotNull { AudioOutputProfile.fromDeviceType(it.type) }
        return AudioOutputProfile.priorityOrder.firstOrNull { it in profiles }
    }

    private fun applyOutputProfile(profile: AudioOutputProfile?) {
        currentOutputProfile = profile
        if (guard.blocked) return
        val presetName = profile?.let { profileAssignments[it] } ?: return
        applyPreset(presetName)
    }

    // Loudness normalization (ReplayGain-style) — see LoudnessAnalyzer.kt
    // for the actual BS.1770 measurement. A stored player reference is
    // needed here specifically because applying the computed gain is
    // two-sided: LoudnessEnhancer (already used elsewhere in this
    // controller) can only ever BOOST, never attenuate — there's no
    // "negative loudness enhancer." A track measured LOUDER than the
    // target needs the opposite: reducing Player.volume. Neither tool
    // alone covers both directions; this controller already touches the
    // player for its audioSessionId, so storing the reference here (set
    // in attachToPlayer, cleared in detachFromPlayer) is the natural place
    // for the other half of that same relationship, not a new one.
    private val guard = EffectGuard()
    var bypassed by mutableStateOf(false)
        private set

    internal fun bypass(reason: String) {
        guard.reject()
        bypassed = true
        enabled = false
        StudioDownmix.requested = false
        putBool(KEY_ENABLED, false)
        com.sole.cinevault.glasses.GlassesTrace.event("Audio FX rollback reason=$reason session=$attachedSessionId")
        // Preserve attenuation, title settings and the selected output. Never reset volume on failure.
        release()
    }

    private var currentPlayer: ExoPlayer? = null
    private val loudnessGate = LoudnessAnalysisGate()
    var loudnessNormalizationEnabled by mutableStateOf(false)
        private set
    var isAnalyzingLoudness by mutableStateOf(false)
        private set
    var lastMeasuredLufs by mutableStateOf<Double?>(null)
        private set
    var lastAppliedGainDb by mutableStateOf<Double?>(null)
        private set
    private var lastAnalyzedVideoPath: String? = null

    val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (currentPlayer?.audioSessionId == audioSessionId) attach(audioSessionId)
        }

        // A file opened with Audio Studio already on can reach the audio output before this
        // controller has bound to it. Catch that once per file when playback is ready.
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) reopenForStereoIfNeeded("ready")
        }
    }

    /** Channels Android's effects will see: stereo once the downmix is active. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun effectChannelCount(): Int =
        if (StudioDownmix.configuredActive || (StudioDownmix.requested &&
                stereoDownmixMatrix(StudioDownmix.lastInputChannels) != null)) 2
        else (currentPlayer?.audioFormat?.channelCount ?: 2).coerceIn(1, 8)

    private var stereoReopenedPath: String? = null

    /**
     * Reopens the audio output once (same position, same play/pause intent) so a multichannel
     * track is folded to stereo before Android's effects run on it. Never while a receiver owns
     * playback, and never twice for the same file, so it cannot loop.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun reopenForStereoIfNeeded(reason: String) {
        val player = currentPlayer ?: return
        val path = boundPath ?: return
        if (!enabled || stereoReopenedPath == path) return
        if (player.playbackState != Player.STATE_READY && player.playbackState != Player.STATE_BUFFERING) return
        if (player.receiverTransport()?.remote == true) return
        if (!needsDownmixReopen(StudioDownmix.requested, StudioDownmix.lastInputChannels,
                StudioDownmix.configuredActive)) return
        stereoReopenedPath = path
        com.sole.cinevault.glasses.GlassesTrace.event(
            "Audio FX stereo reopen reason=$reason channels=${StudioDownmix.lastInputChannels}")
        val position = player.currentPosition.coerceAtLeast(0L)
        try {
            player.stop()
            player.prepare()
            if (player.isCurrentMediaItemSeekable) player.seekTo(position)
        } catch (failure: RuntimeException) {
            bypass("stereo_reopen_${failure.javaClass.simpleName}")
        }
    }

    fun attachToPlayer(player: ExoPlayer) {
        if (currentPlayer !== player) {
            currentPlayer?.let { detachFromPlayer(it) }
            currentPlayer = player
            stereoReopenedPath = null
            player.addListener(playerListener)
        }
        attach(player.audioSessionId)
    }

    fun detachFromPlayer(player: ExoPlayer) {
        player.removeListener(playerListener)
        // Restore normal volume before letting go — a stale attenuation
        // left on the player after this controller stops managing it
        // would silently make the NEXT video (or whatever reuses this
        // player) quieter than it should be, for a reason nothing would
        // explain.
        if (currentPlayer === player) {
            player.volume = 1f
            detachReverb(player)
            currentPlayer = null
            loudnessGate.invalidate()
            isAnalyzingLoudness = false
            release()
        }
    }

    /** Auto LUFS only works while the master "Enabled" switch is on. */
    val loudnessNormalizationActive: Boolean
        get() = enabled && loudnessNormalizationEnabled

    fun updateLoudnessNormalizationEnabled(value: Boolean) {
        loudnessNormalizationEnabled = value
        putBool(KEY_LOUDNESS_NORM_ENABLED, value)
        if (!value) {
            // Same reasoning as detachFromPlayer above — turning this off
            // must actually undo its own effect, not just stop applying
            // new ones.
            currentPlayer?.volume = 1f
            runCatching { loudnessEnhancer?.setTargetGain(loudnessGainMillibels) }
            lastMeasuredLufs = null
            lastAppliedGainDb = null
            lastAnalyzedVideoPath = null
        }
    }

    /**
     * Analyzes ONE representative window of the current video's audio
     * (not the full track — decoding an entire feature film's audio
     * before playback could start would mean minutes of waiting, a real
     * cost this doesn't impose without being asked) and applies the
     * resulting gain. A stated v1 simplification: a single 60-second
     * window starting 3 minutes in (skipping any silent/logo intro most
     * films open with) rather than sampling multiple windows across the
     * runtime and averaging — a real, honest scope choice, not hidden.
     * Results aren't cached per video path yet either; re-opening the
     * same video re-analyzes rather than reusing a stored measurement —
     * a reasonable next enhancement, not built here.
     */
    suspend fun analyzeAndNormalizeLoudnessOnce(videoPath: String, videoDurationMs: Long) {
        if (!enabled || lastAnalyzedVideoPath == videoPath) return
        // A file already measured keeps its result, so re-opening it does not measure again.
        if (boundPath == videoPath && titleKey != null) {
            val measured = titlePrefs.getString(fieldKey(KEY_LUFS_MEASURED), null)?.toDoubleOrNull()
            val gain = titlePrefs.getString(fieldKey(KEY_LUFS_GAIN), null)?.toDoubleOrNull()
            if (measured != null && gain != null) {
                lastMeasuredLufs = measured
                lastAppliedGainDb = gain
                applyLoudnessGain(gain)
                lastAnalyzedVideoPath = videoPath
                return
            }
        }
        analyzeAndNormalizeLoudness(videoPath, videoDurationMs)
        if (lastMeasuredLufs != null) lastAnalyzedVideoPath = videoPath
    }

    suspend fun analyzeAndNormalizeLoudness(videoPath: String, videoDurationMs: Long) {
        val owner = currentPlayer
        val ticket = loudnessGate.begin(videoPath, owner) ?: return
        isAnalyzingLoudness = true
        val startedAt = android.os.SystemClock.elapsedRealtime()
        var outcome = "cancelled"
        try {
            val windowDurationMs = 60_000L
            val startMs = if (videoDurationMs > 240_000L) 180_000L
                else (videoDurationMs / 2 - windowDurationMs / 2).coerceAtLeast(0L)
            val safeDuration = windowDurationMs.coerceAtMost((videoDurationMs - startMs).coerceAtLeast(1000L))
            // B12-07: the extractor opens, seeks and decodes off the main thread; gain is only
            // applied if this is still the request for the same file and the same player.
            val result = runLoudnessAnalysis(
                io = kotlinx.coroutines.Dispatchers.IO,
                compute = kotlinx.coroutines.Dispatchers.Default,
                extract = {
                    AutoSyncAudioExtractor.extractWindow(
                        context = context,
                        filePath = videoPath,
                        trackLanguage = null,
                        startMs = startMs,
                        durationMs = safeDuration,
                        targetSampleRate = LoudnessAnalyzer.analysisSampleRate()
                    )
                },
                measure = { extracted ->
                    LoudnessAnalyzer.analyze(extracted.samples, channelCount = 1)
                        ?.takeIf { it.integratedLufs.isFinite() }
                },
                stillCurrent = { enabled && loudnessGate.isCurrent(ticket, boundPath, currentPlayer) },
                apply = { measured ->
                    lastMeasuredLufs = measured.integratedLufs
                    lastAppliedGainDb = measured.gainDb
                    if (boundPath == videoPath && titleKey != null) {
                        titlePrefs.edit()
                            .putString(fieldKey(KEY_LUFS_MEASURED), measured.integratedLufs.toString())
                            .putString(fieldKey(KEY_LUFS_GAIN), measured.gainDb.toString())
                            .apply()
                    }
                    applyLoudnessGain(measured.gainDb)
                },
            )
            outcome = result.name.lowercase()
        } finally {
            if (loudnessGate.finish(ticket)) isAnalyzingLoudness = false
            com.sole.cinevault.glasses.GlassesTrace.event(
                "loudness analysis outcome=$outcome durationMs=${android.os.SystemClock.elapsedRealtime() - startedAt}")
        }
    }

    private fun applyLoudnessGain(gainDb: Double) {
        if (!enabled) return
        if (gainDb >= 0.0) {
            // Boost: LoudnessEnhancer, same effect this controller already
            // exposes as a manual slider — this just sets it
            // automatically instead of by hand. Doesn't touch the user's
            // own manually-set loudnessGainMillibels/prefs value; this is
            // a live application on top, matching how Adaptive Audio
            // never overwrites the user's own saved settings either.
            currentPlayer?.volume = 1f
            runCatching { loudnessEnhancer?.setTargetGain((gainDb * 100).toInt()) }
        } else {
            // Attenuate: Player.volume, the only tool here that can
            // reduce output below the source's own level.
            runCatching { loudnessEnhancer?.setTargetGain(0) }
            val linear = LoudnessAnalyzer.dbToLinear(gainDb).coerceIn(0f, 1f)
            currentPlayer?.volume = linear
        }
    }

    private fun attach(audioSessionId: Int) {
        if (!guard.canAttach(enabled, audioSessionId)) return release()
        when (sessionAction(attachedSessionId, audioSessionId)) {
            SessionAction.KEEP -> return
            SessionAction.RELEASE -> return release()
            SessionAction.BIND -> release()
        }
        guard.initialize({ configureSession(audioSessionId) }, ::bypass)
    }

    private fun configureSession(audioSessionId: Int) {
        attachedSessionId = audioSessionId

        // Captured into a local BEFORE any .apply{} below: every one of
        // these effect classes (Equalizer/BassBoost/Virtualizer/
        // PresetReverb/LoudnessEnhancer) inherits AudioEffect.getEnabled(),
        // which Kotlin synthesizes into its own "enabled" property. Inside
        // an .apply{} block, that receiver-scoped "enabled" is CLOSER than
        // this controller's own "enabled" field of the same name, so a
        // bare `setEnabled(enabled)` call inside those blocks would
        // silently resolve to the effect's own freshly-constructed state
        // (false) instead of the user's actual persisted preference —
        // caught and fixed before shipping, not after.
        val shouldEnable = enabled

        // Priority 0 — this app doesn't need to outrank another app's
        // effects on the same session, which normally only happens with
        // system-level audio effect apps anyway.
        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        equalizer?.apply {
            bandCount = numberOfBands
            val range = bandLevelRange
            bandLevelRangeDb = (range[0] / 100)..(range[1] / 100)
            bandCenterFreqHz = (0 until numberOfBands).map { getCenterFreq(it.toShort()) / 1000 }
            // Reconcile persisted levels with this device's actual band
            // count — a value saved on a device with a different band
            // count (or before any bands existed) shouldn't crash or
            // silently drop bands; pad/truncate to what's real here.
            val reconciled = (0 until numberOfBands).map { i -> bandLevelsDb.getOrElse(i) { 0 } }
            bandLevelsDb = reconciled
            check(setEnabled(shouldEnable) == 0)
            reconciled.forEachIndexed { index, db ->
                runCatching { setBandLevel(index.toShort(), (db * 100).toShort()) }
            }
        }

        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        bassBoost?.apply {
            check(setEnabled(shouldEnable) == 0)
            runCatching { setStrength(bassBoostStrength.toShort()) }
        }

        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        virtualizer?.apply {
            check(setEnabled(shouldEnable) == 0)
            runCatching { setStrength(virtualizerStrength.toShort()) }
        }

        applyReverb()

        loudnessEnhancer = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        loudnessEnhancer?.apply {
            check(setEnabled(shouldEnable) == 0)
            runCatching { setTargetGain(loudnessGainMillibels) }
        }

        if (dynamicsProcessingAvailable) {
            // Configure every channel the track really carries. A 1-channel config on a
            // stereo or 5.1 session left the other channels unprocessed or rejected.
            val channels = effectChannelCount()
            val dp = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    channels,
                    false, 0,
                    true, 6,
                    false, 0,
                    true,
                ).build()
                DynamicsProcessing(0, audioSessionId, config)
            }.getOrNull()
            dynamicsProcessing = dp
            if (dp != null) {
                dynamicsChannels = channels
                check(dp.setEnabled(shouldEnable) == 0)
                applyCompressorAmount(dp, compressorAmount)
                applyLimiterEnabled(dp, limiterEnabled)
            }
        }

        // Spectrum + scene detection read the player's own decoded audio (PcmTap),
        // so no microphone permission is involved. Only listens while effects are on.
        setTapListening(shouldEnable)
    }

    // Reads the device's actual default MBC band configuration (however
    // many bands that is — never assumed) and scales each band's
    // threshold/ratio between "no compression" (amount=0) and "noticeably
    // squeezed" (amount=100). Band indices are probed defensively rather
    // than trusting an assumed band-count getter, since getting that
    // wrong would silently skip real bands rather than crash — safer to
    // over-probe a few extra indices and let a failed one just fall
    // through runCatching.
    private fun applyCompressorAmount(dp: DynamicsProcessing, amount: Int) {
        val clamped = amount.coerceIn(0, 100)
        val fraction = clamped / 100f
        // 0dB (bypassed) down to -30dB at amount=100 — a musically
        // reasonable range, not an arbitrary number.
        val thresholdDb = -30f * fraction
        // 1:1 (no compression) up to 4:1 at amount=100 — gentle-to-
        // noticeable, not a brick-wall setting.
        val ratio = 1f + 3f * fraction
        // Every channel, or the right channel stays uncompressed and the image leans left.
        for (channel in 0 until dynamicsChannels) {
            for (band in 0..5) {
                runCatching {
                    val mbcBand = dp.getMbcBandByChannelIndex(channel, band) ?: return@runCatching
                    mbcBand.threshold = thresholdDb
                    mbcBand.ratio = ratio
                    dp.setMbcBandByChannelIndex(channel, band, mbcBand)
                }
            }
        }
    }

    private fun applyLimiterEnabled(dp: DynamicsProcessing, isOn: Boolean) {
        for (channel in 0 until dynamicsChannels) {
            runCatching {
                val limiter = dp.getLimiterByChannelIndex(channel) ?: return@runCatching
                limiter.isEnabled = isOn
                dp.setLimiterByChannelIndex(channel, limiter)
            }
        }
    }

    /** Channels the live DynamicsProcessing was built for (recorded, not queried: API 28). */
    private var dynamicsChannels = 1


    fun updateAdaptiveAudioEnabled(value: Boolean) {
        adaptiveAudioEnabled = value
        putBool(KEY_ADAPTIVE_ENABLED, value)
        if (!value) {
            restoreManualBaseline()
        }
    }

    // Called after every FFT/waveform capture — cheap (a handful of float
    // comparisons and, when adaptive mode is on, a small interpolation
    // step), never doing real work on every single capture beyond that.
    private fun onSceneAnalysisUpdated() {
        detectedScene = sceneAnalyzer.currentScene
        sceneDebugText = sceneAnalyzer.debugSnapshot()
        if (adaptiveAudioEnabled) {
            applyAdaptiveStep(detectedScene)
        }
    }

    // Target adjustments per scene — deltas/overrides layered on TOP of
    // the user's own manual baseline, not a replacement for it. Values
    // are a reasoned starting point (see AudioSceneAnalyzer.kt's own doc
    // comment on why these can't be verified without real content), kept
    // here as named locals rather than scattered magic numbers so they're
    // easy to find and retune together.
    private fun applyAdaptiveStep(scene: AudioScene) {
        val (targetVocalBoostDb, targetCompressorAmount, targetLimiterOn) = when (scene) {
            AudioScene.DIALOGUE -> Triple(4f, 35f, true)
            AudioScene.ACTION -> Triple(0f, 55f, true)
            AudioScene.MUSIC -> Triple(0f, 10f, false)
            // Neutral/unclear — ease back toward the user's own manual
            // baseline rather than holding onto whatever scene was
            // detected last.
            AudioScene.NEUTRAL -> Triple(0f, compressorAmount.toFloat(), limiterEnabled)
        }

        // Interpolate a fraction of the remaining distance each update
        // (~10Hz capture rate) rather than snapping — converges to the
        // target in well under a second, smoothly, with no audible jump
        // at a scene-change boundary.
        liveVocalBoostDb += INTERPOLATION_STEP * (targetVocalBoostDb - liveVocalBoostDb)
        liveCompressorAmount += INTERPOLATION_STEP * (targetCompressorAmount - liveCompressorAmount)

        applyLiveVocalBoost(liveVocalBoostDb.toInt())
        dynamicsProcessing?.let { dp ->
            applyCompressorAmount(dp, liveCompressorAmount.toInt().coerceIn(0, 100))
            applyLimiterEnabled(dp, targetLimiterOn)
        }
    }

    // Applies a temporary delta directly to whichever Equalizer bands
    // fall in the vocal-presence range, on top of the user's own
    // persisted band levels — NEVER writes to bandLevelsDb or
    // SharedPreferences. This is the one place in this whole controller
    // that intentionally bypasses the normal setBandLevel() path, exactly
    // because this adjustment must stay invisible to persistence.
    private fun applyLiveVocalBoost(deltaDb: Int) {
        val eq = equalizer ?: return
        bandCenterFreqHz.forEachIndexed { index, freqHz ->
            if (freqHz in AudioSceneAnalyzer.VOCAL_BAND_LOW_HZ..AudioSceneAnalyzer.VOCAL_BAND_HIGH_HZ) {
                val baseline = bandLevelsDb.getOrElse(index) { 0 }
                val adjusted = (baseline + deltaDb).coerceIn(bandLevelRangeDb.first, bandLevelRangeDb.last)
                runCatching { eq.setBandLevel(index.toShort(), (adjusted * 100).toShort()) }
            }
        }
    }

    // Undoes any live adaptive overlay by re-applying the user's actual
    // persisted values through the same private helpers used at attach()
    // time — the effects end up in exactly the state they'd be in if
    // adaptive mode had never touched them.
    private fun restoreManualBaseline() {
        liveVocalBoostDb = 0f
        liveCompressorAmount = compressorAmount.toFloat()
        applyLiveVocalBoost(0)
        dynamicsProcessing?.let { dp ->
            applyCompressorAmount(dp, compressorAmount)
            applyLimiterEnabled(dp, limiterEnabled)
        }
    }

    private fun setTapListening(on: Boolean) {
        if (!on || attachedSessionId <= 0) {
            if (PcmTap.listener === tap) PcmTap.listener = null
            tap = null
            lastPcmMs = 0L
            return
        }
        val session = attachedSessionId
        tap = { wave, fftBytes, sampleRateHz ->
            mainHandler.post {
                if (attachedSessionId != session || !enabled) return@post
                lastPcmMs = android.os.SystemClock.elapsedRealtime()
                waveform = wave
                fft = fftBytes
                sceneAnalyzer.analyzeWaveform(wave)
                sceneAnalyzer.analyzeFft(fftBytes, sampleRateHz)
                onSceneAnalysisUpdated()
            }
        }
        PcmTap.listener = tap
    }

    fun release() {
        attachedSessionId = 0
        setTapListening(false)
        fun dispose(effect: android.media.audiofx.AudioEffect?) {
            try { effect?.release() } catch (failure: RuntimeException) {
                com.sole.cinevault.glasses.GlassesTrace.event("FX release failed type=${failure.javaClass.simpleName}")
            }
        }
        dispose(equalizer); equalizer = null
        dispose(bassBoost); bassBoost = null
        dispose(virtualizer); virtualizer = null
        detachReverb(currentPlayer)
        dispose(loudnessEnhancer); loudnessEnhancer = null
        if (Build.VERSION.SDK_INT >= 28) { dispose(dynamicsProcessing); dynamicsProcessing = null }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun updateEnabled(value: Boolean) {
        com.sole.cinevault.glasses.GlassesTrace.event("audio enabled=$value")
        updateEnabled(value, fromUser = true)
    }

    /**
     * [fromUser] is false when a file's saved state is restored: that file's audio output is
     * still being created, so it already starts with the right layout and needs no reopen.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun updateEnabled(value: Boolean, fromUser: Boolean) {
        if (value) {
            guard.reset()
            bypassed = false
        }
        enabled = value
        putBool(KEY_ENABLED, value)
        // Stereo stays in place after turning off until the file reopens: reopening the
        // output just to restore surround would interrupt the film a second time.
        StudioDownmix.requested = value
        if (value) currentPlayer?.let { attach(it.audioSessionId) } else release()
        if (value && fromUser) reopenForStereoIfNeeded("enabled")
        if (!value) {
            // Master off means master off: undo the automatic loudness change too.
            currentPlayer?.volume = 1f
            lastMeasuredLufs = null
            lastAppliedGainDb = null
            lastAnalyzedVideoPath = null
        }
    }

    fun setBandLevel(bandIndex: Int, db: Int) {
        val clamped = db.coerceIn(bandLevelRangeDb.first, bandLevelRangeDb.last)
        val updated = bandLevelsDb.toMutableList()
        if (bandIndex !in updated.indices) return
        updated[bandIndex] = clamped
        bandLevelsDb = updated
        runCatching { equalizer?.setBandLevel(bandIndex.toShort(), (clamped * 100).toShort()) }
        saveBandLevels(updated)
    }

    fun updateBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        bassBoostStrength = clamped
        runCatching { bassBoost?.setStrength(clamped.toShort()) }
        putInt(KEY_BASS_STRENGTH, clamped)
    }

    fun updateVirtualizerStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        virtualizerStrength = clamped
        runCatching { virtualizer?.setStrength(clamped.toShort()) }
        putInt(KEY_VIRTUALIZER_STRENGTH, clamped)
    }

    fun updateReverbPreset(preset: Short) {
        reverbPreset = preset
        putInt(KEY_REVERB_PRESET, preset.toInt())
        if (attachedSessionId != 0) applyReverb()
    }

    /**
     * B12-09: (re)decides the reverb for the attached player: create the output-mix effect only
     * when a preset is wanted, take it only if CineVault has control, read the preset back, and
     * attach or zero this player's send. Nothing outside CineVault's track is changed.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun applyReverb() {
        val wanted = enabled && reverbPreset != PresetReverb.PRESET_NONE
        if (wanted && auxReverb == null) auxReverb = OutputMixReverb.create()
        val decision = ReverbRouting.decide(auxReverb, reverbPreset, enabled)
        val player = currentPlayer
        when (val send = decision.send) {
            is ReverbSend.Attach -> runCatching {
                player?.setAuxEffectInfo(androidx.media3.common.AuxEffectInfo(send.effectId, send.sendLevel))
            }
            ReverbSend.Detach -> detachReverb(player, release = !wanted || decision.state != ReverbState.APPLIED)
        }
        if (decision.state != reverbState || decision.state != ReverbState.OFF) {
            com.sole.cinevault.glasses.GlassesTrace.event("reverb state=${decision.state} preset=$reverbPreset")
        }
        reverbState = decision.state
    }

    /** Zero send for [player] and release the instance CineVault created (never another app's). */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun detachReverb(player: ExoPlayer?, release: Boolean = true) {
        runCatching {
            player?.setAuxEffectInfo(androidx.media3.common.AuxEffectInfo(androidx.media3.common.AuxEffectInfo.NO_AUX_EFFECT_ID, 0f))
        }
        if (release) {
            runCatching { auxReverb?.release() }
            auxReverb = null
            if (reverbState == ReverbState.APPLIED) reverbState = ReverbState.OFF
        }
    }

    fun setLoudnessGain(millibels: Int) {
        // LoudnessEnhancer's useful range is device/content dependent —
        // Android doesn't expose a queryable min/max the way Equalizer
        // does. 0–2000mB (0–20dB) is the commonly used safe UI range in
        // apps that expose this effect; clamped here rather than trusting
        // whatever the caller passes.
        val clamped = millibels.coerceIn(0, 2000)
        loudnessGainMillibels = clamped
        runCatching { loudnessEnhancer?.setTargetGain(clamped) }
        putInt(KEY_LOUDNESS_MB, clamped)
    }

    fun updateCompressorAmount(amount: Int) {
        val clamped = amount.coerceIn(0, 100)
        compressorAmount = clamped
        dynamicsProcessing?.let { applyCompressorAmount(it, clamped) }
        putInt(KEY_COMPRESSOR_AMOUNT, clamped)
    }

    fun updateLimiterEnabled(isOn: Boolean) {
        limiterEnabled = isOn
        dynamicsProcessing?.let { applyLimiterEnabled(it, isOn) }
        putBool(KEY_LIMITER_ENABLED, isOn)
    }

    fun resetAll() {
        com.sole.cinevault.glasses.GlassesTrace.event("audio reset all")
        updateAdaptiveAudioEnabled(false)
        updateLoudnessNormalizationEnabled(false)
        updateEnabled(false)
        bandLevelsDb.indices.forEach { setBandLevel(it, 0) }
        updateBassBoostStrength(0)
        updateVirtualizerStrength(0)
        updateReverbPreset(PresetReverb.PRESET_NONE)
        setLoudnessGain(0)
        updateCompressorAmount(0)
        updateLimiterEnabled(false)
    }

    /**
     * Captures every current value into a named preset. Overwrites any
     * existing preset with the same name (so re-saving under the same
     * name updates it, matching how "save" is expected to behave
     * everywhere else) rather than creating a duplicate.
     */
    fun saveCurrentAsPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val preset = AudioFxPreset(
            name = trimmed,
            enabled = enabled,
            bandLevelsDb = bandLevelsDb,
            bassBoostStrength = bassBoostStrength,
            virtualizerStrength = virtualizerStrength,
            reverbPreset = reverbPreset,
            loudnessGainMillibels = loudnessGainMillibels,
            compressorAmount = compressorAmount,
            limiterEnabled = limiterEnabled
        )
        val updated = presets.filterNot { it.name == trimmed } + preset
        presets = updated
        savePresets(updated)
    }

    /**
     * Applies every value from a saved preset via the SAME individual
     * setters used everywhere else in this controller — reuses all
     * existing clamping/persistence/effect-push logic rather than
     * duplicating it, so a loaded preset is indistinguishable from
     * someone manually setting each slider to those values.
     */
    fun applyPreset(name: String) {
        val preset = presets.firstOrNull { it.name == name } ?: return
        updateEnabled(preset.enabled)
        preset.bandLevelsDb.forEachIndexed { index, db -> setBandLevel(index, db) }
        updateBassBoostStrength(preset.bassBoostStrength)
        updateVirtualizerStrength(preset.virtualizerStrength)
        updateReverbPreset(preset.reverbPreset)
        setLoudnessGain(preset.loudnessGainMillibels)
        updateCompressorAmount(preset.compressorAmount)
        updateLimiterEnabled(preset.limiterEnabled)
    }

    fun deletePreset(name: String) {
        val updated = presets.filterNot { it.name == name }
        presets = updated
        savePresets(updated)
        // A deleted preset can't stay assigned to an output profile —
        // clear any assignment pointing at it rather than leaving a
        // dangling reference that silently does nothing next time that
        // output connects.
        if (profileAssignments.containsValue(name)) {
            val updatedAssignments = profileAssignments.filterValues { it != name }
            profileAssignments = updatedAssignments
            saveProfileAssignments(updatedAssignments)
        }
    }

    fun assignPresetToProfile(profile: AudioOutputProfile, presetName: String?) {
        val updated = if (presetName == null) {
            profileAssignments - profile
        } else {
            profileAssignments + (profile to presetName)
        }
        profileAssignments = updated
        saveProfileAssignments(updated)
    }

    private fun loadBandLevels(): List<Int> {
        val raw = if (titleKey == null) null else titlePrefs.getString(fieldKey(KEY_BAND_LEVELS), null)
        if (raw == null) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getInt(it) }
        }.getOrDefault(emptyList())
    }

    private fun saveBandLevels(levels: List<Int>) {
        if (titleKey == null) return
        val array = JSONArray()
        levels.forEach { array.put(it) }
        titlePrefs.edit().putString(fieldKey(KEY_BAND_LEVELS), array.toString()).apply()
    }

    /**
     * Switches the controller to this file's own sound settings. A file never opened before
     * has none saved, so everything comes up off. Called whenever the playing file changes.
     */
    fun bindVideo(path: String) {
        if (path == boundPath) return
        guard.reset()
        bypassed = false
        boundPath = path
        stereoReopenedPath = null
        titleKey = soundTitleKey(path)
        lastMeasuredLufs = null
        lastAppliedGainDb = null
        lastAnalyzedVideoPath = null
        loudnessGate.invalidate()
        isAnalyzingLoudness = false
        currentPlayer?.volume = 1f

        enabled = readBool(KEY_ENABLED)
        val saved = loadBandLevels()
        bandLevelsDb = if (bandCount > 0) (0 until bandCount.toInt()).map { saved.getOrElse(it) { 0 } } else saved
        bassBoostStrength = readInt(KEY_BASS_STRENGTH, 0)
        virtualizerStrength = readInt(KEY_VIRTUALIZER_STRENGTH, 0)
        reverbPreset = readInt(KEY_REVERB_PRESET, PresetReverb.PRESET_NONE.toInt()).toShort()
        loudnessGainMillibels = readInt(KEY_LOUDNESS_MB, 0)
        compressorAmount = readInt(KEY_COMPRESSOR_AMOUNT, 0)
        limiterEnabled = readBool(KEY_LIMITER_ENABLED)
        loudnessNormalizationEnabled = readBool(KEY_LOUDNESS_NORM_ENABLED)
        adaptiveAudioEnabled = readBool(KEY_ADAPTIVE_ENABLED)
        pushStateToEffects()
    }

    /** Writes the current values into the live effects (used when the file changes). */
    private fun pushStateToEffects() {
        updateEnabled(enabled, fromUser = false)
        equalizer?.let { eq ->
            bandLevelsDb.forEachIndexed { index, db ->
                runCatching { eq.setBandLevel(index.toShort(), (db * 100).toShort()) }
            }
        }
        runCatching { bassBoost?.setStrength(bassBoostStrength.toShort()) }
        runCatching { virtualizer?.setStrength(virtualizerStrength.toShort()) }
        if (attachedSessionId != 0) applyReverb()
        runCatching { loudnessEnhancer?.setTargetGain(loudnessGainMillibels) }
        restoreManualBaseline()
    }

    private fun loadPresets(): List<AudioFxPreset> {
        val raw = prefs.getString(KEY_PRESETS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { AudioFxPreset.fromJson(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    private fun savePresets(list: List<AudioFxPreset>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_PRESETS, array.toString()).apply()
    }

    private fun loadProfileAssignments(): Map<AudioOutputProfile, String> {
        val raw = prefs.getString(KEY_PROFILE_ASSIGNMENTS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            AudioOutputProfile.entries.mapNotNull { profile ->
                val presetName = obj.optString(profile.name, "").ifBlank { null }
                presetName?.let { profile to it }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun saveProfileAssignments(map: Map<AudioOutputProfile, String>) {
        val obj = JSONObject()
        map.forEach { (profile, presetName) -> obj.put(profile.name, presetName) }
        prefs.edit().putString(KEY_PROFILE_ASSIGNMENTS, obj.toString()).apply()
    }

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_BAND_LEVELS = "band_levels_db"
        private const val KEY_BASS_STRENGTH = "bass_strength"
        private const val KEY_VIRTUALIZER_STRENGTH = "virtualizer_strength"
        private const val KEY_REVERB_PRESET = "reverb_preset"
        private const val KEY_LOUDNESS_MB = "loudness_millibels"
        private const val KEY_COMPRESSOR_AMOUNT = "compressor_amount"
        private const val KEY_LIMITER_ENABLED = "limiter_enabled"
        private const val KEY_LOUDNESS_NORM_ENABLED = "loudness_normalization_enabled"
        private const val KEY_LUFS_MEASURED = "lufs_measured"
        private const val KEY_LUFS_GAIN = "lufs_gain_db"
        private const val KEY_PRESETS = "presets"
        private const val KEY_PROFILE_ASSIGNMENTS = "profile_assignments"
        private const val KEY_ADAPTIVE_ENABLED = "adaptive_audio_enabled"

        // Fraction of the remaining distance to the scene target covered
        // per analysis update (~10Hz) — 0.2 converges in well under a
        // second. Higher = snappier scene response but more audible
        // transition; lower = smoother but slower to react. A reasonable
        // starting point, same tuning caveat as everything in
        // AudioSceneAnalyzer.kt.
        private const val INTERPOLATION_STEP = 0.2f

        // Standard Android PresetReverb values (android.media.audiofx.
        // PresetReverb) — named here so the dashboard doesn't need its own
        // copy of these constants.
        val REVERB_PRESETS: List<Pair<Short, String>> = listOf(
            PresetReverb.PRESET_NONE to "None",
            PresetReverb.PRESET_SMALLROOM to "Small Room",
            PresetReverb.PRESET_MEDIUMROOM to "Medium Room",
            PresetReverb.PRESET_LARGEROOM to "Large Room",
            PresetReverb.PRESET_MEDIUMHALL to "Medium Hall",
            PresetReverb.PRESET_LARGEHALL to "Large Hall",
            PresetReverb.PRESET_PLATE to "Plate"
        )
    }
}

/** The per-film key the sound settings are stored under. */
internal fun soundTitleKey(path: String): String = "t" + path.hashCode().toString(16)
