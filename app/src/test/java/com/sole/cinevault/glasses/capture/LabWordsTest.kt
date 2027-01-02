package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabWordsTest {
    @Test fun everyCheckHasAPlainName() {
        for (step in LabPlan.actions + LabPlan.checks + "stereo.format") {
            assertFalse(step, labStepName(step).contains('.'))
        }
    }

    @Test fun blockedAndSkippedAreNeverShownAsGood() {
        assertEquals(LabOutcome.NOT_TESTED, labOutcome("BLOCKED · route not reported"))
        assertEquals(LabOutcome.NOT_TESTED, labOutcome("SKIP · no text groups"))
        assertEquals(LabOutcome.NOT_TESTED, labOutcome("CANCELLED"))
        assertEquals(LabOutcome.NOT_TESTED, labOutcome("N/A · ordinary 2D source"))
        assertEquals(LabOutcome.PROBLEM, labOutcome("FAIL · discontinuity"))
        assertEquals(LabOutcome.GOOD, labOutcome("PASS · READY"))
        assertEquals(LabOutcome.WAITING, labOutcome(null))
    }

    @Test fun questionsMatchTheReportAndComeOneByOne() {
        assertEquals(labObservations.keys.toList(), labQuestions.keys.toList())
        val answers = linkedMapOf<String, String>()
        for (id in labQuestions.keys) {
            assertEquals(id, nextLabQuestion(answers))
            answers[id] = "SKIP"
        }
        assertNull(nextLabQuestion(answers))
    }

    @Test fun summaryNeverHidesAProblem() {
        assertEquals("Something needs a look", labSummary(mapOf("a" to "PASS", "b" to "FAIL · x"), "PASS"))
        assertEquals("Something needs a look", labSummary(mapOf("a" to "PASS"), "FAIL"))
        assertTrue(labSummary(mapOf("a" to "PASS", "b" to "BLOCKED"), "PASS").contains("1 not tested"))
        assertEquals("Everything tested is good", labSummary(mapOf("a" to "PASS"), "PASS"))
    }

    @Test fun theSixPresetsAreAllThere() {
        assertEquals(listOf("Playback & Glasses", "Picture Quality", "Audio Studio", "Subtitle Studio", "Capture Studio", "Complete System"),
            LabPlan.presets.map { it.first })
    }
}
