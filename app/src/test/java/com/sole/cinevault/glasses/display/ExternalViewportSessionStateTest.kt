package com.sole.cinevault.glasses.display

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ExternalViewportSessionStateTest {
    @Test fun newTitleStartsCenteredAndDisplayRebindKeepsOnlyItsOwnTransform() {
        val view = ExternalViewportSessionState
        var writes = 0
        try {
            view.bindProfile("A", ExternalViewportTransform(.6f)) { writes++ }
            view.beginMovie()
            assertEquals(ExternalViewportTransform(), view.transform)
            view.size(.85f)
            view.unbindProfile("A")
            view.bindProfile("A", ExternalViewportTransform(.6f)) { writes++ }
            assertEquals(.85f, view.transform.scale, .001f)
            view.beginMovie()
            assertEquals(1f, view.transform.scale, .001f)
            assertEquals(0, writes)
        } finally { view.endMovie() }
    }

    @Before
    fun setUp() {
        ExternalViewportSessionState.unbindProfile(null)
        ExternalViewportSessionState.reset()
        ExternalViewportSessionState.updateViewportSize(1920, 1080)
    }

    @After
    fun tearDown() {
        ExternalViewportSessionState.unbindProfile(null)
        ExternalViewportSessionState.reset()
        ExternalViewportSessionState.updateViewportSize(0, 0)
    }

    @Test
    fun bindingProfileRestoresSavedViewportThroughSafetyPolicy() {
        ExternalViewportSessionState.bindProfile(
            profileName = "Example Glasses",
            restoredTransform = ExternalViewportTransform(5f, 9999f, -9999f),
            onTransformChanged = null,
        )

        assertEquals(2f, ExternalViewportSessionState.transform.scale, 0.0001f)
        assertEquals(960f, ExternalViewportSessionState.transform.panX, 0.0001f)
        assertEquals(-540f, ExternalViewportSessionState.transform.panY, 0.0001f)
    }

    @Test
    fun gestureChangesArePublishedToBoundProfile() {
        var persisted: ExternalViewportTransform? = null
        ExternalViewportSessionState.bindProfile(
            profileName = "Example Glasses",
            restoredTransform = ExternalViewportTransform(scale = 0.95f),
            onTransformChanged = { persisted = it },
        )

        ExternalViewportSessionState.applyGesture(1.2f, 100f, 50f)

        assertEquals(ExternalViewportSessionState.transform, persisted)
    }

    @Test
    fun switchingProfilesRestoresEachDisplaysOwnTransform() {
        ExternalViewportSessionState.bindProfile(
            "Display A",
            ExternalViewportTransform(scale = 0.90f),
            null,
        )
        assertEquals(0.90f, ExternalViewportSessionState.transform.scale, 0.0001f)

        ExternalViewportSessionState.bindProfile(
            "Display B",
            ExternalViewportTransform(scale = 0.95f),
            null,
        )
        assertEquals(0.95f, ExternalViewportSessionState.transform.scale, 0.0001f)
    }

    @Test
    fun reducedViewportCanMoveOnlyWithinTheFreeSpace() {
        ExternalViewportSessionState.applyGesture(0.5f, 5000f, -5000f)
        assertEquals(0.5f, ExternalViewportSessionState.transform.scale, 0.0001f)
        assertEquals(480f, ExternalViewportSessionState.transform.panX, 0.0001f)
        assertEquals(-270f, ExternalViewportSessionState.transform.panY, 0.0001f)
    }

    @Test
    fun zoomIsLimitedToHalfAndDouble() {
        ExternalViewportSessionState.applyGesture(0.1f, 0f, 0f)
        assertEquals(0.5f, ExternalViewportSessionState.transform.scale, 0.0001f)
        ExternalViewportSessionState.applyGesture(100f, 0f, 0f)
        assertEquals(2f, ExternalViewportSessionState.transform.scale, 0.0001f)
    }

    @Test
    fun padPanIsAFractionOfTheGlassesPicture() {
        ExternalViewportSessionState.applyGesture(2f, 0f, 0f)
        ExternalViewportSessionState.applyPadGesture(1f, 0.25f, -0.1f)
        assertEquals(480f, ExternalViewportSessionState.transform.panX, 0.0001f)
        assertEquals(-108f, ExternalViewportSessionState.transform.panY, 0.0001f)
    }

    @Test
    fun enlargedViewportPanIsClampedToVisibleDisplayBounds() {
        ExternalViewportSessionState.applyGesture(2f, 5000f, -5000f)
        assertEquals(2f, ExternalViewportSessionState.transform.scale, 0.0001f)
        assertEquals(960f, ExternalViewportSessionState.transform.panX, 0.0001f)
        assertEquals(-540f, ExternalViewportSessionState.transform.panY, 0.0001f)
    }
}
