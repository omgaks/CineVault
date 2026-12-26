package com.sole.cinevault.subtitles

import android.content.Context
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Generates subtitles from a video's own audio track, fully on-device:
 *
 *   AutoSyncAudioExtractor (already existed, built for Auto-Sync)
 *     -> 16kHz mono PCM, in bounded-size chunks
 *   Silero VAD (already existed, same model already bundled for Auto-Sync)
 *     -> discrete speech segments, so Whisper only ever transcribes actual
 *        dialogue rather than wasting a pass on music/silence
 *   Whisper Base INT8 via sherpa-onnx (optional — see WhisperModelManager)
 *     -> text per segment
 *   -> assembled into a standard .srt
 *
 * Deliberately chunks the audio extraction (CHUNK_DURATION_MS at a time)
 * rather than decoding an entire 2-hour film into one PCM array up front —
 * AutoSyncAudioExtractor's own doc notes a 5-minute window costs ~19MB;
 * the whole film at once would be several hundred MB for one allocation.
 * The SAME Vad instance is kept alive across every chunk (not recreated
 * per chunk) specifically because sherpa-onnx's VAD tracks segment.start
 * as a running sample count since the instance was created — recreating it
 * per chunk would reset that counter and corrupt every timestamp after the
 * first chunk.
 */
object SubtitleGenerationEngine {

    data class Progress(val phase: String, val percent: Int)

    sealed class Result {
        data class Success(val srtText: String, val detectedLanguage: String?, val cueCount: Int) : Result()
        data class Failed(val reason: String) : Result()
    }

    // Four-minute windows keep peak memory sensible when one upcoming
    // chunk is prefetched while Whisper is transcribing the current one.
    private const val CHUNK_DURATION_MS = 4 * 60 * 1000L
    private const val VAD_WINDOW_SAMPLES = 512
    private const val PREFETCH_MIN_CPU_CORES = 4

    suspend fun generate(
        context: Context,
        filePath: String,
        trackLanguage: String?,
        videoDurationMs: Long,
        onProgress: (Progress) -> Unit
    ): Result {
        if (videoDurationMs <= 0L) return Result.Failed("Unknown video duration.")
        AutoSyncAudioExtractor.lastFailureReason = null // never show a stale reason from another run
        if (!WhisperModelManager.isModelReady(context)) {
            return Result.Failed(WhisperModelManager.setupInstructions(context))
        }

        if (!com.sole.cinevault.DeviceCapabilities.speechAvailable) {
            return Result.Failed("Offline speech unavailable on this device. Choose embedded or local subtitles.")
        }
        val recognizer = WhisperModelManager.createRecognizer(context)
            ?: return Result.Failed("Couldn't initialize the speech recognizer from the installed model files.")

        val vadConfig = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = "silero_vad.onnx",
                threshold = 0.5f,
                // Slightly more tolerant than Auto-Sync's own VAD tuning
                // (AutoSyncEngine.kt) — that one only needs a rough speech
                // timeline to correlate against subtitle cues; this one's
                // output boundaries become the actual subtitle cue timing,
                // so cutting too eagerly mid-sentence is more costly here.
                minSilenceDuration = 0.4f,
                minSpeechDuration = 0.3f,
                windowSize = VAD_WINDOW_SAMPLES,
                // Caps one continuous speech run fed to Whisper in a single
                // pass. Whisper's own encoder window is 30s; capping well
                // under that keeps every segment comfortably within it.
                maxSpeechDuration = 20f,
            ),
            sampleRate = 16_000,
            numThreads = WhisperModelManager.recommendedThreadCount().coerceAtMost(4),
            provider = "cpu",
        )
        val vad = try {
            Vad(assetManager = context.assets, config = vadConfig)
        } catch (_: LinkageError) {
            recognizer.release()
            return Result.Failed("Speech detection unavailable. Choose an existing subtitle track.")
        } catch (_: RuntimeException) {
            recognizer.release()
            return Result.Failed("Speech detection could not start. Check available memory and model files.")
        }

        val srt = StringBuilder()
        var cueIndex = 1
        var detectedLanguage: String? = null

        try {
            coroutineScope {
                val canPrefetch =
                    Runtime.getRuntime().availableProcessors() >= PREFETCH_MIN_CPU_CORES &&
                        !com.sole.cinevault.DeviceCapabilities.budget(context).compact

                var chunkStartMs = 0L
                var pendingStartMs = 0L
                var pendingDurationMs =
                    CHUNK_DURATION_MS.coerceAtMost(videoDurationMs - pendingStartMs)

                var pendingAudio =
                    if (canPrefetch && pendingDurationMs > 0L) {
                        async(Dispatchers.IO) {
                            AutoSyncAudioExtractor.extractWindow(
                                context = context,
                                filePath = filePath,
                                trackLanguage = trackLanguage,
                                startMs = pendingStartMs,
                                durationMs = pendingDurationMs,
                                targetSampleRate = 16_000,
                            )
                        }
                    } else {
                        null
                    }

                while (chunkStartMs < videoDurationMs) {
                    currentCoroutineContext().ensureActive()
                    val chunkDurationMs =
                        CHUNK_DURATION_MS.coerceAtMost(videoDurationMs - chunkStartMs)

                    onProgress(
                        Progress(
                            phase = "Transcribing • ${WhisperModelManager.modelDisplayName(context)}",
                            percent = ((chunkStartMs * 100) / videoDurationMs)
                                .toInt()
                                .coerceIn(0, 99)
                        )
                    )

                    val audio =
                        if (pendingAudio != null && pendingStartMs == chunkStartMs) {
                            pendingAudio.await()
                        } else {
                            AutoSyncAudioExtractor.extractWindow(
                                context = context,
                                filePath = filePath,
                                trackLanguage = trackLanguage,
                                startMs = chunkStartMs,
                                durationMs = chunkDurationMs,
                                targetSampleRate = 16_000,
                            )
                        }

                    // Start preparing the NEXT window before Whisper works on
                    // this one. MediaCodec extraction is mostly independent of
                    // Whisper inference, so capable devices can overlap them.
                    // Only one future chunk is held, keeping memory bounded.
                    val nextStartMs = chunkStartMs + chunkDurationMs
                    val nextDurationMs =
                        if (nextStartMs < videoDurationMs) {
                            CHUNK_DURATION_MS.coerceAtMost(videoDurationMs - nextStartMs)
                        } else {
                            0L
                        }

                    pendingStartMs = nextStartMs
                    pendingDurationMs = nextDurationMs
                    pendingAudio =
                        if (canPrefetch && nextDurationMs > 0L) {
                            async(Dispatchers.IO) {
                                AutoSyncAudioExtractor.extractWindow(
                                    context = context,
                                    filePath = filePath,
                                    trackLanguage = trackLanguage,
                                    startMs = nextStartMs,
                                    durationMs = nextDurationMs,
                                    targetSampleRate = 16_000,
                                )
                            }
                        } else {
                            null
                        }

                    if (audio != null && audio.samples.isNotEmpty()) {
                        var sampleIdx = 0
                        val vadFrame = FloatArray(VAD_WINDOW_SAMPLES)
                        while (sampleIdx + VAD_WINDOW_SAMPLES <= audio.samples.size) {
                            currentCoroutineContext().ensureActive()
                            System.arraycopy(
                                audio.samples,
                                sampleIdx,
                                vadFrame,
                                0,
                                VAD_WINDOW_SAMPLES
                            )
                            vad.acceptWaveform(vadFrame)
                            sampleIdx += VAD_WINDOW_SAMPLES

                            while (!vad.empty()) {
                                currentCoroutineContext().ensureActive()
                                val segment = vad.front()
                                vad.pop()
                                cueIndex = transcribeSegment(
                                    recognizer = recognizer,
                                    segment = segment,
                                    sampleRate = audio.sampleRate,
                                    cueIndex = cueIndex,
                                    srt = srt,
                                    onLanguageDetected = {
                                        if (detectedLanguage == null) detectedLanguage = it
                                    }
                                )
                            }
                        }
                    }

                    chunkStartMs += chunkDurationMs
                }
            }

            vad.flush()
            while (!vad.empty()) {
                currentCoroutineContext().ensureActive()
                val segment = vad.front()
                vad.pop()
                cueIndex = transcribeSegment(
                    recognizer = recognizer,
                    segment = segment,
                    sampleRate = 16_000,
                    cueIndex = cueIndex,
                    srt = srt,
                    onLanguageDetected = { if (detectedLanguage == null) detectedLanguage = it }
                )
            }
        } finally {
            try { vad.release() } finally { recognizer.release() }
        }

        val cueCount = cueIndex - 1
        if (cueCount == 0) {
            val reason = AutoSyncAudioExtractor.lastFailureReason
            return Result.Failed(
                reason ?: "No speech detected — the audio track may be silent or music-only."
            )
        }
        onProgress(Progress("Done", 100))
        return Result.Success(srtText = srt.toString().trim() + "\n", detectedLanguage = detectedLanguage, cueCount = cueCount)
    }

    /** Returns the next cue index to use (unchanged if the segment produced no usable text). */
    private suspend fun transcribeSegment(
        recognizer: com.k2fsa.sherpa.onnx.OfflineRecognizer,
        segment: com.k2fsa.sherpa.onnx.SpeechSegment,
        sampleRate: Int,
        cueIndex: Int,
        srt: StringBuilder,
        onLanguageDetected: (String) -> Unit,
    ): Int {
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(segment.samples, sampleRate)
            currentCoroutineContext().ensureActive()
            recognizer.decode(stream)
            currentCoroutineContext().ensureActive()
            val result = recognizer.getResult(stream)
            val text = result.text.trim()
            if (text.isEmpty()) return cueIndex

            if (result.lang.isNotBlank()) onLanguageDetected(result.lang)

            // segment.start is a running sample count since the Vad
            // instance was created (see sherpa-onnx's
            // voice-activity-detector.cc — buffer_.Tail()-based, not reset
            // per acceptWaveform call), so no chunk-offset math is needed
            // here — it already maps directly to absolute track time.
            val startMs = segment.start.toLong() * 1000L / sampleRate
            val endMs = startMs + (segment.samples.size.toLong() * 1000L / sampleRate)

            return appendFormattedCues(
                srt = srt,
                firstCueIndex = cueIndex,
                text = text,
                segmentStartMs = startMs,
                segmentEndMs = endMs,
            )
        } finally {
            stream.release()
        }
    }

    /**
     * Whisper can return a whole paragraph for one long VAD speech segment.
     * Normal subtitles should stay glanceable, so split that paragraph into
     * compact cues and distribute the original speech timing proportionally.
     *
     * Target: roughly two short lines / <= 84 characters per cue.
     */
    private fun appendFormattedCues(
        srt: StringBuilder,
        firstCueIndex: Int,
        text: String,
        segmentStartMs: Long,
        segmentEndMs: Long,
    ): Int {
        val pieces = splitSubtitleText(text)
        if (pieces.isEmpty()) return firstCueIndex

        val totalDuration = (segmentEndMs - segmentStartMs).coerceAtLeast(1L)
        val weights = pieces.map { piece -> piece.length.coerceAtLeast(1) }
        val totalWeight = weights.sum().coerceAtLeast(1)

        var cueIndex = firstCueIndex
        var consumedWeight = 0

        pieces.forEachIndexed { index, piece ->
            val cueStartMs =
                segmentStartMs + (totalDuration * consumedWeight / totalWeight)

            consumedWeight += weights[index]

            val cueEndMs =
                if (index == pieces.lastIndex) {
                    segmentEndMs
                } else {
                    segmentStartMs + (totalDuration * consumedWeight / totalWeight)
                }

            srt.append(cueIndex).append('\n')
            srt.append(formatSrtTimestamp(cueStartMs))
                .append(" --> ")
                .append(formatSrtTimestamp(cueEndMs.coerceAtLeast(cueStartMs + 1L)))
                .append('\n')
            srt.append(wrapSubtitleLines(piece)).append("\n\n")
            cueIndex++
        }

        return cueIndex
    }

    private fun splitSubtitleText(text: String): List<String> {
        val normalized = text
            .replace(Regex("\\s+"), " ")
            .trim()

        if (normalized.isBlank()) return emptyList()

        val sentenceChunks = normalized
            .split(Regex("(?<=[.!?…])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val output = mutableListOf<String>()

        for (sentence in sentenceChunks) {
            if (sentence.length <= 84) {
                output += sentence
                continue
            }

            val words = sentence.split(' ').filter { it.isNotBlank() }
            val current = StringBuilder()

            for (word in words) {
                val proposedLength =
                    if (current.isEmpty()) word.length
                    else current.length + 1 + word.length

                if (proposedLength > 84 && current.isNotEmpty()) {
                    output += current.toString()
                    current.clear()
                }

                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            }

            if (current.isNotEmpty()) output += current.toString()
        }

        return output
    }

    private fun wrapSubtitleLines(text: String): String {
        if (text.length <= 42) return text

        val words = text.split(' ')
        val first = StringBuilder()
        val second = StringBuilder()

        for (word in words) {
            if (first.length < 42) {
                val next = if (first.isEmpty()) word else "${first} $word"
                if (next.length <= 42 || second.isEmpty()) {
                    if (first.isNotEmpty()) first.append(' ')
                    first.append(word)
                    continue
                }
            }

            if (second.isNotEmpty()) second.append(' ')
            second.append(word)
        }

        return if (second.isEmpty()) first.toString()
        else first.toString() + "\n" + second.toString()
    }

    private fun formatSrtTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000
        val minutes = (clamped % 3_600_000) / 60_000
        val seconds = (clamped % 60_000) / 1_000
        val millis = clamped % 1_000
        return String.format("%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
