package com.sole.cinevault.glasses.display

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

internal data class ExternalViewportTransform(
    val scale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
)


internal data class ExternalVisibleFrame(
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val scale: Float = 1f,
) {
    val horizontalInsetFraction: Float
        get() = ((1f - scale.coerceAtMost(1f)) / 2f).coerceAtLeast(0f)

    val verticalInsetFraction: Float
        get() = horizontalInsetFraction
}

internal enum class ScreenFit { AUTO, FILL, ORIGINAL, STRETCH }

internal fun fittedScale(fit: ScreenFit, sourceAspect: Float, targetAspect: Float,
                         sourceHeight: Int, targetHeight: Int): Float {
    if (targetHeight <= 0 || sourceHeight <= 0 || sourceAspect <= 0f || targetAspect <= 0f) return 1f
    val ratio = sourceAspect / targetAspect
    return when (fit) {
        ScreenFit.FILL -> maxOf(ratio, 1f / ratio)
        ScreenFit.ORIGINAL -> sourceHeight.toFloat() / targetHeight * maxOf(1f, ratio)
        else -> 1f
    }
}

internal object ExternalViewportSessionState {
    var fit by mutableStateOf(ScreenFit.AUTO)
        private set
    @Volatile var stretch = false
        private set
    var sourceHeight = 0
    fun select(value: ScreenFit, dual: Boolean) {
        fit = value
        stretch = value == ScreenFit.STRETCH
        val target = outputAspect * if (dual) 1f else 2f
        val scale = fittedScale(value, eyeAspect, target, sourceHeight, viewportHeightPx)
        publishTransform(ExternalViewportTransform(scale.coerceIn(.1f, 5f)))
    }
    @Volatile var eyeAspect = 16f / 9f
    @Volatile var outputAspect = 16f / 9f
    fun size(value: Float) = publishTransform(clampTransform(ExternalViewportTransform(value.coerceIn(MIN_SCALE, MAX_SCALE))))
    private var movieActive = false
    fun endMovie() { movieActive = false }
    fun beginMovie() {
        movieActive = true
        fit = ScreenFit.AUTO
        stretch = false
        transform = ExternalViewportTransform()
        publishGpuTransform()
    }

    internal const val MIN_SCALE = 0.5f
    internal const val MAX_SCALE = 2f

    private const val PRESET_SNAP_TOLERANCE = 0.008f
    private val usefulScalePresets = floatArrayOf(0.90f, 0.95f, 1.00f)

    private var viewportWidthPx: Int = 0
    private var viewportHeightPx: Int = 0
    private var boundProfileName: String? = null
    private var persistTransform: ((ExternalViewportTransform) -> Unit)? = null

    @Volatile private var renderTransform = ExternalViewportTransform()

    fun gpuTransform(): ExternalViewportTransform = renderTransform

    private fun publishGpuTransform() {
        renderTransform = transform.copy(
            panX = transform.panX / viewportWidthPx.coerceAtLeast(1),
            panY = transform.panY / viewportHeightPx.coerceAtLeast(1),
        )
    }

    var transform by mutableStateOf(ExternalViewportTransform())
        private set

    val visibleFrame: ExternalVisibleFrame
        get() =
            ExternalVisibleFrame(
                widthPx = viewportWidthPx,
                heightPx = viewportHeightPx,
                scale = transform.scale,
            )

    fun bindProfile(
        profileName: String?,
        restoredTransform: ExternalViewportTransform?,
        onTransformChanged: ((ExternalViewportTransform) -> Unit)?,
    ) {
        if (profileName == null) {
            boundProfileName = null
            persistTransform = null
            transform = ExternalViewportTransform()
            publishGpuTransform()
            return
        }

        if (boundProfileName == profileName) {
            persistTransform = onTransformChanged
            return
        }

        boundProfileName = profileName
        persistTransform = onTransformChanged
        transform = clampTransform(if (movieActive) transform else restoredTransform ?: ExternalViewportTransform())
        publishGpuTransform()
    }

    fun unbindProfile(profileName: String?) {
        if (profileName != null && boundProfileName != profileName) return
        boundProfileName = null
        persistTransform = null
    }

    fun updateViewportSize(
        widthPx: Int,
        heightPx: Int,
    ) {
        viewportWidthPx = widthPx.coerceAtLeast(0)
        viewportHeightPx = heightPx.coerceAtLeast(0)
        transform = clampTransform(transform)
        publishGpuTransform()
    }

    fun applyGesture(
        zoom: Float,
        panX: Float,
        panY: Float,
    ) {
        val safeZoom = zoom.takeIf { it.isFinite() && it > 0f } ?: 1f
        val rawScale = (transform.scale * safeZoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val nextScale = snapUsefulScale(rawScale)

        publishTransform(
            clampTransform(
                ExternalViewportTransform(
                    scale = nextScale,
                    panX = transform.panX + panX.takeIf(Float::isFinite).orZero(),
                    panY = transform.panY + panY.takeIf(Float::isFinite).orZero(),
                )
            )
        )
    }

    /**
     * Pinch and drag from the tablet pad. [zoom] is the ratio since the last step; the pan
     * values are fractions of the pad (so they scale to the glasses picture), the picture
     * following the fingers.
     */
    fun applyPadGesture(zoom: Float, panXFraction: Float, panYFraction: Float) {
        applyGesture(
            zoom = zoom,
            panX = panXFraction * viewportWidthPx,
            panY = panYFraction * viewportHeightPx,
        )
    }

    fun reset() {
        fit = ScreenFit.AUTO
        stretch = false
        publishTransform(ExternalViewportTransform())
    }

    private fun publishTransform(value: ExternalViewportTransform) {
        transform = value
        publishGpuTransform()
        if (!movieActive) persistTransform?.invoke(value)
    }

    internal fun clampTransform(
        candidate: ExternalViewportTransform,
    ): ExternalViewportTransform {
        val safeScale =
            candidate.scale
                .takeIf { it.isFinite() }
                ?.coerceIn(MIN_SCALE, MAX_SCALE)
                ?: 1f

        if (viewportWidthPx <= 0 || viewportHeightPx <= 0) {
            return ExternalViewportTransform(
                scale = safeScale,
                panX = candidate.panX.takeIf(Float::isFinite).orZero(),
                panY = candidate.panY.takeIf(Float::isFinite).orZero(),
            )
        }

        // graphicsLayer scales around the surface centre. These bounds are the
        // exact extra half-width/half-height created by the scale, so clamping
        // here prevents panning the movie completely away from the display.
        // A smaller picture can be moved around inside the free space; a bigger one inside
        // the extra it creates. Both are bounded by half of |scale - 1|.
        val maxPanX = viewportWidthPx * abs(safeScale - 1f) / 2f
        val maxPanY = viewportHeightPx * abs(safeScale - 1f) / 2f

        return ExternalViewportTransform(
            scale = safeScale,
            panX = candidate.panX.takeIf(Float::isFinite).orZero().coerceIn(-maxPanX, maxPanX),
            panY = candidate.panY.takeIf(Float::isFinite).orZero().coerceIn(-maxPanY, maxPanY),
        )
    }

    private fun snapUsefulScale(scale: Float): Float {
        val preset =
            usefulScalePresets.minByOrNull { candidate ->
                abs(candidate - scale)
            }

        return if (
            preset != null &&
            abs(preset - scale) <= PRESET_SNAP_TOLERANCE
        ) {
            preset
        } else {
            scale
        }
    }

    private fun Float?.orZero(): Float = this ?: 0f
}
