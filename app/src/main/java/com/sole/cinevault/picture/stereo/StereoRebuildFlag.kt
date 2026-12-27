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
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        requested = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun set(context: Context, on: Boolean) {
        loaded = true
        requested = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
    }
}
