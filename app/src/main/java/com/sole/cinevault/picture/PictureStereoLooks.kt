package com.sole.cinevault.picture

/**
 * What one eye of a packed 3D film really gets. The file's own size says little: a 1920 x 1080 Half side-by-side film
 * has 960 columns per eye, and Full side by side at 3840 x 1080 is no 4K film.
 */
data class PictureEyeSource(val columns: Int, val rows: Int, val squeeze: Squeeze, val quality: PictureSourceQuality) {
    enum class Squeeze(val label: String) { NONE("full size"), COLUMNS("half the columns"), ROWS("half the rows") }

    companion object {
        /** Shapes a whole film can have; a packed Half film keeps that shape. */
        private val FILM_SHAPES = 1.3f..2.8f
        /** Below this many bits a second for each packed pixel compression shows: 3.5 Mbps at 1920 x 1080. */
        private const val LOW_BITS = 3_500_000.0 / (1920 * 1080)
        /** A squeezed picture is busier: tools/stereovision/eye_source.py finds the same codec error at 1.6 to 2.1 times the bits. */
        private const val SQUEEZED_NEEDS = 1.75

        fun of(width: Int, height: Int, topBottom: Boolean, bitrate: Long?): PictureEyeSource? {
            if (width < 4 || height < 4) return null
            val squeezed = width.toFloat() / height in FILM_SHAPES
            val bits = bitrate?.takeIf { it > 0 }?.let { it.toDouble() / (width.toDouble() * height) / if (squeezed) SQUEEZED_NEEDS else 1.0 }
            return PictureEyeSource(
                columns = if (topBottom) width else width / 2, rows = if (topBottom) height / 2 else height,
                squeeze = if (!squeezed) Squeeze.NONE else if (topBottom) Squeeze.ROWS else Squeeze.COLUMNS,
                quality = when {
                    bits == null -> PictureSourceQuality.UNKNOWN
                    bits < LOW_BITS -> PictureSourceQuality.LOW
                    bits >= LOW_BITS * 2.5 -> PictureSourceQuality.HIGH
                    else -> PictureSourceQuality.MEDIUM
                })
        }
    }
}

/**
 * The looks for 3D on the glasses. In 2D nothing here is used. The flat looks differ mostly in sharpness of
 * single pixels, which is close to the limit of sight on the glasses, so in 3D they looked alike
 * (tools/stereovision/looks.py). Here each look has a job of its own:
 * Natural stays closest to the true picture, Cinema shapes light and colour, Crystal lifts medium-sized detail
 * (clarity), Comfort softens bright and busy parts, and Auto sets clarity by what the file can bear.
 */
object PictureStereoLooks {
    /** [clarity] and [tone] belong to the look: they aren't sliders, and the viewer's own light and colour come on top. */
    data class Recipe(val sharpen: Float, val deband: Float, val colour: Float, val clarity: Float = 0f,
                      val tone: PictureTone = PictureTone.NEUTRAL, val denoise: Float = 0f)

    /** With missing columns rebuilt, half the sharpening is closer to the true picture on film; drawings keep it all. */
    const val REBUILT_SHARPEN = 0.5f

    fun recipe(look: PicturePreset, content: PictureContent, eye: PictureEyeSource, grain: PictureGrain = PictureGrain.UNKNOWN): Recipe {
        val drawn = content == PictureContent.ANIME || content == PictureContent.ANIMATION
        val weak = eye.quality == PictureSourceQuality.LOW
        val film = when (look) {
            PicturePreset.CINEMA -> Recipe(.30f, .60f, .24f, .45f, PictureTone(contrast = .40f, shadows = .20f))
            PicturePreset.SHARP -> Recipe(.50f, .40f, .12f, 1.50f)
            PicturePreset.COMFORT -> Recipe(.10f, .60f, .04f, 0f, PictureTone(brightness = -.05f, contrast = -.15f, highlights = -.30f, warmth = .10f))
            PicturePreset.ADAPTIVE -> auto(eye, drawn, grain)
            PicturePreset.VIVID -> Recipe(.40f, .50f, .45f, .30f)
            PicturePreset.RESTORE -> Recipe(.30f, .80f, .10f, 0f, denoise = .50f)
            else -> Recipe(.40f, .50f, .06f)
        }
        // Clarity would lift coding blocks and grain along with the picture.
        val held = if (look == PicturePreset.ADAPTIVE) film else film.copy(
            clarity = film.clarity * if (weak) .65f else 1f, deband = (film.deband + if (weak) .15f else 0f).coerceAtMost(1f))
        // Drawings have large flat colours and hard lines: more gradient care, less clarity and less colour.
        return if (!drawn) held else held.copy(clarity = held.clarity * .7f, colour = held.colour * .7f, deband = (held.deband + .15f).coerceAtMost(1f))
    }

    private fun auto(eye: PictureEyeSource, drawn: Boolean, grain: PictureGrain): Recipe = when {
        drawn && eye.quality == PictureSourceQuality.LOW -> Recipe(.30f, .70f, .10f, .40f, denoise = .50f)
        grain == PictureGrain.HEAVY -> Recipe(.25f, .35f, .12f, .45f)
        eye.quality == PictureSourceQuality.LOW -> Recipe(.30f, .65f, .12f, .45f)
        eye.quality == PictureSourceQuality.HIGH -> Recipe(.35f, .45f, .15f, 1.00f, PictureTone(contrast = .15f))
        else -> Recipe(.35f, .50f, .15f, .75f, PictureTone(contrast = .10f))
    }

    fun autoReason(content: PictureContent, eye: PictureEyeSource, grain: PictureGrain): String = when {
        eye.quality == PictureSourceQuality.LOW -> "a strongly compressed film, so detail is lifted with care"
        grain == PictureGrain.HEAVY && content == PictureContent.FILM -> "keeps the film's grain"
        eye.quality == PictureSourceQuality.HIGH -> "a clean film, so detail is lifted clearly"
        eye.quality == PictureSourceQuality.UNKNOWN -> "a medium setting until the film's bitrate is known"
        else -> "medium detail lift for this film's bitrate"
    }

    /** The values really sent to the graphics chip, for the Lab and the Test Lab. Fixed words and numbers only. */
    fun report(look: PicturePreset, p: PictureShaderParams, eye: PictureEyeSource?, rebuilt: Boolean): Map<String, String> {
        fun n(v: Float) = "%.2f".format(java.util.Locale.US, v)
        val t = p.light
        return linkedMapOf(
            "look" to look.name, "look.recipe" to if (eye == null) "2D" else "3D", "content" to p.content.name, "strength" to n(p.amount),
            "eye.columns" to (eye?.columns?.toString() ?: "none"), "eye.rows" to (eye?.rows?.toString() ?: "none"),
            "eye.squeeze" to (eye?.squeeze?.name ?: "none"), "eye.quality" to (eye?.quality?.name ?: "none"),
            "sharpen" to n(p.sharpen), "sharpen.halvedForRebuild" to
                (rebuilt && p != PictureShaderParams.OFF && (p.content == PictureContent.FILM || p.content == PictureContent.AUTO)).toString(), "clarity" to n(p.clarity), "deband" to n(p.deband),
            "denoise" to n(p.denoise), "colour" to n(p.colour), "brightness" to n(t.brightness), "contrast" to n(t.contrast), "shadows" to n(t.shadows),
            "highlights" to n(t.highlights), "saturation" to n(t.saturation), "warmth" to n(t.warmth), "tint" to n(t.tint))
    }
}
