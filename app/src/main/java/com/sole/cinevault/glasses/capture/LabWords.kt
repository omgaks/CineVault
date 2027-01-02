package com.sole.cinevault.glasses.capture

/** How a check ended, for the person. The exact text stays in the report and under the engineer view. */
internal enum class LabOutcome { WAITING, GOOD, PROBLEM, NOT_TESTED }

internal fun labOutcome(result: String?): LabOutcome = when {
    result == null || result == "PENDING" -> LabOutcome.WAITING
    result.startsWith("PASS") || result.startsWith("OBSERVED") -> LabOutcome.GOOD
    result.startsWith("FAIL") -> LabOutcome.PROBLEM
    else -> LabOutcome.NOT_TESTED
}

/** Every check in plain words. An unknown one is shown as it is rather than hidden. */
internal fun labStepName(step: String): String = when (step) {
    "session.preflight" -> "Film is ready"
    "player.ready" -> "Player is ready"
    "player.advance" -> "Film is moving"
    "video.frames" -> "Pictures are arriving"
    "display.external" -> "Glasses screen"
    "picture.active" -> "Picture Studio"
    "picture.compare" -> "Compare with original"
    "picture.rebuild" -> "StereoVision"
    "capture.eligible" -> "Recording"
    "audio.route" -> "Sound output"
    "subtitle.tracks" -> "Subtitles"
    "playback.cycle" -> "Jump and resume"
    "stereo.format" -> "3D layout"
    "checkpoint.manual" -> "What you saw and heard"
    else -> step
}

/** One question at a time; ids are the same as in the report, so old reports stay comparable. */
internal val labQuestions = linkedMapOf(
    "alignment" to "Do you see one picture, with natural depth?",
    "comfort" to "Is it free of double images and flicker?",
    "motion" to "Is the motion smooth?",
    "sync" to "Do lips and sound match?",
    "subtitles" to "Can you read the subtitles?",
)

internal fun nextLabQuestion(answers: Map<String, String>): String? =
    labQuestions.keys.firstOrNull { it !in answers }

internal fun labSummary(results: Map<String, String>, verdict: String): String {
    val outcomes = results.filterKeys { it != "checkpoint.manual" && it != "comparison.images" }.values.map(::labOutcome)
    val problems = outcomes.count { it == LabOutcome.PROBLEM }
    val untested = outcomes.count { it == LabOutcome.NOT_TESTED }
    return when {
        problems > 0 || verdict == "FAIL" -> "Something needs a look"
        untested > 0 -> "Good so far, $untested not tested"
        verdict == "PASS" -> "Everything tested is good"
        else -> "The automatic checks are good"
    }
}
