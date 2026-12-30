package com.sole.cinevault.library

import android.content.Context
import com.sole.cinevault.metadata.CachedVideoMetadataDatabase
import com.sole.cinevault.metadata.clearManualArtworkChoices
import com.sole.cinevault.metadata.deleteManualMatch
import com.sole.cinevault.playback.seekindex.SeekIndexStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * A film was deleted from the device: forget everything saved about it, including the manual
 * match and artwork the person chose (those are kept until now) and its saved seek index.
 */
fun forgetDeletedVideoAsync(context: Context, path: String) {
    val app = context.applicationContext
    cleanupScope.launch {
        runCatching {
            deleteManualMatch(app, path)
            clearManualArtworkChoices(app, path)
            CachedVideoMetadataDatabase.getInstance(app).cachedVideoMetadataDao().deleteByPath(path)
            CachedVideoMetadataDatabase.getInstance(app).animationMetadataDao().deleteByPath(path)
            SeekIndexStore.delete(path)
            com.sole.cinevault.mediainfo.MediaInfoStore.forget(app, path)
        }
    }
}
