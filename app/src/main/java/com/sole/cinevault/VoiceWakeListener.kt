package com.sole.cinevault

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File

private const val SAMPLE_RATE = 16000
private const val WINDOW_SAMPLES = 512
private const val WINDOW_MS = 32
private const val PRE_ROLL_WINDOWS = 16          // about half a second of audio before speech starts
private const val COOLDOWN_MS = 2000L
private const val RECENT_WINDOWS = 190           // about 6 seconds
private const val WAKE_SNAPSHOT_WINDOWS = 80     // about 2.5 seconds, for a normal wake hit
private const val CHECK_MIN_MS = 1600            // open time, hangover included
private const val CHECK_MAX_MS = 6000
private const val CHECK_COOLDOWN_MS = 4000L
private const val MODEL_FOLDER = "voice_kws_v1"
private val wakeFiles = listOf(
    WakeFile("decoder.int8.onnx", 277985L, "e40ff43297abe815e8898494c17e71bba2152d9d40fa3eb803f75d0f7533329a"),
    WakeFile("encoder.int8.onnx", 4807159L, "1e721676515bcd42a186979733981213c66c80db680e1cc582dfedf3be76e678"),
    WakeFile("joiner.int8.onnx", 163380L, "eae9da0c7e1e6c6a3f4cc42d167899c388f6c6701b94cb96320e4f55df79624c"),
    WakeFile("keywords.txt", 30L, "fe295556ec2611ceb6b0b091db65217e2ca8c8ff675fce418ac7b70146eae3cd"),
    WakeFile("tokens.txt", 5006L, "fd2ded4050a55d2b1578870ba8697d02371980217806b7558bd0a5cc60f3ba53"),
)
private data class WakeFile(val name: String, val size: Long, val sha: String)

@Synchronized
private fun prepareModelFolder(context: Context): File {
    val dir = File(context.filesDir, MODEL_FOLDER)
    check(dir.isDirectory || dir.mkdirs()) { "Cannot open wake model storage" }
    for (asset in wakeFiles) {
        val out = File(dir, asset.name)
        if (!com.sole.cinevault.subtitles.matchesSpeechFile(out, asset.size, asset.sha)) {
            context.assets.open("kws/${asset.name}").use {
                com.sole.cinevault.subtitles.installSpeechFile(out, it, asset.size, asset.sha, {}, {})
            }
        }
    }
    return dir
}

internal fun openWakeSpotter(context: Context): KeywordSpotter {
    val dir = prepareModelFolder(context)
    fun path(n: String) = File(dir, n).absolutePath
    return KeywordSpotter(
        assetManager = null,
        config = KeywordSpotterConfig(
            featConfig = FeatureConfig(),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = path("encoder.int8.onnx"),
                    decoder = path("decoder.int8.onnx"),
                    joiner = path("joiner.int8.onnx")
                ),
                tokens = path("tokens.txt"),
                numThreads = 1,
                provider = "cpu",
                modelType = "zipformer2"
            ),
            maxActivePaths = 4,
            keywordsFile = path("keywords.txt"),
            keywordsScore = 2.0f,
            keywordsThreshold = 0.1f,
            numTrailingBlanks = 1
        )
    )
}

/**
 * Listens for the wake phrases on one background thread. Speech detection gates
 * the work: when nobody is speaking the wake-word model is not run at all.
 * Audio is only analysed on this device and is never stored or sent anywhere.
 */
internal class VoiceWakeListener(
    private val context: Context,
    private val phraseIds: () -> Set<String>,
    private val onWake: (VoiceWakePhrase?, String) -> Unit,
    private val onStatus: (listening: Boolean, error: String?) -> Unit,
    /** The detector stayed silent but a short phrase was spoken: ask the speech model to check it. */
    private val onSpeechCheck: () -> Unit = {}
) {
    @Volatile private var running = false
    @Volatile private var thread: Thread? = null
    private val lock = Any()

    private fun ownsMicrophone() = running && Thread.currentThread() === thread

    fun start() {
        synchronized(lock) {
            if (running) return
            running = true
            val previous = thread
            thread = Thread({
                try {
                    // A previous read/decode can outlive a stop request. Never run two listeners.
                    previous?.join()
                    if (ownsMicrophone()) loop()
                } finally {
                    synchronized(lock) {
                        if (thread === Thread.currentThread()) {
                            running = false
                            thread = null
                        }
                    }
                }
            }, "voice-wake").also { it.isDaemon = true; it.start() }
        }
    }

    fun stop() {
        synchronized(lock) { running = false }
    }

    // The microphone permission is checked by VoiceWakeHost before start() is ever called.
    @SuppressLint("MissingPermission")
    private fun loop() {
        var record: AudioRecord? = null
        var spotter: KeywordSpotter? = null
        var vad: Vad? = null
        var stream: OnlineStream? = null
        try {
            check(DeviceCapabilities.speechAvailable) { "Offline voice unavailable. Use manual controls." }
            spotter = openWakeSpotter(context)
            vad = Vad(
                assetManager = context.assets,
                config = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = "silero_vad.onnx",
                        threshold = 0.5f,
                        minSilenceDuration = 0.25f,
                        minSpeechDuration = 0.1f,
                        windowSize = WINDOW_SAMPLES
                    ),
                    sampleRate = SAMPLE_RATE,
                    numThreads = 1,
                    provider = "cpu"
                )
            )

            val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuffer <= 0) throw IllegalStateException("This phone could not open its microphone")
            if (!ownsMicrophone()) return
            record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, WINDOW_SAMPLES * 2 * 8)
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) throw IllegalStateException("The microphone is busy or not allowed")
            record.startRecording()
            onStatus(true, null)

            val gate = VoiceGate()
            val preRoll = ArrayDeque<FloatArray>()
            val recent = ArrayDeque<FloatArray>()      // about 2.5 s of the latest sound, for the speech check
            val shorts = ShortArray(WINDOW_SAMPLES)
            val stats = VoiceRuntime.stats
            val autoGain = VoiceAutoGain()
            var wasOpen = false
            var lastWakeAt = 0L
            var lastCheckAt = 0L
            var segmentMs = 0
            var firedInSegment = false

            while (ownsMicrophone()) {
                var read = 0
                while (read < WINDOW_SAMPLES && ownsMicrophone()) {
                    val n = record.read(shorts, read, WINDOW_SAMPLES - read)
                    if (n <= 0) throw IllegalStateException("The microphone stopped responding")
                    read += n
                }
                if (read < WINDOW_SAMPLES || !ownsMicrophone()) break
                var windowPeak = 0f
                for (i in 0 until WINDOW_SAMPLES) { val a = kotlin.math.abs(shorts[i] / 32768f); if (a > windowPeak) windowPeak = a }
                stats.addPeak(windowPeak)
                VoiceRuntime.wakeLevel = windowPeak.coerceIn(0f, 1f)
                val gain = autoGain.gainFor(windowPeak)
                val window = FloatArray(WINDOW_SAMPLES) { (shorts[it] / 32768f * gain).coerceIn(-1f, 1f) }
                recent.addLast(window)
                while (recent.size > RECENT_WINDOWS) recent.removeFirst()

                val tStart = System.nanoTime()
                val probability = vad.compute(window)
                val open = gate.update(probability, WINDOW_MS)
                VoiceRuntime.wakeSpeech = open
                stats.addListened(WINDOW_MS)

                if (!open) {
                    if (wasOpen) {
                        stream?.release(); stream = null
                        // Fallback: a short phrase ended and the detector said nothing. Let the
                        // speech model check whether it began with the wake phrase.
                        val nowMs = System.currentTimeMillis()
                        val checkable = !firedInSegment && segmentMs in CHECK_MIN_MS..CHECK_MAX_MS &&
                            nowMs - lastCheckAt >= CHECK_COOLDOWN_MS && nowMs - lastWakeAt >= COOLDOWN_MS
                        if (checkable && !VoiceTranscriber.isReady(context)) stats.addSkipped()
                        if (checkable && VoiceTranscriber.isReady(context)) {
                            lastCheckAt = nowMs
                            val take = minOf(recent.size, segmentMs / WINDOW_MS + PRE_ROLL_WINDOWS)
                            val windows = recent.toList().takeLast(take)
                            val snap = FloatArray(windows.size * WINDOW_SAMPLES)
                            windows.forEachIndexed { i, w -> System.arraycopy(w, 0, snap, i * WINDOW_SAMPLES, WINDOW_SAMPLES) }
                            VoiceRuntime.wakeAudio = snap
                            if (ownsMicrophone()) onSpeechCheck()
                        }
                    }
                    segmentMs = 0
                    firedInSegment = false
                    wasOpen = false
                    preRoll.addLast(window)
                    while (preRoll.size > PRE_ROLL_WINDOWS) preRoll.removeFirst()
                    stats.addProcessing(System.nanoTime() - tStart)
                    continue
                }

                stats.addGated(WINDOW_MS)
                segmentMs += WINDOW_MS
                if (!wasOpen) {
                    // Speech just began: start a fresh stream with the phrases ticked right now,
                    // and give it the half second before, so the start of "Hey" is not lost.
                    val keywords = wakeKeywordLines(phraseIds())
                    stream?.release()
                    val fresh = spotter.createStream(keywords)
                    stream = fresh
                    preRoll.forEach { fresh.acceptWaveform(it, SAMPLE_RATE) }
                    preRoll.clear()
                    wasOpen = true
                }
                val s = stream!!
                s.acceptWaveform(window, SAMPLE_RATE)
                while (ownsMicrophone() && spotter.isReady(s)) {
                    spotter.decode(s)
                    val result = spotter.getResult(s)
                    if (ownsMicrophone() && result.keyword.isNotEmpty()) {
                        spotter.reset(s)
                        val now = System.currentTimeMillis()
                        if (now - lastWakeAt >= COOLDOWN_MS) {
                            lastWakeAt = now
                            firedInSegment = true
                            val phrase = phraseForKeywordName(result.keyword)
                            if (phrase != null) stats.addHear(phrase.id)
                            val last = recent.toList().takeLast(WAKE_SNAPSHOT_WINDOWS)
                            val snapshot = FloatArray(last.size * WINDOW_SAMPLES)
                            last.forEachIndexed { i, w -> System.arraycopy(w, 0, snapshot, i * WINDOW_SAMPLES, WINDOW_SAMPLES) }
                            VoiceRuntime.wakeAudio = snapshot
                            onWake(phrase, result.keyword)
                        }
                    }
                }
                stats.addProcessing(System.nanoTime() - tStart)
            }
        } catch (t: Throwable) {
            onStatus(false, t.message ?: t.javaClass.simpleName)
            return
        } finally {
            VoiceRuntime.wakeLevel = 0f
            VoiceRuntime.wakeSpeech = false
            runCatching { stream?.release() }
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { vad?.release() }
            runCatching { spotter?.release() }
        }
        onStatus(false, null)
    }
}
