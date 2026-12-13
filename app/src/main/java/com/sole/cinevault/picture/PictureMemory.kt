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
