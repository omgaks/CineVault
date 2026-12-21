package com.sole.cinevault.picture

import android.content.Context

/** Remembers the picture settings chosen for each title. Off is not stored. */
object PictureMemory {
    private const val PREFS = "cinevault_picture_memory"

    internal fun key(path: String): String = "p" + path.hashCode().toString(16)

    fun load(context: Context, path: String): PictureSettings? =
        PictureSettingsCodec.decode(
            com.sole.cinevault.profiles.ProfileStore.prefsFor(context, PREFS).getString(key(path), null)
        )

    private fun autoKey(path: String) = "x" + key(path)

    /** True when the user explicitly chose Auto for this title, which a series choice must not override. */
    fun isExplicitAuto(context: Context, path: String): Boolean =
        com.sole.cinevault.profiles.ProfileStore.prefsFor(context, PREFS).getBoolean(autoKey(path), false)

    fun setExplicitAuto(context: Context, path: String, explicit: Boolean) {
        val editor = com.sole.cinevault.profiles.ProfileStore.prefsFor(context, PREFS).edit()
        if (explicit) editor.putBoolean(autoKey(path), true) else editor.remove(autoKey(path))
        editor.apply()
    }

    fun save(context: Context, path: String, settings: PictureSettings) {
        val editor = com.sole.cinevault.profiles.ProfileStore.prefsFor(context, PREFS).edit()
        if (settings.preset == PicturePreset.OFF) {
            editor.remove(key(path))
        } else {
            editor.putString(key(path), PictureSettingsCodec.encode(settings))
        }
        editor.apply()
    }
}
