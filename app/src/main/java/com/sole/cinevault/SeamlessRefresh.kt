package com.sole.cinevault

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.sole.cinevault.profiles.ProfileStore

private const val KEY = "seamless"

/** Match Media3's default. No display ID or forced mode is persisted on either display. */
@Composable
private fun refreshPreference(): Pair<Boolean, (Boolean) -> Unit> {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences(ProfileStore.scoped("frame_policy"), 0)
    var enabled by remember(prefs) { mutableStateOf(prefs.getBoolean(KEY, true)) }
    DisposableEffect(prefs) {
        val callback = SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
            if (key == KEY || key == null) enabled = store.getBoolean(KEY, true)
        }
        prefs.registerOnSharedPreferenceChangeListener(callback)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(callback) }
    }
    return enabled to { value -> prefs.edit().putBoolean(KEY, value).apply() }
}

@Composable
internal fun RefreshControl() {
    if (Build.VERSION.SDK_INT < 30) return
    val (enabled, update) = refreshPreference()
    androidx.compose.material3.Text("Match movie refresh rate · seamless changes only. Android and the display decide availability.")
    androidx.compose.material3.OutlinedButton(onClick = { update(!enabled) }) {
        androidx.compose.material3.Text(if (enabled) "Seamless matching on" else "Seamless matching off")
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun BindRefreshPreference(player: ExoPlayer) {
    if (Build.VERSION.SDK_INT < 30) return
    val enabled = refreshPreference().first
    LaunchedEffect(player, enabled) {
        player.setVideoChangeFrameRateStrategy(if (enabled) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
            else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
        com.sole.cinevault.glasses.GlassesTrace.event("refresh preference seamless=$enabled")
    }
}
