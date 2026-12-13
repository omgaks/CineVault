package com.sole.cinevault.glasses.stereo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Remembers the 3D choice. State-backed so changing it in Settings updates a playing film. */
internal object StereoModePrefs {
    private const val PREFS = "cinevault_glasses_stereo"
    private const val KEY = "mode"
    private const val SWAP_KEY = "swap_tab_eyes"
    @Volatile var swapTopBottomEyes = false
        private set
    var swapEyesSelected by mutableStateOf(false)
        private set

    fun setSwapEyes(context: Context, enabled: Boolean) {
        load(context)
        swapTopBottomEyes = enabled
        swapEyesSelected = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(SWAP_KEY, enabled).apply()
    }

    private var loaded = false
    var choice by mutableStateOf(StereoModeChoice.AUTO)
        private set

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        swapTopBottomEyes = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(SWAP_KEY, false)
        swapEyesSelected = swapTopBottomEyes
        choice = StereoModeChoice.fromStored(
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        )
    }

    fun set(context: Context, value: StereoModeChoice) {
        loaded = true
        choice = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, value.stored).apply()
    }
}
