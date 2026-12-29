package com.sole.cinevault.picture

/** The passes CineVault can hand to Media3, in the order they run. */
enum class PicturePass { REBUILD_COLUMNS, ENHANCE, ENLARGE, EYE_COPY, EYE_TOP_BOTTOM }

/** What the glasses need from the picture chain. */
enum class PictureEyeRequest { NONE, COPY, SIDE_BY_SIDE, TOP_BOTTOM }

/** One stage of the pipeline, whether it runs now, and why in plain words. */
data class PictureStageDecision(val stage: PictureProcessingStage, val runs: Boolean, val reason: String)

/**
 * PRISM-04: one pure place that decides the whole picture chain. The controller used to work out
 * the eye stage, the enlargement and the pass order in separate
 * branches; it now installs exactly what this returns. Nothing here touches the player.
 */
object PictureFusionPlanner {
    data class Input(
        /** Picture is on for this film (any preset but Off). */
        val active: Boolean,
        val content: PictureContent,
        /** Reliable anime evidence or the user's own choice; see [PictureClassification.heavyAnimeEligible]. */
        val heavyAnimeEligible: Boolean,
        /** Null until the decoder reports a format; everything then fails closed. */
        val source: Source?,
        val outputWidth: Int,
        val outputHeight: Int,
        val eye: PictureEyeRequest,
        val load: PictureAdaptivePerformancePolicy.Load,
        val droppingFrames: Boolean,
        val params: PictureShaderParams = PictureShaderParams.OFF,
        /** StereoVision Advanced, experimental: null unless the owner switched it on in the Lab. */
        val rebuild: com.sole.cinevault.picture.stereo.StereoRebuildPlan? = null,
    )

    data class Source(
        val width: Int, val height: Int,
        /** Proven SDR: the only case that may be enhanced. */
        val verifiedSdr: Boolean,
        /** No HDR signal: the colour-neutral eye stage may run. */
        val eyeSafe: Boolean,
    )

    data class Plan(
        val passes: List<PicturePass>,
        /** The colour-neutral or packed eye stage is part of the chain. */
        val eyeStage: Boolean,
        val enlarge: PictureAnime4kPolicy.Plan,
        val stages: List<PictureStageDecision>,
    ) {
        /** Every pixel leaves as it came in (apart from eye geometry). */
        val identity get() = stages.none { it.runs && it.stage != PictureProcessingStage.SOURCE_ANALYSIS && it.stage != PictureProcessingStage.DISPLAY_ADAPTATION }
    }

    fun plan(input: Input): Plan {
        val source = input.source
        val sdr = source?.verifiedSdr == true
        val wantsEye = input.eye != PictureEyeRequest.NONE
        val packed = input.eye == PictureEyeRequest.SIDE_BY_SIDE
        val eyeStage = wantsEye && source?.eyeSafe == true &&
            (!packed || (source.width in 2..4096 && source.width % 2 == 0))
        val enlarge = PictureAnime4kPolicy.plan(PictureAnime4kPolicy.Input(
            animeSelected = input.heavyAnimeEligible && input.active && !wantsEye,
            sourceWidth = source?.width ?: 0, sourceHeight = source?.height ?: 0,
            outputWidth = input.outputWidth, outputHeight = input.outputHeight,
            rendererSupportsOutputScaling = input.outputWidth > 0 && input.outputHeight > 0,
            hdrSource = !sdr,
            thermalLimited = input.load == PictureAdaptivePerformancePolicy.Load.CRITICAL,
            droppedFramePressure = input.droppingFrames,
        ))
        val enlarges = enlarge.mode == PictureAnime4kPolicy.Mode.UPSCALE
        val rebuilds = packed && eyeStage && sdr && input.rebuild?.runs == true
        val passes = buildList {
            if (rebuilds) add(PicturePass.REBUILD_COLUMNS)
            // An untagged film on the glasses gets the eye stage alone, never the enhancement.
            if (!wantsEye || packed || sdr) add(PicturePass.ENHANCE)
            if (enlarges) add(PicturePass.ENLARGE)
            if (eyeStage && !packed) add(
                if (input.eye == PictureEyeRequest.TOP_BOTTOM) PicturePass.EYE_TOP_BOTTOM else PicturePass.EYE_COPY)
        }
        return Plan(passes, eyeStage, enlarge,
            stages = stages(input, sdr, enlarges, enlarge, eyeStage, PicturePass.ENHANCE in passes, rebuilds))
    }

    private fun stages(
        input: Input, sdr: Boolean, enlarges: Boolean, enlarge: PictureAnime4kPolicy.Plan,
        eyeStage: Boolean, enhancePass: Boolean, rebuilds: Boolean
    ): List<PictureStageDecision> {
        val p = input.params
        val on = input.active && sdr && enhancePass && p.amount > 0.002f
        val off = when {
            input.source == null -> "waiting for the film's format"
            !input.active -> "Picture is off"
            !sdr -> "the film isn't proven SDR"
            else -> "strength is zero"
        }
        fun stage(stage: PictureProcessingStage, runs: Boolean, yes: String, no: String) =
            PictureStageDecision(stage, on && runs, if (!on) off else if (runs) yes else no)
        val film = p.content == PictureContent.FILM || p.content == PictureContent.AUTO
        return listOf(
            PictureStageDecision(PictureProcessingStage.SOURCE_ANALYSIS, input.source != null,
                if (input.source != null) "${input.source.width}×${input.source.height}" else "waiting for the film's format"),
            stage(PictureProcessingStage.ARTIFACT_REPAIR, p.deband > 0.01f || p.denoise > 0.01f, when {
                p.denoise <= 0.01f -> "smooths banding in flat areas"
                p.deband <= 0.01f -> "reduces noise"
                else -> "reduces noise and smooths banding"
            }, "gradients and noise set to zero"),
            stage(PictureProcessingStage.CHROMA_RECONSTRUCTION, p.deband > 0.01f, "cleans colour in smooth areas", "gradients set to zero"),
            stage(PictureProcessingStage.RECONSTRUCTION, !film || p.movieDetail,
                if (film) "recovers fine detail, protecting faces and grain" else "firms up line art", "left out in 3D: clarity does this job"),
            if (rebuilds || (input.rebuild != null && input.eye == PictureEyeRequest.SIDE_BY_SIDE))
                PictureStageDecision(PictureProcessingStage.SCALE, rebuilds, input.rebuild!!.reason)
            else PictureStageDecision(PictureProcessingStage.SCALE, enlarges,
                if (enlarges) "enlarged to ${enlarge.targetWidth}×${enlarge.targetHeight}, following edges" else when {
                    !on -> off
                    input.eye != PictureEyeRequest.NONE -> "not used on the glasses' eye output"
                    !input.heavyAnimeEligible -> "only for confirmed Anime"
                    input.load == PictureAdaptivePerformancePolicy.Load.CRITICAL -> "paused while the device is under heavy load"
                    input.droppingFrames -> "paused while frames are being dropped"
                    else -> "the film already fills the screen's resolution"
                }),
            stage(PictureProcessingStage.ADAPTIVE_SHARPEN, p.sharpen > 0f || p.clarity > 0f, listOfNotNull(
                (if (film) "kept inside the local range, so no halo" else "deepens thin lines").takeIf { p.sharpen > 0f },
                "lifts medium-sized detail".takeIf { p.clarity > 0f }).joinToString("; "),
                "sharpness set to zero"),
            stage(PictureProcessingStage.COLOUR_TONE, p.colour > 0f || !p.tone.neutral || !p.lookTone.neutral,
                listOfNotNull("lifts muted colours, protecting skin".takeIf { p.colour > 0f },
                    "shapes light for this look".takeIf { !p.lookTone.neutral },
                    "applies your light and colour changes".takeIf { !p.tone.neutral }).joinToString("; "), "colour and light set to zero"),
            stage(PictureProcessingStage.TEXTURE, p.grain > 0f || p.deband > 0f,
                if (p.grain > 0f) "adds film grain" else "adds invisible dither against banding", "grain set to zero"),
            PictureStageDecision(PictureProcessingStage.DISPLAY_ADAPTATION, eyeStage, when {
                eyeStage -> "fits the picture to each eye"
                input.eye != PictureEyeRequest.NONE -> "this film can't use the per-eye stage"
                else -> "normal screen"
            }),
        )
    }
}
