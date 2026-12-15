package com.sole.cinevault.glasses.capture

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.sole.cinevault.profiles.ParentalPolicy
import java.io.File
import java.io.IOException

@RequiresApi(29)
internal fun publishCapture(context: Context, file: File) {
    fun eligible() = !ParentalPolicy.isKids && file.parentFile == GlassesCapture.directory(context) &&
        file.extension in setOf("png", "mp4")
    if (!eligible()) throw IOException("Capture unavailable")
    val video = file.extension == "mp4"
    val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
        put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/png")
        put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/CineVault" else "Pictures/CineVault")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(collection, values) ?: throw IOException("Gallery unavailable")
    var saved = false
    try {
        val bytes = resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        if (bytes == null || bytes == 0L || bytes != file.length() || !eligible()) throw IOException("Incomplete copy")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        saved = resolver.update(uri, values, null, null) == 1
        if (!saved) throw IOException("Gallery unavailable")
    } finally {
        if (!saved) resolver.delete(uri, null, null)
    }
}
