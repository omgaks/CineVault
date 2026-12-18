package com.sole.cinevault

import com.sole.cinevault.network.*
import org.junit.Assert.*
import org.junit.Test

class IndependentAudioRemoteTest {
    @Test fun requireFreshEndpointAndService() {
        val service = DlnaService("RenderingControl", "/audio")
        val original = DiscoveredDlnaRenderer(DlnaDevice("uuid:one", "http://tv/device"),
            DlnaRendererDescription("TV", null, null, DlnaService("AVTransport", "/av"), service))
        assertTrue(original.sameAudioEndpoint(original.copy(transportState = "PLAYING")))
        assertFalse(original.sameAudioEndpoint(original.copy(device = original.device.copy(usn = "uuid:two"))))
        assertFalse(original.sameAudioEndpoint(original.copy(device = original.device.copy(location = "http://other/device"))))
        assertFalse(original.sameAudioEndpoint(original.copy(description = original.description.copy(renderingControl = null))))
    }

    @Test fun requireKnownVolumeAndClampSmallSteps() {
        assertNull(steppedVolume(null, 5))
        assertNull(steppedVolume(101, -5))
        assertNull(steppedVolume(45, 50))
        assertEquals(0, steppedVolume(2, -5))
        assertEquals(100, steppedVolume(98, 5))
    }
}
