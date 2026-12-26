package com.sole.cinevault.glasses.capture

import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Test

class CaptureResourcesTest {
    @Test fun galleryIdentitySurvivesRenameAndDistinguishesReusedNames() {
        val dir = java.nio.file.Files.createTempDirectory("capture-export").toFile()
        try {
            val frame = File(dir, "a.png").apply { writeText("image") }
            val out = java.io.ByteArrayOutputStream()
            val before = copyForGallery(frame, out)
            assertEquals("image", out.toString("UTF-8"))
            val renamed = renameCapture(frame, "b")
            assertEquals(before, copyForGallery(renamed, out))
            frame.writeText("other")
            assertNotEquals(before, copyForGallery(frame, out))
            assertThrows(java.io.IOException::class.java) {
                copyForGallery(frame, object : java.io.OutputStream() {
                    override fun write(b: Int) { throw java.io.IOException("full") }
                })
            }
            assertEquals("other", frame.readText())
        } finally { dir.deleteRecursively() }
    }

    @Test fun renameKeepsTraceAndRejectsTraversalAndCollisions() {
        assertNull(captureBase("../secret"))
        val dir = java.nio.file.Files.createTempDirectory("capture").toFile()
        try {
            val clip = File(dir, "a.mp4").apply { writeText("video") }
            File(dir, "a.txt").writeText("trace")
            File(dir, "a.zip").writeText("stale")
            File(dir, "taken.png").writeText("other")
            assertThrows(java.io.IOException::class.java) { renameCapture(clip, "taken") }
            assertEquals("video", renameCapture(clip, "Movie 1").readText())
            assertEquals("trace", File(dir,"Movie 1.txt").readText())
            assertFalse(File(dir,"a.zip").exists())
        } finally { dir.deleteRecursively() }
    }
    @Test fun onlyInitializedDisplayIsTerminatedEvenWhenRecorderFails() {
        for (initialized in listOf(false, true)) {
            val lifetime = EncoderLifetime()
            if (initialized) lifetime.initialized()
            var egl = 0
            var releases = 0
            assertThrows(IllegalStateException::class.java) {
                lifetime.close({ error("encoder") }, { egl++ }, { releases++ })
            }
            lifetime.close({ fail() }, { egl++ }, { releases++ })
            assertEquals(if (initialized) 1 else 0, egl)
            assertEquals(1, releases)
        }
    }

    @Test fun concurrentWritersAndPartialArchiveCannotReachShare() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val pool = Executors.newFixedThreadPool(4)
        val archive = File(dir, "test.zip")
        try {
            val claims = (1..10).map { pool.submit<Boolean> { CaptureArchives.claim(archive) } }
            assertEquals(1, claims.count { it.get() })
            val frame = File(dir, "test.png").apply { writeText("image") }
            val trace = File(dir, "test.txt")
            assertThrows(java.io.IOException::class.java) { CaptureArchives.pack(archive, frame, trace) }
            assertFalse(archive.exists())
            trace.writeText("test")
            CaptureArchives.pack(archive, frame, trace)
            ZipFile(archive).use { assertEquals(2, it.size()) }
        } finally {
            pool.shutdownNow()
            CaptureArchives.done(archive)
            dir.deleteRecursively()
        }
    }
}
