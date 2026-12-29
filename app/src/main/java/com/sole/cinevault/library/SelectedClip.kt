package com.sole.cinevault.library

private val RESTRICTED_VIDEO_EXTENSIONS = setOf(
    "mkv", "mp4", "avi", "mov", "m4v", "ts", "webm", "wmv", "flv", "m2ts", "3gp"
)

// Explicit folder grants include short and unindexed clips. Never query duration or size here.
internal fun acceptsSelectedClip(name: String) =
    name.substringAfterLast('.', "").lowercase() in RESTRICTED_VIDEO_EXTENSIONS
