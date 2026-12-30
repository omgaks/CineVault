package com.sole.cinevault.subtitles

import com.sole.cinevault.CineVaultToast

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed class SpeechSubtitleStatus {
    object Idle : SpeechSubtitleStatus()
    data class DownloadingModel(val fileName: String, val percent: Int) : SpeechSubtitleStatus()
    data class Generating(val phase: String, val percent: Int) : SpeechSubtitleStatus()
    data class Ready(val uri: Uri, val detectedLanguage: String?, val cueCount: Int) : SpeechSubtitleStatus()
    data class Failed(val reason: String) : SpeechSubtitleStatus()
}

class SpeechSubtitleCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val exoPlayer: ExoPlayer,
    private val getCurrentVideoPath: () -> String,
    private val getStatus: () -> SpeechSubtitleStatus,
    private val setStatus: (SpeechSubtitleStatus) -> Unit,
    private val onSubtitleReady: (GeneratedSubtitleFile, String?) -> Unit,
    private val onGeneratedLibraryChanged: () -> Unit,
) {
    private var generationJob: Job? = null
    private var downloadJob: Job? = null

    fun downloadModel(modelId: WhisperModelManager.ModelId = WhisperModelManager.selectedModel(context)) {
        if (downloadJob?.isCompleted == false || generationJob?.isCompleted == false) return

        setStatus(SpeechSubtitleStatus.DownloadingModel("Starting", 0))
        downloadJob = scope.launch {
            try {
                when (
                    val result = WhisperModelManager.downloadModel(context, modelId) { progress ->
                        setStatus(
                            SpeechSubtitleStatus.DownloadingModel(
                                progress.fileName,
                                progress.percent,
                            )
                        )
                    }
                ) {
                    WhisperModelManager.DownloadResult.Success -> {
                        setStatus(SpeechSubtitleStatus.Idle)
                        CineVaultToast.show(context, "${WhisperModelManager.modelDisplayName(context)} is ready")
                    }

                    is WhisperModelManager.DownloadResult.Failed -> {
                        setStatus(SpeechSubtitleStatus.Failed(result.reason))
                        CineVaultToast.show(context, result.reason, long = true)
                    }
                }
            } catch (_: CancellationException) {
                setStatus(SpeechSubtitleStatus.Idle)
            } finally {
                downloadJob = null
            }
        }
    }

    fun selectModel(modelId: WhisperModelManager.ModelId) {
        if (generationJob?.isCompleted == false || downloadJob?.isCompleted == false) return
        WhisperModelManager.selectModel(context, modelId)
        setStatus(SpeechSubtitleStatus.Idle)
    }

    fun deleteModel(modelId: WhisperModelManager.ModelId) {
        if (generationJob?.isCompleted == false || downloadJob?.isCompleted == false) return
        val deleted = WhisperModelManager.deleteModel(context, modelId)
        setStatus(
            if (deleted) SpeechSubtitleStatus.Idle
            else SpeechSubtitleStatus.Failed("Couldn't delete the selected Whisper model.")
        )
    }

    fun generateSubtitles() {
        if (generationJob?.isCompleted == false || downloadJob?.isCompleted == false) return

        val videoPath = getCurrentVideoPath()

        if (!supportsGenerationSource(videoPath)) {
            val reason =
                "Speech recognition currently supports local files and content:// videos only."
            setStatus(SpeechSubtitleStatus.Failed(reason))
            CineVaultToast.show(context, reason, long = true)
            return
        }

        if (!WhisperModelManager.isModelReady(context)) {
            setStatus(
                SpeechSubtitleStatus.Failed(
                    WhisperModelManager.setupInstructions(context)
                )
            )
            return
        }

        setStatus(SpeechSubtitleStatus.Generating("Starting", 0))

        val videoDurationMs = exoPlayer.duration.coerceAtLeast(0L)
        val audioLang = exoPlayer.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { group ->
                (0 until group.length)
                    .firstOrNull { group.isTrackSelected(it) }
                    ?.let { index -> group.getTrackFormat(index).language }
            }

        generationJob = scope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    SubtitleGenerationEngine.generate(
                        context = context,
                        filePath = videoPath,
                        trackLanguage = audioLang,
                        videoDurationMs = videoDurationMs,
                        onProgress = { progress ->
                            setStatus(
                                SpeechSubtitleStatus.Generating(
                                    progress.phase,
                                    progress.percent,
                                )
                            )
                        }
                    )
                }

                if (getCurrentVideoPath() != videoPath) {
                    setStatus(SpeechSubtitleStatus.Idle)
                    return@launch
                }
                when (result) {
                    is SubtitleGenerationEngine.Result.Failed -> {
                        setStatus(SpeechSubtitleStatus.Failed(result.reason))
                        CineVaultToast.show(context, "Speech recognition failed: ${result.reason}", long = true)
                    }

                    is SubtitleGenerationEngine.Result.Success -> {
                        val generated = withContext(Dispatchers.IO) {
                            GeneratedSubtitleStore.write(
                                context = context,
                                videoPath = videoPath,
                                srtText = result.srtText,
                                labelSuffix = "ai-${result.detectedLanguage ?: "auto"}",
                            )
                        }

                        if (generated == null) {
                            setStatus(
                                SpeechSubtitleStatus.Failed(
                                    "Recognition finished but the subtitle file couldn't be saved."
                                )
                            )
                            return@launch
                        }

                        if (getCurrentVideoPath() != videoPath) {
                            setStatus(SpeechSubtitleStatus.Idle)
                            return@launch
                        }

                        val cueCount = generated.cueCount.coerceAtLeast(result.cueCount)
                        setStatus(
                            SpeechSubtitleStatus.Ready(
                                uri = generated.uri,
                                detectedLanguage = result.detectedLanguage,
                                cueCount = cueCount,
                            )
                        )
                        onGeneratedLibraryChanged()
                        onSubtitleReady(generated, result.detectedLanguage)

                        CineVaultToast.show(context, "Generated $cueCount subtitle ${if (cueCount == 1) "line" else "lines"}")
                    }
                }
            } catch (_: CancellationException) {
                setStatus(SpeechSubtitleStatus.Idle)
                CineVaultToast.show(context, "Transcription stopped")
            } catch (_: LinkageError) {
                setStatus(SpeechSubtitleStatus.Failed("Speech engine unavailable. Use local subtitles."))
            } catch (_: IllegalStateException) {
                setStatus(SpeechSubtitleStatus.Failed("Speech session ended. Retry generation."))
            } finally {
                generationJob = null
            }
        }
    }

    fun cancelTranscription() {
        if (generationJob?.isActive == true) {
            generationJob?.cancel()
        }
    }

    fun cancelModelDownload() {
        if (downloadJob?.isActive == true) {
            downloadJob?.cancel()
        }
    }

    private fun supportsGenerationSource(path: String): Boolean {
        if (path.startsWith("smb://", ignoreCase = true)) return false
        if (
            path.startsWith("http://", ignoreCase = true) ||
            path.startsWith("https://", ignoreCase = true) ||
            path.startsWith("rtsp://", ignoreCase = true)
        ) return false

        return path.startsWith("content://", ignoreCase = true) || File(path).exists()
    }
}
