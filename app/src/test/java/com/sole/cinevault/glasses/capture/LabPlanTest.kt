package com.sole.cinevault.glasses.capture

import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class LabPlanTest {
    @Test fun formatPlanIsPassiveAndHumanSkipsNeverBecomePasses() {
        val plan = LabPlan("auto-migration", listOf("session.preflight","player.ready","video.frames",
            "display.external","stereo.format","checkpoint.manual"))
        assertEquals(plan, LabPlan.read(plan.json().byteInputStream()))
        assertFalse("capture.eligible" in plan.steps)
        val review = labObservations.keys.associateWith { "PASS" }
        assertEquals("PENDING", humanVerdict(review - "sync"))
        assertEquals("FAIL", humanVerdict(mapOf("comfort" to "FAIL")))
        assertEquals("SKIP", humanVerdict(review + ("sync" to "SKIP")))
        assertEquals("PASS", humanVerdict(review))
    }

    @Test fun studioPresetsRoundTripWithoutGrantingTransportOrFileAccess() {
        for ((_, plan) in LabPlan.presets) {
            assertEquals(plan, LabPlan.read(plan.json().byteInputStream()))
            assertFalse("playback.cycle" in plan.steps)
            assertTrue(runCatching { LabPlan.read(plan.json().replace("player.ready", "playback.cycle").byteInputStream()) }.isFailure)
        }
    }
    @Test fun historyIsBoundedAndDoesNotRetainResponseText() {
        var rows = ""
        repeat(12) { rows = labHistory(rows, it.toLong(), LabPlan.quick.fingerprint(), 1920, 1080,
            listOf("PASS · private detail", "SKIP", "BLOCKED", "FAIL")) }
        assertEquals(10, rows.lines().size)
        assertTrue(rows.startsWith("11 · 1920×1080 · 1/4 PASS"))
        assertFalse(rows.contains("private"))
    }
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
        val sample = LabSample(512, 348, 3, true, 1, 9, 2, null, 1920, 1080, false, true, false, 1, 0, null, null)
        ZipOutputStream(bytes).use {
            it.labReport("run", mapOf("video.frames" to "BLOCKED"), "PENDING",
                plan = LabPlan.read(valid.byteInputStream()), trace = List(241) { sample },
                picture = mapOf("trial" to mapOf("clarity" to "1.50", "rebuild.effective" to "false")))
        }
        ZipInputStream(bytes.toByteArray().inputStream()).use { zip ->
            for (name in listOf("plan.cvtest", "telemetry.tsv", "steps.tsv", "report.json", "summary.txt", "manifest.json")) {
                assertEquals(name, zip.nextEntry.name)
                val body = zip.readBytes().decodeToString()
                if (name == "report.json" || name == "summary.txt") assertTrue("BLOCKED" in body && "PENDING" in body)
                if (name == "report.json") {
                    val trial = com.google.gson.JsonParser.parseString(body).asJsonObject["picture"].asJsonObject["trial"].asJsonObject
                    assertEquals("1.50", trial["clarity"].asString)
                    assertEquals("false", trial["rebuild.effective"].asString)
                }
                if (name == "manifest.json") {
                    assertTrue(body.contains("BLOCKED") && body.contains("missing"))
                    assertFalse(body.contains("PASS_LISTED_STEPS"))
                }
                if (name == "telemetry.tsv") {
                    assertEquals(241, body.lines().size)
                    assertEquals(LabSample.header, body.lines().first())
                    assertTrue(body.lines().last().contains("9\t2\t\t1920"))
                }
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

    @Test fun shippedPlansRoundTripAndPrivilegeIsVersioned() {
        val folder = java.io.File("../tools/test-lab").takeIf { it.isDirectory } ?: java.io.File("tools/test-lab")
        val presets = folder.resolve("b17").listFiles().orEmpty().filter { it.extension == "cvtest" }
        assertEquals(LabPlan.presets.map { it.second }.toSet(),
            presets.map { file -> file.inputStream().use { LabPlan.read(it) } }.toSet())
        for (index in 1..14) {
            val slot = "R" + index.toString().padStart(2, '0')
            val plan = folder.resolve("$slot.cvtest").inputStream().use { LabPlan.read(it) }
            assertEquals(slot, plan.reference)
            assertEquals(plan, LabPlan.read(plan.json().byteInputStream()))
            assertTrue(runCatching { LabPlan.read(plan.copy(timeoutMs = 99999).json().byteInputStream()) }.isFailure)
        }
        assertTrue(runCatching { LabPlan.read(valid.replace("video.frames", "playback.cycle").byteInputStream()) }.isFailure)
        assertNotEquals(revisionHint("/copy", "one"), revisionHint("/copy", "two"))
    }
}
