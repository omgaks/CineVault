package com.sole.cinevault.glasses.stereo

/**
 * The person's own 3D choice for glasses playback (Settings → Glasses Mode).
 *
 *  - AUTO: trust the file name ("SBS", "3D-SBS" ...), the safe default.
 *  - OFF: always play flat 2D, even if the name says 3D.
 *  - SIDE_BY_SIDE: treat every film as side-by-side 3D. For 3D films whose file name has no
 *    marker. Top/Bottom requests SDR conversion when hardware 3D is active.
 */
internal enum class StereoModeChoice(val stored: String, val label: String) {
    AUTO("auto", "Auto"),
    OFF("off", "Off (flat)"),
    SIDE_BY_SIDE("sbs", "Side-by-side"),
    TOP_BOTTOM("tab", "Top/bottom");

    /** What the playback policy should force, or null to leave detection alone. */
    fun toOverride(): StereoPlaybackMode? = when (this) {
        AUTO -> null
        OFF -> StereoPlaybackMode.NORMAL_2D
        SIDE_BY_SIDE -> StereoPlaybackMode.SIDE_BY_SIDE
        TOP_BOTTOM -> StereoPlaybackMode.TOP_BOTTOM
    }

    companion object {
        fun fromStored(value: String?): StereoModeChoice =
            entries.firstOrNull { it.stored == value } ?: AUTO
    }
}

/** What to tell the viewer about the current film's 3D state, or null for plain 2D. */
internal data class StereoNotice(
    val title: String,
    val detail: String,
    /** The film can't be shown until the user does [steps]: drawn as an illustrated panel that stays. */
    val steps: List<String> = emptyList()
) {
    val needsAction get() = steps.isNotEmpty()
}

/** The compact note goes after a few seconds; one that needs an action returns whenever the controls hide. */
internal fun stereoNoticeVisible(notice: StereoNotice?, fresh: Boolean, controlsVisible: Boolean): Boolean =
    notice != null && (fresh || (notice.needsAction && !controlsVisible))

internal object StereoNoticeResolver {
    fun resolve(plan: ExternalStereoRenderPlan, convertedTopBottom: Boolean = false, hardware3d: Boolean = false): StereoNotice? = when {
        plan.mode == StereoPlaybackMode.TOP_BOTTOM && convertedTopBottom ->
            StereoNotice("3D  -  Top/Bottom", "Converted to side-by-side output for your glasses.")
        plan.mode == StereoPlaybackMode.TOP_BOTTOM && hardware3d ->
            StereoNotice("3D  -  Top/Bottom", "Conversion is not active. Switch the glasses to 2D if the picture is incorrect.")
        plan.mode == StereoPlaybackMode.SIDE_BY_SIDE && plan.supportedByNativeSbsOutput && hardware3d ->
            null // Native stereo is already active; do not obscure playback with a switch prompt.
        plan.mode == StereoPlaybackMode.SIDE_BY_SIDE && plan.supportedByNativeSbsOutput ->
            StereoNotice("3D  -  Side-by-side", "RayNeo Air 4 Pro: short-press brightness and volume together to switch the glasses to 3D.")
        plan.mode == StereoPlaybackMode.TOP_BOTTOM && !plan.supportedByNativeSbsOutput ->
            StereoNotice("3D  -  Top/Bottom", "Enable hardware 3D to request conversion. Until then the original top/bottom frame is shown.")
        else -> null
    }
}
