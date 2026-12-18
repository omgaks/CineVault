package com.sole.cinevault

import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.glasses.capture.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CaptureHistoryDeviceTest {
    @Test fun privateJournalReopensAndKeepsProfilesSeparate() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root = File(cache, "history-test-" + java.util.UUID.randomUUID())
        val dir = File(root, "first")
        try {
            assertTrue(dir.mkdirs())
            val shot = CaptureEvent(100, CaptureKind.Frame, CaptureResult.SAVED, 0, false, "shot.png")
            runBlocking { assertTrue(CaptureHistory.append(dir, shot)) }
            assertEquals(listOf(shot), CaptureHistory.read(dir))
            assertTrue(CaptureHistory.read(File(root, "second")).isEmpty())
            CaptureHistory.changeReference(File(dir, "shot.png"), "renamed")
            assertEquals("renamed.png", CaptureHistory.read(dir).single().reference)
            CaptureHistory.changeReference(File(dir, "renamed.png"), null)
            assertEquals("", CaptureHistory.read(dir).single().reference)
        } finally { root.deleteRecursively() }
    }
}
