package com.sole.cinevault.glasses.audio

import org.junit.Assert.*
import org.junit.Test

class AudioPreferenceTest {
    private val speaker = CineAudioRouteDevice(3, CineAudioRouteKind.BUILTIN, "Tablet")
    private val glasses = CineAudioRouteDevice(1, CineAudioRouteKind.GLASSES, "USB")
    private val wireless = CineAudioRouteDevice(2, CineAudioRouteKind.BLUETOOTH, "Headphones")
    private val devices = listOf(speaker, glasses, wireless)

    @Test fun manualSurvivesProjectionAndHotplugButCannotOverrideReceiver() {
        for (project in listOf(true, false)) {
            assertEquals(3, resolveOutput(devices, project, speaker, 2, false))
            assertNull(resolveOutput(devices, project, speaker, 2, true))
        }
    }

    @Test fun disconnectedOrRecycledChoiceFallsBack() {
        assertNull(retainedOutput(wireless, listOf(wireless.copy(name = "Replacement"))))
        assertNull(retainedOutput(speaker.copy(isSink = false), devices))
        assertEquals(1, resolveOutput(devices - wireless, true, wireless, 2, false))
        assertNull(resolveOutput(devices - wireless, false, wireless, 2, false))
        assertEquals(2, resolveOutput(devices, true, null, 2, false))
    }
}
