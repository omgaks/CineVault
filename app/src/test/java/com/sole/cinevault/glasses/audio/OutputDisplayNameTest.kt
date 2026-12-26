package com.sole.cinevault.glasses.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class OutputDisplayNameTest {
    private val fallback = "Audio Output"

    @Test
    fun socNodeNameIsNeverShown() {
        assertEquals("External display / HDMI audio",
            outputDisplayName("soc:qcom,msm-ext-disp-audio-codec-rx", OutputType.UNKNOWN, fallback))
        assertEquals("External display / HDMI audio",
            outputDisplayName("soc:qcom,msm-ext-disp-audio-codec-rx", OutputType.HDMI, fallback))
    }

    @Test
    fun aDeviceReportedRayNeoNameIsKept() =
        assertEquals("RayNeo Air 4 Pro", outputDisplayName("RayNeo Air 4 Pro", OutputType.HDMI, fallback))

    @Test
    fun bluetoothAndWiredKeepTheirNames() {
        assertEquals("Pixel Buds", outputDisplayName("Pixel Buds", OutputType.BLUETOOTH, fallback))
        assertEquals("USB-C Headset", outputDisplayName("USB-C Headset", OutputType.WIRED, fallback))
    }

    @Test
    fun plainHdmiNameBecomesARouteDescription() =
        assertEquals("External display / HDMI audio", outputDisplayName("HDMI", OutputType.HDMI, fallback))

    @Test
    fun emptyNameFallsBackByType() {
        assertEquals("Bluetooth audio", outputDisplayName("", OutputType.BLUETOOTH, fallback))
        assertEquals(fallback, outputDisplayName("", OutputType.UNKNOWN, fallback))
    }

    @Test
    fun speakerNameFallsBackToPlainWording() =
        assertEquals("Device speaker", outputDisplayName("", OutputType.SPEAKER, fallback))

    @Test
    fun actualDeviceTypesMapByKind() {
        assertEquals(OutputType.HDMI, actualOutputType(android.media.AudioDeviceInfo.TYPE_HDMI))
        assertEquals(OutputType.SPEAKER, actualOutputType(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals(OutputType.BLUETOOTH, actualOutputType(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(OutputType.WIRED, actualOutputType(android.media.AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(OutputType.UNKNOWN, actualOutputType(-1))
    }
}
