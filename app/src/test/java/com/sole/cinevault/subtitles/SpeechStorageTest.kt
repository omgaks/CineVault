package com.sole.cinevault.subtitles

import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeechStorageTest {
    @get:Rule val temp = TemporaryFolder()
    private val hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private fun install(target: File, data: String, check: () -> Unit = {}) =
        installSpeechFile(target, data.byteInputStream(), 3L, hash, check, {})

    @Test fun rejectsShortOversizedAndSameSizeCorruptionWithoutReplacingExistingFile() {
        val target = temp.newFile("model")
        target.writeText("old")
        for (data in listOf("ab", "abcd", "xyz")) {
            assertThrows(IOException::class.java) { install(target, data) }
            assertEquals("old", target.readText())
            assertFalse(File(temp.root, "model.part").exists())
        }
        install(target, "abc")
        assertTrue(matchesSpeechFile(target, 3, hash))
        target.writeText("xxx")
        assertFalse(matchesSpeechFile(target, 3, hash))
        install(target, "abc")
        assertEquals("abc", target.readText())
    }

    @Test fun cancelledDuringWriteOrVerificationCanRetry() {
        val target = temp.newFile("model")
        for (limit in 1..5) {
            var calls = 0
            assertThrows(CancellationException::class.java) {
                install(target, "abc") { if (++calls == limit) throw CancellationException() }
            }
            assertFalse(File(temp.root, "model.part").exists())
            assertEquals(0, target.length())
        }
        install(target, "abc")
        assertTrue(matchesSpeechFile(target, 3, hash))
    }

    @Test fun failedPromotionCleansTemporaryFile() {
        val directory = temp.newFolder("model")
        assertThrows(IOException::class.java) { install(directory, "abc") }
        assertTrue(directory.isDirectory)
        assertFalse(File(temp.root, "model.part").exists())
    }

    @Test fun downloadSpaceIncludesSafetyMargin() {
        assertFalse(hasModelSpace(100, 100))
        assertTrue(hasModelSpace(100 + (16L shl 20), 100))
    }

    @Test fun recommendationRespondsToMemoryRatherThanExcludingAnAbi() {
        assertTrue(recommendTiny(true, 3L shl 30, true))
        assertTrue(recommendTiny(false, 900L shl 20, false))
        assertFalse(recommendTiny(false, 900L shl 20, true))
        assertFalse(recommendTiny(false, 2L shl 30, false))
    }
}
