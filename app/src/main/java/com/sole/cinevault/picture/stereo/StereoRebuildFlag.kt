package com.sole.cinevault.picture.stereo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * StereoVision Advanced (experimental). The only switch for [HalfSbsRebuildEffect]: off by default, one
 * setting for the device, changed only from the Intelligence Lab. Off means the effect is never created
 * and the picture chain is the same as without this feature.
 */
internal object StereoRebuildFlag {
    private const val PREFS = "cinevault_stereovision_lab"
    private const val KEY = "half_sbs_rebuild"
    var requested by mutableStateOf(false)
        private set
    var preferred by mutableStateOf<StereoTier?>(null)
        private set

    fun prefer(context: Context, tier: StereoTier?) {
        load(context)
        preferred = tier
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putString("preferred", tier?.name) }
    }

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        preferred = StereoTier.entries.firstOrNull { it.name == prefs.getString("preferred", null) }
        requested = prefs.getBoolean(KEY, false)
    }

    fun set(context: Context, on: Boolean) {
        loaded = true
        requested = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
    }
}
