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

    @Test fun controllerRequestsOnlyOnChangeAndReleasesOnce() {
        val wired = CineAudioRouteDevice(4, CineAudioRouteKind.WIRED, "Wired")
        val hdmi = CineAudioRouteDevice(5, CineAudioRouteKind.HDMI, "TV")
        var available = devices + wired + hdmi
        val requests = mutableListOf<Int?>()
        val controller = CineAudioRouteController({ available }, { requests.add(it); it }, {})
        controller.bind(true, null)
        controller.choose(wireless)
        controller.bind(false, null)
        controller.bind(true, "Cast")
        controller.choose(wired)
        controller.bind(true, null)
        controller.choose(wired)
        available = listOf(speaker, hdmi)
        controller.bind(true, null)
        assertNull(controller.manual)
        controller.releaseToSystem()
        controller.releaseToSystem()
        controller.choose(hdmi)
        assertEquals(listOf(1, 2, null, 2, 4, 5, null), requests)
    }

    @Test fun vanishedSinkCannotBeReportedAsConfirmed() {
        val controller = CineAudioRouteController({ devices }, { null }, {})
        controller.bind(false, null)
        controller.choose(wireless)
        assertNull(controller.manual)
        assertTrue(controller.feedback.contains("unavailable"))
    }
}
