package com.sole.cinevault.audiofx

import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * B13-10: complete listening characters, not renamed reverbs. Each differs from the others in tone,
 * dynamics or room, and uses the same controls the person can move afterwards.
 */
internal data class SoundExperience(
    val name: String,
    val note: String,
    /** Tone as (frequency in Hz, dB). Fitted to whatever bands the device's equalizer has. */
    val tone: List<Pair<Int, Int>>,
    val bass: Int = 0,
    val width: Int = 0,
    val room: Short = 0,
    val compressor: Int = 0,
    val limiter: Boolean = false,
) {
    /** The curve at each device band, straight lines on a musical (log) frequency scale. */
    fun bands(centresHz: List<Int>): List<Int> = centresHz.map { hz ->
        val above = tone.indexOfFirst { it.first >= hz }
        when {
            tone.isEmpty() -> 0
            above == 0 -> tone.first().second
            above < 0 -> tone.last().second
            else -> {
                val (f0, d0) = tone[above - 1]; val (f1, d1) = tone[above]
                val t = ln(hz.toDouble() / f0) / ln(f1.toDouble() / f0)
                (d0 + (d1 - d0) * t).roundToInt()
            }
        }
    }
}

internal val SOUND_EXPERIENCES = listOf(
    SoundExperience("Studio Reference", "Flat tone, no room effects. Studio may mix surround to stereo.", listOf(60 to 0, 14_000 to 0)),
    SoundExperience("Private Theatre", "A small, warm room.",
        listOf(60 to 2, 230 to 1, 910 to 0, 3_600 to 1, 14_000 to -1), bass = 250, width = 200, room = 1),
    SoundExperience("Grand Cinema", "Large room, deeper bass, wide sound.",
        listOf(60 to 4, 230 to 1, 910 to -1, 3_600 to 2, 14_000 to 2), bass = 400, width = 450, room = 3),
    SoundExperience("Concert Hall", "Long natural hall for music and musicals.",
        listOf(60 to 0, 910 to 0, 3_600 to 1, 14_000 to 2), width = 500, room = 5),
    SoundExperience("Action Impact", "Strong bass and attack, dry so hits stay sharp.",
        listOf(60 to 6, 230 to 3, 910 to -1, 3_600 to 3, 14_000 to 2), bass = 750, width = 300, compressor = 20, limiter = true),
    SoundExperience("Midnight Cinema", "Quiet bass, clear voices, small jumps in loudness.",
        listOf(60 to -4, 230 to -1, 910 to 3, 3_600 to 4, 14_000 to 0), width = 100, compressor = 70, limiter = true),
)
