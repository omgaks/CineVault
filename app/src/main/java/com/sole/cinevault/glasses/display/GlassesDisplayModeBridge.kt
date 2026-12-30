package com.sole.cinevault.glasses.display

import com.sole.cinevault.glasses.ExternalDisplayInfo

/** Derive routing state without owning or opening a Presentation. */
fun ExternalDisplayInfo.toGlassesDisplayModeState(
    enabled: Boolean = true,
): GlassesDisplayModeState = resolveGlassesDisplayMode(
    connected = isConnected,
    displayId = displayId,
    displayName = displayName,
    enabled = enabled,
)
