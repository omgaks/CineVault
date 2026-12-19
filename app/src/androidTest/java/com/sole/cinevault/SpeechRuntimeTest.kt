package com.sole.cinevault

import androidx.test.platform.app.InstrumentationRegistry
import com.k2fsa.sherpa.onnx.*
import com.sole.cinevault.subtitles.WhisperModelManager
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class SpeechRuntimeTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val context = runner.targetContext

    // Flite SLT test-only 16 kHz mono PCM: "Please play the movie now".
    private fun sample(): FloatArray {
        val bytes = runner.context.assets.open("voice-command.pcm").use { it.readBytes() }
        val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(shorts.remaining()) { shorts.get() / 32768f }
    }

    @Test fun invalidStreamsFailBeforeUse() {
        assertTrue(DeviceCapabilities.speechAvailable)
        assertThrows(IllegalArgumentException::class.java) { OfflineStream(0L) }
        assertThrows(IllegalArgumentException::class.java) { OnlineStream(0L) }
    }

    private fun detector() = Vad(context.assets, VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(model = "silero_vad.onnx")))

    @Test fun repeatedVadAndWakeStreams() {
        val audio = sample()
        repeat(3) {
            val vad = detector()
            try {
                for (start in 0..audio.size - 512 step 512) {
                    vad.acceptWaveform(audio.copyOfRange(start, start + 512))
                }
                vad.flush()
                assertFalse(vad.empty())
                assertTrue(vad.front().samples.isNotEmpty())
                vad.pop()
            } finally {
                vad.release()
                vad.release()
            }
            assertThrows(IllegalStateException::class.java) { vad.empty() }
        }
        val spotter = openWakeSpotter(context)
        try {
            repeat(3) {
                val stream = spotter.createStream(wakeKeywordLines(defaultWakePhraseIds()))
                stream.use {
                    it.acceptWaveform(audio, 16000)
                    while (spotter.isReady(it)) spotter.decode(it)
                    spotter.getResult(it)
                }
                assertThrows(IllegalStateException::class.java) { spotter.isReady(stream) }
            }
        } finally {
            spotter.release()
        }
    }

    @Test fun cancelledOwnerReleasesDetector() = runBlocking {
        val ready = CompletableDeferred<Vad>()
        val job = launch(Dispatchers.Default) {
            val vad = detector()
            try {
                ready.complete(vad)
                awaitCancellation()
            } finally { vad.release() }
        }
        val vad = ready.await()
        job.cancelAndJoin()
        assertTrue(runCatching { vad.reset() }.exceptionOrNull() is IllegalStateException)
    }

    @Test fun installedWhisperDecodesRepeatedCommand() {
        assumeTrue("Install a verified Whisper model first", WhisperModelManager.isModelReady(context))
        val recognizer = requireNotNull(WhisperModelManager.createRecognizer(context, "en"))
        try {
            repeat(2) {
                recognizer.createStream().use {
                    it.acceptWaveform(sample(), 16000)
                    recognizer.decode(it)
                    val words = recognizer.getResult(it).text.lowercase()
                    assertTrue("Expected a playback command", "movie" in words || "play" in words)
                }
            }
        } finally {
            recognizer.release()
            recognizer.release()
        }
        assertThrows(IllegalStateException::class.java) { recognizer.createStream() }
    }
}
