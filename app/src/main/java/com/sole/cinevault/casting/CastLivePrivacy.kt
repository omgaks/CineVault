package com.sole.cinevault.casting

import android.content.Context
import com.sole.cinevault.library.loadSecretVideoPaths
import com.sole.cinevault.library.loadSecretFolderPaths
import com.sole.cinevault.library.videoIsInsideSecretFolder
import com.sole.cinevault.network.CineVaultDirectMedia

/** Called on streaming workers. Never caches an affirmative privacy decision. */
class CastLivePrivacy internal constructor(
    private val videoPaths: () -> Set<String>,
    private val folderPaths: () -> Set<String>,
) {
    constructor(context: Context) : this(
        { loadSecretVideoPaths(context.applicationContext) },
        { loadSecretFolderPaths(context.applicationContext) },
    )

    fun permits(item: CineVaultDirectMedia): Boolean = try {
        val path = item.file.absolutePath
        val canonical = item.file.canonicalPath
        val folder = item.folderId.orEmpty()
        val hidden = videoPaths()
        val folders = folderPaths()
        // Conservatively apply the existing leaf-key convention to all media,
        // including episodes, because the Cast catalogue has no media type.
        val leafKey = "leaf::" + item.file.name.trim().lowercase()
        !item.isVaultOrSecret &&
            !folder.startsWith("restricted:") &&
            item.file.isFile &&
            path !in hidden && canonical !in hidden && leafKey !in hidden &&
            !videoIsInsideSecretFolder(path, folders) &&
            !videoIsInsideSecretFolder(canonical, folders) &&
            !videoIsInsideSecretFolder(folder, folders)
    } catch (_: Exception) {
        false
    }
}
