package com.sole.cinevault.subtitles

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import java.io.File
import java.security.MessageDigest

/** Per-video subtitle session memory. */
data class MovieSubtitleMemory(
    val subtitlesEnabled: Boolean,
    val primaryUri: String?,
    val primaryLanguage: String?,
    val selectedKey: String?,
    val selectedLabel: String,
    val selectedSource: String,
    val dualEnabled: Boolean,
    val dualSecondaryLanguage: String,
    val dualGapLines: Int,
    val dualSecondarySource: String,
    val dualSecondaryColorHex: String,
    val syncOffsetSeconds: Float,
)

private const val MOVIE_SUBTITLE_PREFS = "cinevault_movie_subtitle_memory"

private fun movieSubtitleKey(videoPath: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(videoPath.toByteArray(Charsets.UTF_8))
    return digest.take(12).joinToString("") { "%02x".format(it) }
}

fun loadMovieSubtitleMemory(context: Context, videoPath: String): MovieSubtitleMemory? {
    val prefs = com.sole.cinevault.profiles.ProfileStore.prefsFor(context, MOVIE_SUBTITLE_PREFS)
    val key = movieSubtitleKey(videoPath)
    if (!prefs.getBoolean("$key.saved", false)) return null

    return MovieSubtitleMemory(
        subtitlesEnabled = prefs.getBoolean("$key.subtitlesEnabled", true),
        primaryUri = prefs.getString("$key.primaryUri", null),
        primaryLanguage = prefs.getString("$key.primaryLanguage", null),
        selectedKey = prefs.getString("$key.selectedKey", null),
        selectedLabel = prefs.getString("$key.selectedLabel", "") ?: "",
        selectedSource = prefs.getString("$key.selectedSource", "") ?: "",
        dualEnabled = prefs.getBoolean("$key.dualEnabled", false),
        dualSecondaryLanguage = prefs.getString("$key.dualSecondaryLanguage", "hi") ?: "hi",
        dualGapLines = prefs.getInt("$key.dualGapLines", 0).coerceIn(0, 2),
        dualSecondarySource = prefs.getString("$key.dualSecondarySource", "") ?: "",
        dualSecondaryColorHex = prefs.getString("$key.dualSecondaryColorHex", "#00E5FF") ?: "#00E5FF",
        syncOffsetSeconds = prefs.getFloat("$key.syncOffsetSeconds", 0f),
    )
}

fun saveMovieSubtitleMemory(context: Context, videoPath: String, memory: MovieSubtitleMemory) {
    val prefs = com.sole.cinevault.profiles.ProfileStore.prefsFor(context, MOVIE_SUBTITLE_PREFS)
    val key = movieSubtitleKey(videoPath)
    prefs.edit {
        putBoolean("$key.saved", true)
        putBoolean("$key.subtitlesEnabled", memory.subtitlesEnabled)
        putString("$key.primaryUri", memory.primaryUri)
        putString("$key.primaryLanguage", memory.primaryLanguage)
        putString("$key.selectedKey", memory.selectedKey)
        putString("$key.selectedLabel", memory.selectedLabel)
        putString("$key.selectedSource", memory.selectedSource)
        putBoolean("$key.dualEnabled", memory.dualEnabled)
        putString("$key.dualSecondaryLanguage", memory.dualSecondaryLanguage)
        putInt("$key.dualGapLines", memory.dualGapLines.coerceIn(0, 2))
        putString("$key.dualSecondarySource", memory.dualSecondarySource)
        putString("$key.dualSecondaryColorHex", memory.dualSecondaryColorHex)
        putFloat("$key.syncOffsetSeconds", memory.syncOffsetSeconds)
    }
}

fun clearRememberedSubtitleReference(context: Context, videoPath: String) {
    val prefs = com.sole.cinevault.profiles.ProfileStore.prefsFor(context, MOVIE_SUBTITLE_PREFS)
    val key = movieSubtitleKey(videoPath)
    if (!prefs.getBoolean("$key.saved", false)) return
    prefs.edit {
        putBoolean("$key.subtitlesEnabled", false)
        remove("$key.primaryUri")
        remove("$key.primaryLanguage")
        putString("$key.selectedKey", "off")
        putString("$key.selectedLabel", "")
        putString("$key.selectedSource", "")
        putBoolean("$key.dualEnabled", false)
    }
}

fun canRestoreMovieSubtitleUri(context: Context, uriText: String?): Boolean {
    if (uriText.isNullOrBlank()) return false
    return try {
        val uri = Uri.parse(uriText)
        when (uri.scheme?.lowercase()) {
            "file" -> uri.path?.let(::File)?.isFile == true
            "content" -> context.contentResolver.openInputStream(uri)?.use { true } ?: false
            else -> false
        }
    } catch (_: Exception) {
        false
    }
}
