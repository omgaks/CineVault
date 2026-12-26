package com.sole.cinevault

import android.content.Context
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.sole.cinevault.subtitles.WhisperModelManager

private const val RECOGNIZER_KEEP_MS = 120_000L
private const val TALK_SAMPLE_RATE = 16000

/**
 * Turns a short recording into text with the Whisper model already installed
 * for subtitles. The loaded model is kept for about two minutes so a second
 * command is quick, then released to give the memory back.
 */
internal object VoiceTranscriber {
    private val lock = Any()
    private var recognizer: OfflineRecognizer? = null
    private val cleaner = ScheduledThreadPoolExecutor(1) { job ->
        Thread(job, "speech-cleanup").apply { isDaemon = true }
    }.apply {
        removeOnCancelPolicy = true
        setKeepAliveTime(30, TimeUnit.SECONDS)
        allowCoreThreadTimeOut(true)
    }
    private var pending: ScheduledFuture<*>? = null
    private var generation = 0L
    private var model: WhisperModelManager.ModelId? = null
    private var revision = -1L

    private fun discard() {
        val old = recognizer
        recognizer = null
        old?.release()
    }

    fun isReady(context: Context): Boolean = WhisperModelManager.adoptInstalledModelIfNeeded(context)

    /** Blocking. Call from a background thread. Returns null if the model could not be loaded. */
    fun transcribe(context: Context, samples: FloatArray): String? = synchronized(lock) {
        val ticket = ++generation
        pending?.cancel(false)
        val selected = WhisperModelManager.selectedModel(context)
        val current = WhisperModelManager.revision
        if (model != selected || revision != current) discard()
        model = selected
        revision = current
        try {
            val r = recognizer ?: WhisperModelManager.createRecognizer(context.applicationContext, "en")?.also { recognizer = it }
                ?: return null
            val stream = r.createStream()
            try {
                stream.acceptWaveform(samples, TALK_SAMPLE_RATE)
                r.decode(stream)
                r.getResult(stream).text
            } finally {
                stream.release()
            }
        } finally {
            if (recognizer != null) {
                val delay = if (DeviceCapabilities.budget(context).compact) 15_000L else RECOGNIZER_KEEP_MS
                pending = cleaner.schedule({
                    synchronized(lock) { if (ticket == generation) discard() }
                }, delay, TimeUnit.MILLISECONDS)
            }
        }
    }
}
