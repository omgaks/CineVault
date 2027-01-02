package com.sole.cinevault.glasses.engine

import org.junit.Assert.*
import org.junit.Test

/** Simulated transitions only. Nothing here proves how real glasses behave. */
class GlassesEngineTest {
    private fun d(id: Int = 2, w: Int = 1920, name: String? = "XRGF39", key: String? = "model.AAA.1") = DisplayFacts(id, name, key, w, 1080)
    private fun engine() = GlassesEngine(knownGlasses = { it == "XRGF39" })
    private val viture = Mocks.viture()
    private fun sim() = GlassesEngine(listOf(Mocks.rayNeo(), Mocks.xreal(), viture), simulation = true)
    private fun v(id: Int = 5, w: Int = 1920) = d(id, w, "MOCK VITURE", "model.MCK.V")
    private fun GlassesEngine.asked3d(at: Long = 10) = apply { on(Added(v(), 0)); on(UserAsksFor(EyeMode.FULL_SBS, at)) }

    @Test fun attachAndDetach() {
        val e = engine()
        e.on(Added(d(), 0))
        assertEquals(Phase.READY, e.state.phase)
        assertEquals(ModeClaim(EyeMode.ORDINARY_FRAME, Evidence.OBSERVED_BY_ANDROID), e.state.mode)
        e.on(Removed(2, 10))
        assertEquals(Phase.DISCONNECTED, e.state.phase)
        assertEquals(EyeMode.UNKNOWN, e.state.mode.mode)
    }

    @Test fun modeChangeOnTheSameDisplayKeepsTheAttachment() {
        val e = engine()
        e.on(Added(d(), 0)); e.on(Changed(d(w = 3840), 5))
        assertEquals(1L, e.state.attachment)
        assertEquals(Link.MODE_CHANGE, e.state.link)
        assertEquals(ModeClaim(EyeMode.FULL_SBS, Evidence.OBSERVED_BY_ANDROID), e.state.mode)
        e.on(Changed(d(w = 0), 6)) // window being rebuilt
        assertEquals(EyeMode.FULL_SBS, e.state.mode.mode)
    }

    @Test fun readdIn3dWithTheSameOrAnotherId() {
        for (id in listOf(2, 3)) {
            val e = engine()
            e.on(Added(d(), 0)); e.on(Removed(2, 100)); e.on(Added(d(id, 3840), 1_500))
            assertEquals(2L, e.state.attachment)
            assertEquals(Link.QUICK_SAME_PRODUCT, e.state.link)
            assertEquals(EyeMode.FULL_SBS, e.state.mode.mode)
        }
    }

    @Test fun quickReconnectNeverImpliesAMode() {
        val e = engine()
        e.on(Added(d(w = 3840), 0)); e.on(Removed(2, 100)); e.on(Added(d(), 300))
        assertEquals(EyeMode.ORDINARY_FRAME, e.state.mode.mode)
        assertEquals(Phase.GUIDED, e.state.phase)
        assertTrue(e.state.promptReturnTo3d(filmShown = true, filmAllows3d = true))
        assertFalse(e.state.promptReturnTo3d(filmShown = true, filmAllows3d = false))
        e.on(Changed(d(w = 3840), 900))
        assertEquals(Phase.READY, e.state.phase)
        assertFalse(e.state.had3d)
    }

    @Test fun slowReturnOrAnotherProductForgetsEarlier3d() {
        for (back in listOf(Added(d(), 60_000), Added(d(key = "model.BBB.2"), 300))) {
            val e = engine()
            e.on(Added(d(w = 3840), 0)); e.on(Removed(2, 100)); e.on(back)
            assertFalse(e.state.had3d)
            assertEquals(Phase.READY, e.state.phase)
        }
    }

    @Test fun mergedRemoveAndAddWithTheSameIdIsANewAttachment() {
        val e = engine()
        e.on(Added(d(), 0)); e.on(UserSaysMode(EyeMode.HALF_SBS, 5)); e.on(Added(d(), 10))
        assertEquals(2L, e.state.attachment)
        assertNull(e.state.user)
    }

    @Test fun mergedUpdateSeenOnlyAsASnapshot() {
        val e = engine()
        e.on(Added(d(2), 0)); e.on(Snapshot(listOf(d(3, 3840)), 10))
        assertEquals(3, e.state.display?.id)
        assertEquals(2L, e.state.attachment)
    }

    @Test fun addBeforeRemoveMovesToTheNewDisplay() {
        val e = engine()
        e.on(Added(d(2), 0)); e.on(Added(d(3, 3840), 10))
        assertEquals(2, e.state.display?.id)
        e.on(Removed(2, 20))
        assertEquals(3, e.state.display?.id)
        assertEquals(EyeMode.FULL_SBS, e.state.mode.mode)
    }

    @Test fun unknownDisplayIsAskedOnceAndTheAnswerSurvivesAQuickReturn() {
        val e = engine()
        val odd = d(name = "HDMI", key = null)
        e.on(Added(odd, 0))
        assertEquals(Phase.IDENTIFYING, e.state.phase)
        e.on(UserSaysKind(DisplayKind.GLASSES, 5))
        e.on(Removed(2, 10)); e.on(Added(odd.copy(id = 7, width = 3840), 900))
        assertEquals(DisplayKind.GLASSES, e.state.kind)
        assertEquals(Link.QUICK_UNPROVEN, e.state.link)
        assertTrue(e.state.kinds.isEmpty()) // nothing saved without a model
        e.on(Removed(7, 1_000)); e.on(Added(odd, 60_000))
        assertEquals(Phase.IDENTIFYING, e.state.phase)
    }

    @Test fun aTvIsNeverTreatedAsGlasses() {
        val e = engine()
        e.on(Added(d(name = "TV", key = null, w = 3840), 0)); e.on(UserSaysKind(DisplayKind.TV, 1))
        e.on(UserSaysMode(EyeMode.FULL_SBS, 2)); e.on(UserAsksFor(EyeMode.FULL_SBS, 3))
        assertEquals(Phase.PLAIN_SCREEN, e.state.phase)
        assertNull(e.state.user); assertNull(e.state.pending)
    }

    @Test fun userOverrideWinsUntilTheShapeChanges() {
        val e = engine()
        e.on(Added(d(), 0)); e.on(UserSaysMode(EyeMode.HALF_SBS, 1))
        assertEquals(ModeClaim(EyeMode.HALF_SBS, Evidence.CONFIRMED_BY_USER), e.state.mode)
        e.on(Changed(d(w = 3840), 2))
        assertEquals(Evidence.OBSERVED_BY_ANDROID, e.state.mode.evidence)
    }

    @Test fun genericAndUndocumentedDevicesAreNeverCommanded() {
        val e = engine()
        e.on(Added(d(), 0)); e.on(UserAsksFor(EyeMode.FULL_SBS, 1))
        assertEquals(Phase.GUIDED, e.state.phase); assertNull(e.state.pending)
        val rayneo = Mocks.rayNeo(); val xreal = Mocks.xreal()
        for ((mock, name) in listOf(rayneo to "MOCK RAYNEO", xreal to "MOCK XREAL")) {
            val s = GlassesEngine(listOf(mock), simulation = true)
            s.on(Added(d(name = name), 0)); s.on(UserAsksFor(EyeMode.FULL_SBS, 1))
            assertEquals(Phase.GUIDED, s.state.phase); assertTrue(mock.requests.isEmpty())
        }
    }

    @Test fun mocksAreRefusedOutsideASimulation() {
        val e = GlassesEngine(listOf(viture), knownGlasses = { true })
        e.asked3d()
        assertEquals("generic", e.adapter().id); assertTrue(viture.requests.isEmpty())
    }

    @Test fun documentationAloneDoesNotAllowARealCommand() {
        class Real(val claims: Set<Evidence>) : GlassesAdapter by viture {
            override val simulated = false
            override fun capabilities(display: DisplayFacts) = claims.map { CapabilityClaim(Capability.SET_MODE, it) }.toSet()
        }
        assertFalse(mayCommand(Real(setOf(Evidence.DOCUMENTED)), v(), simulation = true))
        assertFalse(mayCommand(Real(setOf(Evidence.CONFIRMED_BY_HARDWARE)), v(), simulation = true))
        assertTrue(mayCommand(Real(setOf(Evidence.DOCUMENTED, Evidence.CONFIRMED_BY_HARDWARE)), v(), simulation = false))
    }

    @Test fun aReplyMustAgreeWithTheScreen() {
        val e = sim().asked3d()
        viture.answer(Outcome.CONFIRMED)
        assertEquals(Phase.SWITCHING, e.state.phase) // still 1920 wide
        assertEquals(EyeMode.ORDINARY_FRAME, e.state.mode.mode)
        e.on(Changed(v(w = 3840), 500))
        assertEquals(Phase.READY, e.state.phase)
        assertEquals(Evidence.OBSERVED_BY_ANDROID, e.state.mode.evidence)
    }

    @Test fun leavingTheWideShapeEndsA2dRequestWithoutClaiming2d() {
        val e = sim()
        e.on(Added(v(w = 3840), 0)); e.on(UserAsksFor(EyeMode.TWO_D, 1)); viture.answer(Outcome.SENT_UNCONFIRMED)
        e.on(Changed(v(), 500))
        assertEquals(Phase.READY, e.state.phase); assertNull(e.state.pending)
        assertEquals(EyeMode.ORDINARY_FRAME, e.state.mode.mode)
    }

    @Test fun simulatedReadbackIsNeverCalledHardware() {
        val e = sim()
        e.on(Added(v(), 0)); e.on(UserAsksFor(EyeMode.HALF_SBS, 1)); viture.answer(Outcome.CONFIRMED)
        assertEquals(ModeClaim(EyeMode.HALF_SBS, Evidence.SIMULATED), e.state.mode)
        assertTrue("simulated" in statusLine(e.state, ""))
    }

    @Test fun timeoutGuidesSendsNothingAgainAndIgnoresALateReply() {
        val e = sim().asked3d()
        viture.answer(Outcome.SENT_UNCONFIRMED)
        e.on(Tick(4_009)); assertEquals(Phase.SWITCHING, e.state.phase)
        e.on(Tick(4_010)); assertEquals(Phase.GUIDED, e.state.phase)
        viture.answer(Outcome.CONFIRMED)
        assertEquals(EyeMode.ORDINARY_FRAME, e.state.mode.mode)
        assertEquals(1, viture.requests.size)
    }

    @Test fun refusalIsNotRepeatedDuringThatConnection() {
        val e = sim().asked3d()
        viture.answer(Outcome.DENIED)
        assertEquals(Phase.GUIDED, e.state.phase); assertFalse(e.canSwitch())
        e.on(UserAsksFor(EyeMode.FULL_SBS, 50)); assertEquals(1, viture.requests.size)
        e.on(Removed(5, 60)); e.on(Added(v(), 90)); assertTrue(e.canSwitch())
    }

    @Test fun anAdapterThatThrowsEndsInGuidance() {
        val bad = object : GlassesAdapter by viture {
            override fun request(request: ModeRequest, reply: (Outcome) -> Unit): Unit = throw IllegalStateException("x")
        }
        assertEquals(Phase.GUIDED, GlassesEngine(listOf(bad), simulation = true).asked3d().state.phase)
    }

    @Test fun reconnectDuringASwitchDropsTheOldRequest() {
        val e = sim().asked3d()
        e.on(Removed(5, 20)); e.on(Added(v(), 40))
        viture.answer(Outcome.CONFIRMED) // belongs to the earlier attachment
        assertEquals(EyeMode.ORDINARY_FRAME, e.state.mode.mode)
        assertNull(e.state.pending); assertEquals(1, viture.requests.size)
        assertEquals(Phase.GUIDED, e.state.phase)
    }

    @Test fun anOldReplyCannotCompleteANewerRequest() {
        val e = sim()
        e.on(Added(v(), 0)); e.on(UserAsksFor(EyeMode.HALF_SBS, 1))
        e.on(Removed(5, 20)); e.on(Added(v(), 40)); e.on(UserAsksFor(EyeMode.HALF_SBS, 50))
        viture.answer(Outcome.CONFIRMED, index = 0)
        assertEquals(Phase.SWITCHING, e.state.phase); assertNull(e.state.reported)
        viture.answer(Outcome.CONFIRMED, index = 1)
        assertEquals(EyeMode.HALF_SBS, e.state.mode.mode)
    }

    @Test fun restartKeepsTheKindButNoModeOrOverride() {
        val first = GlassesEngine()
        first.on(Added(d(name = "X"), 0)); first.on(UserSaysKind(DisplayKind.GLASSES, 1)); first.on(UserSaysMode(EyeMode.HALF_SBS, 2))
        val again = GlassesEngine(savedKinds = first.state.kinds)
        again.on(Snapshot(listOf(d(name = "X")), 0))
        assertEquals(Phase.READY, again.state.phase); assertEquals(Link.FIRST, again.state.link)
        assertEquals(EyeMode.ORDINARY_FRAME, again.state.mode.mode); assertNull(again.state.user)
    }

    @Test fun audioAndPictureNeverDecideEachOther() {
        val e = engine()
        e.on(AudioChanged(AudioKind.GLASSES, 0)); assertEquals(Phase.DISCONNECTED, e.state.phase)
        e.on(Added(d(), 1)); e.on(AudioChanged(AudioKind.BLUETOOTH, 2)); e.on(Changed(d(w = 3840), 3))
        assertEquals(AudioKind.BLUETOOTH, e.state.audio); assertEquals(EyeMode.FULL_SBS, e.state.mode.mode)
        e.on(AudioChanged(AudioKind.GLASSES, 4)); e.on(Removed(2, 5))
        assertEquals(AudioKind.UNKNOWN, e.state.audio)
    }

    @Test fun registryKnowsWhenTheShapeCannotDecide() {
        val r = ModeRegistry().add(ModeEntry("one", EyeMode.TWO_D, 1920, 1080, Evidence.DOCUMENTED))
            .add(ModeEntry("one", EyeMode.HALF_SBS, 1920, 1080, Evidence.DOCUMENTED))
            .add(ModeEntry("one", EyeMode.FULL_SBS, 3840, 1080, Evidence.DOCUMENTED))
        assertTrue(r.ambiguous("one", 1920, 1080)); assertFalse(r.ambiguous("one", 3840, 1080))
    }

    @Test fun statusLineSaysHowTheAppKnows() {
        val e = engine()
        e.on(Added(d(w = 3840), 0))
        assertEquals("Glasses · 3D, seen from the screen shape", statusLine(e.state, e.adapter().guide))
        e.on(UserSaysMode(EyeMode.TWO_D, 1))
        assertEquals("Glasses · 2D, set by you", statusLine(e.state, e.adapter().guide))
    }
}
