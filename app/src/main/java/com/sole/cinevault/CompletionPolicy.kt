package com.sole.cinevault

internal fun nextPlaylistIndex(index: Int, size: Int): Int? =
    if (index >= 0 && index < size - 1) index + 1 else null

internal fun resumeCheckpoint(position: Long, ended: Boolean, stream: Boolean): Long? =
    if (ended || stream) null else position.coerceAtLeast(0L)
