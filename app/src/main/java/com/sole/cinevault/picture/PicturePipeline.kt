package com.sole.cinevault.picture

/** The stages of the picture chain, in the order the shader and the passes run them. */
enum class PictureProcessingStage {
    SOURCE_ANALYSIS, ARTIFACT_REPAIR, CHROMA_RECONSTRUCTION, RECONSTRUCTION,
    SCALE, ADAPTIVE_SHARPEN, COLOUR_TONE, TEXTURE, DISPLAY_ADAPTATION,
}
enum class PictureQualityTier { ECO, BALANCED, MAX }
