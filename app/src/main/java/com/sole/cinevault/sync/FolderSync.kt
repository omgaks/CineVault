package com.sole.cinevault.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.sole.cinevault.openSecurePrefs
import com.sole.cinevault.smb.SmbShare
import com.sole.cinevault.smb.buildCifsContext
import com.sole.cinevault.smb.loadSmbShares
import com.sole.cinevault.smb.rootUrl
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A place where each device keeps one encrypted sync file. */
interface SyncFolderIo {
    val label: String
    fun listSyncFiles(): List<String>
    fun read(name: String): ByteArray?
    fun write(name: String, bytes: ByteArray)
}

internal const val SYNC_FILE_PREFIX = "device-"
internal const val SYNC_FILE_EXT = ".cvsync"

internal fun syncFileFor(deviceId: String) = SYNC_FILE_PREFIX + deviceId.take(8) + SYNC_FILE_EXT
internal fun isSyncFileName(name: String) = name.startsWith(SYNC_FILE_PREFIX) && name.contains(SYNC_FILE_EXT)

/** A folder picked on the phone (also works for a NAS shown by a file-manager app). */
class SafFolderIo(private val context: Context, private val tree: Uri) : SyncFolderIo {
    private val dir get() = DocumentFile.fromTreeUri(context, tree)
    override val label: String get() = dir?.name ?: "Folder"

    override fun listSyncFiles() = dir?.listFiles().orEmpty().mapNotNull { it.name }.filter(::isSyncFileName)

    override fun read(name: String): ByteArray? =
        dir?.listFiles()?.firstOrNull { it.name == name }?.uri
            ?.let { context.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } }

    override fun write(name: String, bytes: ByteArray) {
        val d = dir ?: error("Folder not reachable")
        val stem = name.removeSuffix(SYNC_FILE_EXT)
        val existing = d.listFiles().firstOrNull { it.name?.startsWith(stem) == true && isSyncFileName(it.name.orEmpty()) }
        val target = existing ?: d.createFile("application/octet-stream", name) ?: error("Cannot create the sync file")
        context.contentResolver.openOutputStream(target.uri, "wt")?.use { it.write(bytes) } ?: error("Cannot write the sync file")
    }
}

/** A share the app already connects to; the sync files live in a "CineVaultSync" folder on it. */
class SmbFolderIo(private val share: SmbShare) : SyncFolderIo {
    private val ctx by lazy { buildCifsContext(share) }
    private val dirUrl get() = share.rootUrl() + "CineVaultSync/"
    override val label: String get() = share.displayName

    private fun dir(): SmbFile = SmbFile(dirUrl, ctx).also { if (!it.exists()) it.mkdirs() }

    override fun listSyncFiles() = dir().listFiles().orEmpty().map { it.name.trimEnd('/') }.filter(::isSyncFileName)

    override fun read(name: String): ByteArray? =
        SmbFile(dirUrl + name, ctx).takeIf { it.exists() }?.inputStream?.use { it.readBytes() }

    override fun write(name: String, bytes: ByteArray) {
        dir()
        SmbFile(dirUrl + name, ctx).outputStream.use { it.write(bytes) }
    }
}

/** What the person chose: where, and the passphrase every device must share. Stored encrypted. */
object FolderSyncConfig {
    private const val PREFS = "cinevault_folder_sync_secure"

    data class Config(val type: String, val ref: String, val passphrase: String, val lastRun: Long, val lastResult: String)

    fun load(context: Context): Config? {
        val p = openSecurePrefs(context, PREFS)
        val type = p.getString("type", null) ?: return null
        return Config(type, p.getString("ref", "") ?: "", p.getString("pass", "") ?: "", p.getLong("last", 0L), p.getString("result", "") ?: "")
    }

    fun save(context: Context, type: String, ref: String, passphrase: String) {
        openSecurePrefs(context, PREFS).edit().putString("type", type).putString("ref", ref).putString("pass", passphrase)
            .putLong("last", 0L).putString("result", "").apply()
    }

    fun recordRun(context: Context, result: String) {
        openSecurePrefs(context, PREFS).edit().putLong("last", System.currentTimeMillis()).putString("result", result).apply()
    }

    fun clear(context: Context) { openSecurePrefs(context, PREFS).edit().clear().apply() }

    fun io(context: Context, c: Config): SyncFolderIo? = when (c.type) {
        "saf" -> SafFolderIo(context.applicationContext, Uri.parse(c.ref))
        "smb" -> loadSmbShares(context).firstOrNull { it.id == c.ref }?.let(::SmbFolderIo)
        else -> null
    }
}

object FolderSync {
    private const val AUTO_INTERVAL_MS = 15 * 60 * 1000L

    /** Merges every other device's file into this device, then writes this device's own file. */
    suspend fun run(context: Context): String = withContext(Dispatchers.IO) {
        val config = FolderSyncConfig.load(context) ?: return@withContext "Folder sync is not set up."
        val io = FolderSyncConfig.io(context, config) ?: return@withContext "That folder or share is not available."
        val result = runCatching {
            val own = syncFileFor(SyncStores.gather(context).device)
            var merged = 0
            var unreadable = 0
            for (name in io.listSyncFiles().filter { it != own && !it.startsWith(own.removeSuffix(SYNC_FILE_EXT)) }) {
                val bytes = io.read(name) ?: continue
                val pkg = runCatching { SyncCodec.decode(bytes, config.passphrase) }.getOrNull()
                if (pkg == null) { unreadable++; continue }
                SyncEngine.mergeIn(context, pkg)
                merged++
            }
            io.write(own, SyncCodec.encode(SyncStores.gather(context), config.passphrase))
            buildString {
                append("Synced with ${io.label}")
                append(if (merged == 0) ": no other devices found yet." else ": merged $merged device${if (merged == 1) "" else "s"}.")
                if (unreadable > 0) append(" $unreadable file${if (unreadable == 1) "" else "s"} could not be opened (different passphrase?).")
            }
        }.getOrElse { "Sync failed: ${it.message ?: it.javaClass.simpleName}" }
        FolderSyncConfig.recordRun(context, result)
        result
    }

    /** Quiet background run at app start: at most every 15 minutes, never in a Kids profile. */
    suspend fun autoRun(context: Context) {
        if (com.sole.cinevault.profiles.ParentalPolicy.isKids) return
        val config = FolderSyncConfig.load(context) ?: return
        if (System.currentTimeMillis() - config.lastRun < AUTO_INTERVAL_MS) return
        run(context)
    }
}
