package com.sole.cinevault

import androidx.media3.exoplayer.ExoPlayer
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.glasses.audio.*
import org.junit.Assert.*
import org.junit.Test

class AudioOutputDeviceTest {
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    @Test fun realPlayerPreferenceDoesNotStartPlaybackOrChangeReceiverOwnership() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val player = ExoPlayer.Builder(context).build()
            val controller = CineAudioRouteController(context, player)
            try {
                controller.bind(false, null)
                val choice = controller.outputs.firstOrNull()
                controller.choose(choice)
                val previous = controller.manual
                controller.bind(true, "Receiver handover")
                controller.choose(null)
                assertEquals(previous, controller.manual)
                assertFalse(player.playWhenReady)
                assertEquals(0, player.mediaItemCount)
                controller.bind(false, null)
                controller.choose(null)
                assertNull(controller.manual)
                controller.releaseToSystem()
                controller.choose(choice)
                assertNull(controller.manual)
            } finally {
                player.release()
            }
        }
    }
}
