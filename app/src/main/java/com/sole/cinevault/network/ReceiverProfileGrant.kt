package com.sole.cinevault.network

/** Once a profile boundary is observed, switching back requires a fresh receiver grant. */
internal class ReceiverProfileGrant(private val profile: String, private val revision: Long) {
    private var revoked = false

    @Synchronized
    fun permits(current: String, restricted: Boolean, currentRevision: Long): Boolean {
        if (restricted || current != profile || revision != currentRevision) revoked = true
        return !revoked
    }
}
