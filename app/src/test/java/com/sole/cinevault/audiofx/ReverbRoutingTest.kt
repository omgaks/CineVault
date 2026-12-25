package com.sole.cinevault.audiofx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-09: output-mix reverb, CineVault's own send only, requested vs applied reported apart. */
class ReverbRoutingTest {
    private class FakeReverb(
        override val id: Int = 42,
        var control: Boolean = true,
        var rejects: Boolean = false,
        var reportsBack: Short? = null,
        var throwsOnApply: Boolean = false,
    ) : ReverbEffectHandle {
        var preset: Short = 0
        var enabled = false
        var applies = 0
        var released = false
        override fun hasControl() = control
        override fun apply(preset: Short, enabled: Boolean): Boolean {
            if (throwsOnApply) throw IllegalStateException("dead")
            applies++
            if (rejects) return false
            this.preset = preset
            this.enabled = enabled
            return true
        }
        override fun readPreset(): Short? = reportsBack ?: preset
        override fun release() { released = true }
    }

    private val presets: List<Short> = AudioFxController.REVERB_PRESETS.map { it.first }.filter { it != NONE }

    @Test
    fun everyListedPresetIsAppliedAndAttachedWithItsReadBackValue() {
        presets.forEach { preset ->
            val fake = FakeReverb()
            val decision = ReverbRouting.decide(fake, preset, studioEnabled = true)
            assertEquals("preset $preset", ReverbState.APPLIED, decision.state)
            assertEquals(ReverbSend.Attach(42, ReverbRouting.SEND_LEVEL), decision.send)
            assertEquals(preset, fake.preset)
            assertTrue(fake.enabled)
        }
        assertEquals(6, presets.size) // Small/Medium/Large Room, Medium/Large Hall, Plate
    }

    @Test
    fun noneOrStudioOffDetachesAndSilencesOurInstance() {
        val fake = FakeReverb().also { it.apply(3, true) }
        assertEquals(ReverbDecision(ReverbState.OFF, ReverbSend.Detach), ReverbRouting.decide(fake, NONE, true))
        assertEquals(NONE, fake.preset)
        val again = FakeReverb().also { it.apply(3, true) }
        assertEquals(ReverbState.OFF, ReverbRouting.decide(again, 3, studioEnabled = false).state)
        assertEquals(false, again.enabled)
    }

    @Test
    fun anEffectAnotherAppControlsIsNeverChanged() {
        val other = FakeReverb(control = false)
        val decision = ReverbRouting.decide(other, 3, true)
        assertEquals(ReverbState.IN_USE_ELSEWHERE, decision.state)
        assertEquals(ReverbSend.Detach, decision.send)
        assertEquals(0, other.applies)
        // Turning reverb off must not reset someone else's effect either.
        ReverbRouting.decide(other, NONE, true)
        assertEquals(0, other.applies)
    }

    @Test
    fun anUnavailableEffectIsReportedUnsupportedNotActive() {
        val decision = ReverbRouting.decide(null, 5, true)
        assertEquals(ReverbState.UNSUPPORTED, decision.state)
        assertEquals(ReverbSend.Detach, decision.send)
    }

    @Test
    fun aRejectedOrMismatchedPresetIsNeverShownAsApplied() {
        assertEquals(ReverbState.FAILED, ReverbRouting.decide(FakeReverb(rejects = true), 2, true).state)
        assertEquals(ReverbState.FAILED, ReverbRouting.decide(FakeReverb(reportsBack = 1), 6, true).state)
        assertEquals(ReverbState.FAILED, ReverbRouting.decide(FakeReverb(throwsOnApply = true), 2, true).state)
    }

    @Test
    fun switchingPresetsReappliesTheSameInstanceWithoutGrowth() {
        val fake = FakeReverb()
        presets.forEach { ReverbRouting.decide(fake, it, true) }
        presets.reversed().forEach { ReverbRouting.decide(fake, it, true) }
        assertEquals(presets.size * 2, fake.applies)
        assertEquals(false, fake.released) // release belongs to the controller's detach path only
    }

    @Test
    fun labelsDistinguishRequestedFromApplied() {
        assertTrue(ReverbRouting.label(ReverbState.APPLIED).startsWith("Applied"))
        ReverbState.entries.filter { it != ReverbState.APPLIED && it != ReverbState.OFF }.forEach {
            assertTrue(ReverbRouting.label(it).startsWith("Not"))
        }
    }

    private companion object { const val NONE: Short = 0 }
}
