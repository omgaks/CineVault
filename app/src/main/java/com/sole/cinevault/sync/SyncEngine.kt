package com.sole.cinevault.sync

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The three ways of carrying data (file, folder, Wi-Fi) all go through these two calls. */
object SyncEngine {
    /** Only one merge at a time, even when a folder sync and a Wi-Fi sync arrive together. */
    private val lock = Mutex()

    suspend fun exportBytes(context: Context, passphrase: String): ByteArray =
        SyncCodec.encode(SyncStores.gather(context), passphrase)

    /** Merges a received package into this device and returns the merged result (to hand back to the other side). */
    suspend fun mergeIn(context: Context, remote: SyncPackage): SyncPackage = lock.withLock {
        val merged = SyncMerge.merge(SyncStores.gather(context), remote)
        SyncStores.apply(context, merged)
        merged
    }

    suspend fun importBytes(context: Context, bytes: ByteArray, passphrase: String, replace: Boolean): SyncPackage {
        val remote = SyncCodec.decode(bytes, passphrase)
        if (!replace) return mergeIn(context, remote)
        return lock.withLock {
            val merged = SyncMerge.replaceWith(SyncStores.gather(context), remote, System.currentTimeMillis())
            SyncStores.apply(context, merged)
            merged
        }
    }
}
