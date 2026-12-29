package com.sole.cinevault.picture

/** PRISM-09: what the Lab shows. Every value is measured or decided by the engine; anything else is "Not available". */
data class PictureLabReport(val facts: List<Pair<String, String>>, val stages: List<PictureStageDecision>)

internal const val NOT_AVAILABLE = "Not available"

internal fun pictureLabReport(
    source: PictureFusionPlanner.Source?, quality: PictureSourceQualityProfile,
    classification: PictureClassification, manualContent: Boolean, visualVerdict: String?,
    plan: PictureFusionPlanner.Plan, requestedIntensity: Float,
    performance: PictureAdaptivePerformancePolicy.Plan, processedFps: Float?, installed: Boolean,
    outputWidth: Int, outputHeight: Int, eye: PictureEyeRequest, unavailableReason: String?, lastError: String?,
    installedPasses: List<PicturePass> = emptyList(), params: PictureShaderParams = PictureShaderParams.OFF,
): PictureLabReport {
    fun size(w: Int, h: Int) = if (w > 0 && h > 0) "$w × $h" else NOT_AVAILABLE
    val perEye = source?.takeIf { it.width > 0 }?.let {
        when (eye) {
            PictureEyeRequest.SIDE_BY_SIDE -> size(it.width / 2, it.height)
            PictureEyeRequest.TOP_BOTTOM -> size(it.width, it.height / 2)
            else -> null
        }
    }
    val tier = when {
        requestedIntensity < .72f -> PictureAdaptivePerformancePolicy.Budget.ECONOMY
        requestedIntensity >= .96f -> PictureAdaptivePerformancePolicy.Budget.FULL
        else -> PictureAdaptivePerformancePolicy.Budget.BALANCED
    }
    fun name(b: PictureAdaptivePerformancePolicy.Budget) = when (b) {
        PictureAdaptivePerformancePolicy.Budget.ECONOMY -> "Eco"
        PictureAdaptivePerformancePolicy.Budget.BALANCED -> "Balanced"
        PictureAdaptivePerformancePolicy.Budget.FULL -> "Max"
    }
    // At normal load the full recipe runs whatever the tier says; only pressure lowers it.
    val effective = if (performance.load == PictureAdaptivePerformancePolicy.Load.NORMAL) tier else performance.budget
    return PictureLabReport(
        facts = listOfNotNull(
            "Source" to (source?.let { size(it.width, it.height) } ?: NOT_AVAILABLE),
            perEye?.let { "Each eye" to it + (quality.eye?.let { e -> " · ${e.squeeze.label}" } ?: "") },
            quality.eye?.let { "Bitrate for 3D" to when (it.quality) {
                PictureSourceQuality.LOW -> "Low, compression shows"; PictureSourceQuality.MEDIUM -> "Medium"; PictureSourceQuality.HIGH -> "High"
                PictureSourceQuality.UNKNOWN -> NOT_AVAILABLE } },
            quality.eye?.takeIf { params.amount > 0f }?.let { "3D look" to "sharpen %.2f · clarity %.2f · colour %.2f · contrast %.2f · strength %.0f%%".format(
                java.util.Locale.US, params.sharpen, params.clarity, params.colour, params.light.contrast, params.amount * 100) },
            "Codec" to listOfNotNull(quality.codec, quality.bitDepth?.let { "$it-bit" }).joinToString(" ").ifBlank { NOT_AVAILABLE },
            "Colour" to when {
                source == null -> NOT_AVAILABLE
                source.verifiedSdr -> "SDR, verified"
                quality.hdr -> "HDR, left untouched"
                else -> "Not identified, left untouched"
            },
            "Content" to "${classification.content.label} · ${classification.source.label} · ${classification.confidence.name.lowercase()} confidence",
            "Why" to classification.reason,
            classification.conflict?.let { "Disagrees" to it },
            "Visual check" to (visualVerdict ?: NOT_AVAILABLE),
            "Chosen by" to if (manualContent) "You" else "Auto",
            "Quality" to if (effective == tier) name(tier) else "${name(tier)} requested, ${name(effective)} applied · ${performance.reason.lowercase()}",
            "Passes" to if (installed) installedPasses.joinToString(" → ") { it.label }.ifEmpty { NOT_AVAILABLE } else "None",
            "Requested chain" to plan.passes.joinToString(" → ") { it.label }.ifEmpty { "None" },
            "Output surface" to size(outputWidth, outputHeight),
            "Processed frames" to (processedFps?.takeIf { it.isFinite() && it >= 1f }?.let { "${it.toInt()} per second · filter only" } ?: NOT_AVAILABLE),
            // Media3 doesn't report how long its GPU passes take.
            "GPU time per frame" to NOT_AVAILABLE,
            unavailableReason?.let { "Blocked by" to it },
            lastError?.let { "Last filter error" to it },
        ),
        stages = plan.stages,
    )
}

private val PicturePass.label get() = when (this) {
    PicturePass.REBUILD_COLUMNS -> "Rebuild 3D detail (test)"
    PicturePass.ENHANCE -> "Enhance"
    PicturePass.ENLARGE -> "Enlarge"
    PicturePass.EYE_COPY -> "Copy to each eye"
    PicturePass.EYE_TOP_BOTTOM -> "Top/bottom to each eye"
}

internal val PictureProcessingStage.label get() = when (this) {
    PictureProcessingStage.SOURCE_ANALYSIS -> "Read source"
    PictureProcessingStage.ARTIFACT_REPAIR -> "Repair gradients"
    PictureProcessingStage.CHROMA_RECONSTRUCTION -> "Repair colour"
    PictureProcessingStage.RECONSTRUCTION -> "Recover detail"
    PictureProcessingStage.SCALE -> "Enlarge"
    PictureProcessingStage.ADAPTIVE_SHARPEN -> "Sharpen"
    PictureProcessingStage.COLOUR_TONE -> "Colour"
    PictureProcessingStage.TEXTURE -> "Grain and dither"
    PictureProcessingStage.DISPLAY_ADAPTATION -> "Fit to eyes"
}
