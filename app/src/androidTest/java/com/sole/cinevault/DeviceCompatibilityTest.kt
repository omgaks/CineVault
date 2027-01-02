package com.sole.cinevault

import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class DeviceCompatibilityTest {
    @Test
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun loadPlaybackAndSpeechLibrariesInInstalledProcess() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(FfmpegLibrary.isAvailable())
        assertFalse(FfmpegLibrary.getVersion().isNullOrEmpty())
        assertTrue(DeviceCapabilities.speechAvailable)
        if (context.packageManager.hasSystemFeature("amazon.hardware.fire_tv")) {
            assertTrue(com.sole.cinevault.tvmode.TelevisionModeDetector.isRunningOnTelevision(context))
        }
    }
}
