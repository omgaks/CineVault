package com.sole.cinevault.casting

import android.os.Looper
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastSession

/** Receiver commands only. A successful load result is not proof of active playback. */
class CastReceiverPlayback {
    enum class LoadResult { ACCEPTED, REJECTED, DISCONNECTED }

    fun load(
        session: CastSession,
        media: CastReceiverMedia,
        title: String,
        positionMs: Long,
        autoplay: Boolean,
        onResult: (LoadResult) -> Unit,
    ) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val client = session.remoteMediaClient
        if (!session.isConnected || client == null) {
            onResult(LoadResult.DISCONNECTED)
            return
        }
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, title.ifBlank { "CineVault video" })
        }
        val info = MediaInfo.Builder(media.url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(media.mimeType)
            .setMetadata(metadata)
            .build()
        val request = MediaLoadRequestData.Builder()
            .setMediaInfo(info)
            .setCurrentTime(positionMs.coerceAtLeast(0))
            .setAutoplay(autoplay)
            .build()
        val pending = try {
            client.load(request)
        } catch (_: Exception) {
            onResult(LoadResult.REJECTED)
            return
        }
        pending.setResultCallback { result ->
            onResult(when {
                !session.isConnected || session.remoteMediaClient !== client -> LoadResult.DISCONNECTED
                result.status.isSuccess -> LoadResult.ACCEPTED
                else -> LoadResult.REJECTED
            })
        }
    }
}
