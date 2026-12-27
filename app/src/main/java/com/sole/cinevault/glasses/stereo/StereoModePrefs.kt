package com.sole.cinevault.glasses.stereo

import android.content.Context
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Remembers the 3D choice. State-backed so changing it in Settings updates a playing film. */
internal object StereoModePrefs {
    private const val PREFS = "cinevault_glasses_stereo"
    private const val KEY = "mode"
    private const val SWAP_KEY = "swap_tab_eyes"
    private val order = EyeOrder()
    val swapRevision get() = order.revision
    @Volatile var swapTopBottomEyes = false
        private set(value) {
            order.update(value)
            field = value
        }
    var swapEyesSelected by mutableStateOf(false)
        private set

    var packing by mutableStateOf(PackingChoice.AUTO)
        private set

    var autoSelected by mutableStateOf(true)
        private set

    // Auto consumes the confirmation for this file. Forget is a distinct reversible action.
    fun forgetPacking(context: Context) {
        packing = PackingChoice.AUTO
        autoSelected = true
        val key = titleKey ?: return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            remove("packing_$key")
            remove("auto_$key")
            remove("asked_$key")
        }
        confirmedRevision++
    }

    fun selectPacking(context: Context, selection: PackingChoice) {
        autoSelected = selection == PackingChoice.AUTO
        if (!autoSelected) packing = selection
        val key = titleKey ?: return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("auto_$key", autoSelected)
            if (!autoSelected) putString("packing_$key", selection.name)
        }
        confirmedRevision++
    }

    /** Bumped when a file's confirmed layout changes, so 3D Cinema and the version list follow. */
    var confirmedRevision by mutableStateOf(0)
        private set

    /** The user's confirmed layouts for any files, read once: path -> choice (null = none). */
    fun confirmedLookup(context: Context): (String) -> PackingChoice? {
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .filterKeys { it.startsWith("packing_") }
        if (saved.isEmpty()) return { null }
        return { path ->
            swapPreferenceKey(path)?.let { key ->
                PackingChoice.entries.firstOrNull { it.name == saved["packing_$key"] }
            }?.takeIf { it != PackingChoice.AUTO }
        }
    }

    private var titleKey: String? = null

    /** B12-16: the current film's canonical evidence, shown in the 3D Cinema panel. */
    var evidence by mutableStateOf<StereoEvidence?>(null)

    /** B12-16: whether CineVault already asked this file's layout once (asked, not answered). */
    fun layoutAsked(context: Context): Boolean {
        val key = titleKey ?: return true
        return context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("asked_$key", false)
    }

    fun markLayoutAsked(context: Context) {
        val key = titleKey ?: return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("asked_$key", true) }
    }

    fun confirmsHalfSbs(path: String): Boolean = packing == PackingChoice.HALF_SBS &&
        titleKey != null && titleKey == swapPreferenceKey(path)

    fun bindTitle(context: Context, path: String?) {
        load(context)
        titleKey = swapPreferenceKey(path)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = titleKey?.let { prefs.getString("packing_$it", null) }
        packing = PackingChoice.entries.firstOrNull { it.name == saved } ?: PackingChoice.AUTO
        autoSelected = packing == PackingChoice.AUTO || titleKey?.let { prefs.getBoolean("auto_$it", false) } == true
        val default = prefs.getBoolean(SWAP_KEY, false)
        swapTopBottomEyes = titleKey?.let { prefs.getBoolean(it, default) } ?: default
        swapEyesSelected = swapTopBottomEyes
    }

    fun setSwapEyes(context: Context, enabled: Boolean) {
        load(context)
        swapTopBottomEyes = enabled
        swapEyesSelected = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(titleKey ?: SWAP_KEY, enabled).apply()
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
