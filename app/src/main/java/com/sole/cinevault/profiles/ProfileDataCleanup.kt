package com.sole.cinevault.profiles

import android.content.Context
import java.io.File

/** Removes everything a deleted profile owned: its databases and preference files. */
object ProfileDataCleanup {
    private val prefBases = listOf(
        "receiver_playback",
        "completed_titles",
        "cinevault_picture_memory",
        "cinevault_audio_fx_titles",
        "cinevault_movie_subtitle_memory",
        "cinevault_subtitle_behavior"
    )
    private val dbBases = listOf(
        "cinevault_watch_history.db",
        "cinevault_favorite_paths.db",
        "cinevault_playback_positions.db"
    )

    fun deleteFor(context: Context, id: String) {
        val app = context.applicationContext
        com.sole.cinevault.TraktSync.erase(app, id)
        dbBases.forEach { app.deleteDatabase(ProfileLogic.scopedName(it, id)) }
        prefBases.forEach { app.deleteSharedPreferences(ProfileLogic.scopedName(it, id)) }
        File(app.applicationInfo.dataDir, "shared_prefs").listFiles()
            ?.filter { it.name.contains("__$id") }?.forEach { it.delete() }
    }
}
