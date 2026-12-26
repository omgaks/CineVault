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

    @Test fun requireCurrentPlaybackAndExplicitAction() {
        val service = "urn:schemas-upnp-org:service:AVTransport:1"
        val xml = """<u:GetCurrentTransportActionsResponse xmlns:u="$service"><Actions>Play, Pause, Stop,Seek</Actions></u:GetCurrentTransportActionsResponse>"""
        val supported = parseCurrentActions(xml, service)
        assertEquals(setOf("Play", "Pause"), supported)
        assertEquals("Play", transportButton("PAUSED_PLAYBACK", supported))
        assertEquals("Pause", transportButton("PLAYING", supported))
        assertNull(transportButton("STOPPED", supported))
        assertNull(transportButton("PLAYING", setOf("Play")))
        assertTrue(parseCurrentActions(xml, "other").isEmpty())
        assertTrue(parseCurrentActions("<!DOCTYPE node>" + xml, service).isEmpty())
    }
}
