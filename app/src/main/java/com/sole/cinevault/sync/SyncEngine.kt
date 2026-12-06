package com.sole.cinevault.sync

import android.content.Context

/** The three ways of carrying data (file, folder, Wi-Fi) all go through these two calls. */
object SyncEngine {
    suspend fun exportBytes(context: Context, passphrase: String): ByteArray =
        SyncCodec.encode(SyncStores.gather(context), passphrase)

    /** Merges a received package into this device and returns the merged result (to hand back to the other side). */
    suspend fun mergeIn(context: Context, remote: SyncPackage): SyncPackage {
        val merged = SyncMerge.merge(SyncStores.gather(context), remote)
        SyncStores.apply(context, merged)
        return merged
    }

    suspend fun importBytes(context: Context, bytes: ByteArray, passphrase: String, replace: Boolean): SyncPackage {
        val remote = SyncCodec.decode(bytes, passphrase)
        if (!replace) return mergeIn(context, remote)
        val merged = SyncMerge.replaceWith(SyncStores.gather(context), remote, System.currentTimeMillis())
        SyncStores.apply(context, merged)
        return merged
    }
}
