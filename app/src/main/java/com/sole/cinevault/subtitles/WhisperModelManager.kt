package com.sole.cinevault.subtitles

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlin.coroutines.coroutineContext

/**
 * Downloadable Whisper catalog.
 *
 * Security rules:
 *  - HTTPS only.
 *  - Download into *.part.
 *  - SHA-256 every file before it can be installed.
 *  - Delete a mismatched file immediately.
 *  - Existing files are considered ready only after the same SHA-256 check.
 *
 * Certificate pinning is intentionally not used for Hugging Face/CDN
 * redirects; cryptographic file verification is the stable trust boundary.
 */
object WhisperModelManager {

    enum class ModelId {
        TINY_INT8,
        BASE_INT8,
        SMALL_INT8,
    }

    data class ModelInfo(
        val id: ModelId,
        val displayName: String,
        val tierLabel: String,
        val sizeLabel: String,
        val description: String,
        val installed: Boolean,
        val selected: Boolean,
    )

    data class DownloadProgress(
        val model: ModelId,
        val fileName: String,
        val percent: Int,
    )

    sealed class DownloadResult {
        object Success : DownloadResult()
        data class Failed(val reason: String) : DownloadResult()
    }

    private data class ModelFile(
        val name: String,
        val url: String,
        val expectedBytes: Long,
        val sha256: String,
    )

    private data class ModelSpec(
        val id: ModelId,
        val prefix: String,
        val subdir: String,
        val displayName: String,
        val tierLabel: String,
        val sizeLabel: String,
        val description: String,
        val files: List<ModelFile>,
    )

    private const val PREFS = "whisper_model_preferences"
    private const val KEY_SELECTED = "selected_model"
    private const val TOKEN_SHA256 =
        "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"

    private fun hf(repo: String, file: String): String =
        "https://huggingface.co/csukuangfj/$repo/resolve/main/$file?download=true"

    private val specs: Map<ModelId, ModelSpec> = listOf(
        ModelSpec(
            id = ModelId.TINY_INT8,
            prefix = "tiny",
            subdir = "whisper-tiny-int8",
            displayName = "Whisper Tiny INT8",
            tierLabel = "FAST",
            sizeLabel = "~104 MB",
            description = "Fastest. Best for quick subtitle generation.",
            files = listOf(
                ModelFile(
                    "tiny-encoder.int8.onnx",
                    hf("sherpa-onnx-whisper-tiny", "tiny-encoder.int8.onnx"),
                    12_937_772L,
                    "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434",
                ),
                ModelFile(
                    "tiny-decoder.int8.onnx",
                    hf("sherpa-onnx-whisper-tiny", "tiny-decoder.int8.onnx"),
                    89_855_401L,
                    "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925",
                ),
                ModelFile(
                    "tiny-tokens.txt",
                    hf("sherpa-onnx-whisper-tiny", "tiny-tokens.txt"),
                    816_730L,
                    TOKEN_SHA256,
                ),
            ),
        ),
        ModelSpec(
            id = ModelId.BASE_INT8,
            prefix = "base",
            subdir = "whisper-base-int8",
            displayName = "Whisper Base INT8",
            tierLabel = "BALANCED",
            sizeLabel = "~161 MB",
            description = "Balanced speed and accuracy. Default.",
            files = listOf(
                ModelFile(
                    "base-encoder.int8.onnx",
                    hf("sherpa-onnx-whisper-base", "base-encoder.int8.onnx"),
                    29_120_534L,
                    "0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11",
                ),
                ModelFile(
                    "base-decoder.int8.onnx",
                    hf("sherpa-onnx-whisper-base", "base-decoder.int8.onnx"),
                    130_672_026L,
                    "9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d",
                ),
                ModelFile(
                    "base-tokens.txt",
                    hf("sherpa-onnx-whisper-base", "base-tokens.txt"),
                    816_730L,
                    TOKEN_SHA256,
                ),
            ),
        ),
        ModelSpec(
            id = ModelId.SMALL_INT8,
            prefix = "small",
            subdir = "whisper-small-int8",
            displayName = "Whisper Small INT8",
            tierLabel = "ENHANCED",
            sizeLabel = "~375 MB",
            description = "Higher accuracy. Slower and uses more storage/RAM.",
            files = listOf(
                ModelFile(
                    "small-encoder.int8.onnx",
                    hf("sherpa-onnx-whisper-small", "small-encoder.int8.onnx"),
                    112_442_483L,
                    "4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9",
                ),
                ModelFile(
                    "small-decoder.int8.onnx",
                    hf("sherpa-onnx-whisper-small", "small-decoder.int8.onnx"),
                    262_226_114L,
                    "acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee",
                ),
                ModelFile(
                    "small-tokens.txt",
                    hf("sherpa-onnx-whisper-small", "small-tokens.txt"),
                    816_730L,
                    TOKEN_SHA256,
                ),
            ),
        ),
    ).associateBy { it.id }

    private val gates = ModelId.entries.associateWith { Mutex() }
    private val damaged = ConcurrentHashMap.newKeySet<ModelId>()
    private val changes = java.util.concurrent.atomic.AtomicLong()
    internal val revision: Long get() = changes.get()

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }

    private fun spec(id: ModelId): ModelSpec = specs.getValue(id)

    private fun modelDir(context: Context, id: ModelId): File =
        File(context.filesDir, spec(id).subdir)

    fun selectedModel(context: Context): ModelId {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED, ModelId.BASE_INT8.name)
        return runCatching { ModelId.valueOf(raw ?: ModelId.BASE_INT8.name) }
            .getOrDefault(ModelId.BASE_INT8)
    }

    fun selectModel(context: Context, id: ModelId) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED, id.name)
            .apply()
    }

    fun modelCatalog(context: Context): List<ModelInfo> {
        val selected = selectedModel(context)
        val info = android.app.ActivityManager.MemoryInfo()
        context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(info)
        val recommended = if (recommendTiny(com.sole.cinevault.DeviceCapabilities.budget(context).compact,
                info.availMem, android.os.Process.is64Bit())) ModelId.TINY_INT8 else ModelId.BASE_INT8
        return ModelId.entries.map { id ->
            val s = spec(id)
            ModelInfo(
                id = id,
                displayName = s.displayName,
                tierLabel = s.tierLabel,
                sizeLabel = s.sizeLabel,
                description = when {
                    id in damaged -> "Verification failed. Download again to repair."
                    id == recommended -> "Recommended for current memory. " + s.description
                    else -> s.description
                },
                installed = isModelInstalledFast(context, id),
                selected = selected == id,
            )
        }
    }

    fun isModelReady(context: Context): Boolean =
        isModelInstalledFast(context, selectedModel(context))

    /**
     * Voice and subtitles share one set of Whisper files. If the chosen model is missing but another
     * size is already installed, use that one, so nobody has to download a model twice.
     * Returns true when some Whisper model is ready to use.
     */
    fun adoptInstalledModelIfNeeded(context: Context): Boolean {
        if (isModelReady(context)) return true
        val other = ModelId.entries.firstOrNull { isModelInstalledFast(context, it) } ?: return false
        selectModel(context, other)
        return true
    }

    fun isModelReady(context: Context, id: ModelId): Boolean =
        isModelInstalledFast(context, id)

    private fun isModelInstalledFast(context: Context, id: ModelId): Boolean {
        if (id in damaged) return false
        val dir = modelDir(context, id)
        return spec(id).files.all { fileSpec ->
            val file = File(dir, fileSpec.name)
            file.isFile && file.length() == fileSpec.expectedBytes
        }
    }

    private fun verify(context: Context, id: ModelId): Boolean =
        spec(id).files.all { matchesSpeechFile(File(modelDir(context, id), it.name), it.expectedBytes, it.sha256) }

    fun modelDisplayName(context: Context): String =
        spec(selectedModel(context)).displayName

    fun modelDownloadSizeLabel(context: Context): String =
        spec(selectedModel(context)).sizeLabel

    fun modelDisplayName(): String = "Whisper Base INT8"
    fun modelDownloadSizeLabel(): String = "~161 MB"

    fun modelStoragePath(context: Context, id: ModelId = selectedModel(context)): String =
        modelDir(context, id).absolutePath

    suspend fun downloadStandardModel(
        context: Context,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadResult =
        downloadModel(context, selectedModel(context), onProgress)

    suspend fun downloadModel(
        context: Context,
        id: ModelId,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadResult = withContext(Dispatchers.IO) {
        val gate = gates.getValue(id)
        if (!gate.tryLock()) return@withContext DownloadResult.Failed("Model is busy. Retry shortly.")
        val model = spec(id)
        val dir = modelDir(context, id)
        val jobContext = coroutineContext
        val checkActive = { jobContext.ensureActive() }
        try {
            if (!dir.isDirectory && !dir.mkdirs()) return@withContext DownloadResult.Failed("Model storage unavailable.")
            val missing = model.files.filter {
                File(dir, it.name + ".part").delete()
                !matchesSpeechFile(File(dir, it.name), it.expectedBytes, it.sha256, checkActive)
            }
            val required = missing.sumOf { it.expectedBytes }
            if (missing.isNotEmpty()) {
                damaged.add(id)
                changes.incrementAndGet()
                if (!hasModelSpace(dir.usableSpace, required)) {
                    return@withContext DownloadResult.Failed("Free space for the model plus 16 MiB and retry.")
                }
            }
            val total = model.files.sumOf { it.expectedBytes }
            var completed = total - required
            for (file in missing) {
                checkActive()
                val request = Request.Builder().url(file.url).header("User-Agent", "CineVault/2.0").build()
                val call = httpClient.newCall(request)
                val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                    try { awaitCancellation() } finally { call.cancel() }
                }
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) return@withContext DownloadResult.Failed("Download failed (HTTP "+response.code+").")
                        val body = response.body ?: throw IOException("Empty model")
                        if (body.contentLength() !in listOf(-1L, file.expectedBytes)) throw IOException("Invalid size")
                        var last = -1
                        installSpeechFile(File(dir, file.name), body.byteStream(), file.expectedBytes,
                            file.sha256, checkActive) { written ->
                            val percent = ((completed + written) * 100L / total).toInt().coerceAtMost(99)
                            if (last != percent) onProgress(DownloadProgress(id, file.name, percent))
                            last = percent
                        }
                    }
                } finally {
                    cancellation.cancel()
                }
                completed += file.expectedBytes
            }
            checkActive()
            damaged.remove(id)
            changes.incrementAndGet()
            selectModel(context, id)
            onProgress(DownloadProgress(id, "Verified", 100))
            DownloadResult.Success
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            checkActive()
            DownloadResult.Failed("Download or integrity check failed. Check storage and connection, then retry.")
        } catch (_: SecurityException) {
            DownloadResult.Failed("Model storage access denied.")
        } finally {
            gate.unlock()
        }
    }

    fun deleteModel(context: Context): Boolean = deleteModel(context, selectedModel(context))

    fun deleteModel(context: Context, id: ModelId): Boolean {
        val gate = gates.getValue(id)
        if (!gate.tryLock()) return false
        return try {
            changes.incrementAndGet()
            damaged.remove(id)
            modelDir(context, id).deleteRecursively()
        } catch (_: SecurityException) {
            false
        } finally {
            gate.unlock()
        }
    }

    fun recommendedThreadCount(): Int =
        Runtime.getRuntime().availableProcessors().coerceIn(2, 6)

    fun createRecognizer(context: Context, language: String = ""): OfflineRecognizer? {
        val id = selectedModel(context)
        val gate = gates.getValue(id)
        if (!gate.tryLock()) return null
        try {
            if (!com.sole.cinevault.DeviceCapabilities.speechAvailable) return null
            if (!verify(context, id)) {
                damaged.add(id)
                return null
            }
            damaged.remove(id)
            return openVerified(context, id, language)
        } catch (_: IOException) {
            return null
        } finally {
            gate.unlock()
        }
    }

    private fun openVerified(context: Context, id: ModelId, language: String): OfflineRecognizer? {
        val s = spec(id)
        val dir = modelDir(context, id)

        return try {
            val modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = "${dir.absolutePath}/${s.prefix}-encoder.int8.onnx",
                    decoder = "${dir.absolutePath}/${s.prefix}-decoder.int8.onnx",
                    language = language,
                    task = "transcribe",
                ),
                tokens = "${dir.absolutePath}/${s.prefix}-tokens.txt",
                modelType = "whisper",
                numThreads = recommendedThreadCount(),
                provider = "cpu",
            )
            OfflineRecognizer(
                assetManager = null,
                config = OfflineRecognizerConfig(
                    modelConfig = modelConfig,
                    decodingMethod = "greedy_search",
                )
            )
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun setupInstructions(context: Context): String {
        val id = selectedModel(context)
        val s = spec(id)
        if (id in damaged) return "Verify or repair ${s.displayName} by downloading it again."
        return "Speech model is not installed. Download ${s.displayName} (${s.sizeLabel}) in Speech → Subtitles."
    }
}
