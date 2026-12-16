package com.sole.cinevault

import android.content.Context
import android.content.ContextWrapper
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.casting.CastPlaybackCoordinator
import com.sole.cinevault.casting.CastSessionOwner
import com.sole.cinevault.network.DlnaForegroundOwner
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real main looper and Media3 delegate, without sending traffic to a TV. */
@RunWith(AndroidJUnit4::class)
class ReceiverLifecycleTest {
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    @Test fun remoteCommandsCannotStartOrReplaceHostPlayer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            check(CineVaultPlayerHolder.transport == null)
            val host = ExoPlayer.Builder(context).build()
            val cast = CastSessionOwner(context)
            val dlna = DlnaForegroundOwner(context)
            try {
                val transport = ReceiverTransport({ host }, cast, dlna) { emptyList() }
                CineVaultPlayerHolder.transport = transport
                val controller = CineVaultForwardingPlayer(host)
                val movie = CastSessionOwner.MovieIdentity("episode", "Episode", "/test")
                cast.acceptInitialPhase(cast.sessionRevision, movie, CastPlaybackCoordinator.Phase.PAUSED)
                cast.acceptSample(cast.sessionRevision, movie, CastSessionOwner.ReceiverState(
                    CastSessionOwner.ReceiverStatus.PAUSED, 25000L, 90000L, null, null,
                ), false)
                controller.play()
                controller.seekTo(42000L)
                assertFalse(host.playWhenReady)
                assertEquals(25000L, controller.currentPosition)
                assertFalse(controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS))
                assertFalse(controller.availableCommands.contains(Player.COMMAND_SET_MEDIA_ITEM))
                cast.stop()
                assertFalse(host.playWhenReady)
                controller.play()
                assertTrue(host.playWhenReady)
            } finally {
                CineVaultPlayerHolder.transport = null
                cast.close()
                dlna.close()
                host.release()
            }
        }
    }

    @Test fun watchedMarkerIsIndependentOfReplayPositionAndTitleIdentity() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "receiver-test-" + java.util.UUID.randomUUID()
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(key: String, mode: Int) = app.getSharedPreferences(name, mode)
        }
        try {
            val titles = listOf("/series/1", "/series/2")
            CompletedTitles.mark(isolated, titles.first())
            assertEquals(0L, startupPosition(120000L, 120000L))
            assertEquals(115000L, startupPosition(115000L, 120000L))
            assertEquals(setOf(titles.first()), CompletedTitles.matches(isolated, titles))
            assertFalse(app.getSharedPreferences(name, Context.MODE_PRIVATE).all.keys.any { it in titles })
        } finally {
            app.deleteSharedPreferences(name)
        }
    }
}
