package com.sole.cinevault.glasses.capture

import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class LabPlanTest {
    private val valid = """{"schemaVersion":1,"planId":"owner","steps":[{"action":"session.preflight"},{"action":"video.frames"},{"action":"checkpoint.manual"}]}"""
    @Test fun passivePlanRejectsUnregisteredAndExecutableInputs() {
        assertEquals(3, LabPlan.read(valid.byteInputStream()).steps.size)
        for (bad in listOf(valid + valid, valid.replace("video.frames", "reference.open"),
            valid.replace("video.frames", "session.preflight"), valid.replace("owner", "../owner"),
            valid.replace("owner", "a".repeat(9000)), valid.replace("1,", "2,"),
            valid.replace("1,", "1,\"schemaVersion\":1,"),
            valid.replace("\"video.frames\"", "\"video.frames\",\"url\":\"file:///test\""))) {
            assertTrue(runCatching { LabPlan.read(bad.byteInputStream()) }.isFailure)
        }
    }
    @Test fun exportKeepsManualVerdictSeparateAndOmitsOwnerPlanId() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { it.labReport("run", mapOf("video.frames" to "BLOCKED"), "PENDING") }
        ZipInputStream(bytes.toByteArray().inputStream()).use { zip ->
            for (name in listOf("report.json", "summary.txt")) {
                assertEquals(name, zip.nextEntry.name)
                val body = zip.readBytes().decodeToString()
                assertTrue("BLOCKED" in body && "PENDING" in body)
                assertFalse("owner" in body)
            }
            assertNull(zip.nextEntry)
        }
    }

    @Test fun referenceHintsMatchOnlyExactBasenameSizeAndTime() {
        val file = java.io.File.createTempFile("cv-lab", ".mp4")
        try {
            file.writeText("test")
            val record = """{"file_basename":"${file.name}","size_bytes":4,"modified_at_ms":${file.lastModified()}}"""
            val source = """{"schema":"cv-reference-register-v1","records":[$record]}"""
            val hints = LabReferences.read(source.byteInputStream())
            assertTrue(LabReferences.matches(file, hints))
            file.appendText("changed")
            assertFalse(LabReferences.matches(file, hints))
            assertTrue(runCatching {
                LabReferences.read(source.replace(record, "$record,$record").byteInputStream())
            }.isFailure)
        } finally { file.delete() }
    }
}
