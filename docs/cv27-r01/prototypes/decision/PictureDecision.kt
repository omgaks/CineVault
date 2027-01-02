package com.sole.cinevault.picture.decision

/** Research prototype, CV27 R06. Pure data and pure functions: no Android, no storage, no player. */
enum class Kind(val label: String) { FILM("Film"), ANIME("Anime"), ANIMATION("Animation") }
enum class Confidence { LOW, MEDIUM, HIGH }
enum class Quality { ECO, BALANCED, MAX }

/** Where evidence comes from. [fromFile]: read out of the file itself, so it is only valid for one file revision. */
enum class Source(val label: String, val fromFile: Boolean) {
    LIBRARY("your library", false), EMBEDDED("a tag in the file", true), FILENAME("the file name", false),
    VISUAL("visual analysis", true), FALLBACK("a safe default", false)
}

/** What a manual choice covers. The narrowest one wins. */
enum class Scope(val label: String) { FILE("this file"), FILM("this film"), SERIES("the whole series") }

/**
 * A choice made by the viewer, the only thing that is ever stored as a preference. [kind] null is an explicit Auto.
 * There is no way to make one from a [PictureDecision]: see [PictureDecision.toStore].
 */
class ManualChoice private constructor(val scope: Scope, val kind: Kind?, val revision: String?) {
    companion object {
        /** Call from a tap handler only. [revision] is the file as it was when the viewer chose. */
        fun byViewer(scope: Scope, kind: Kind?, revision: String?) = ManualChoice(scope, kind, revision)
    }
}

/** One automatic finding. [kind] null: it was looked at and gave no answer, which is not evidence for Film. */
data class Signal(
    val source: Source, val kind: Kind?, val confidence: Confidence, val reason: String,
    /** The file revision it was read from. Required for a [Source.fromFile] source. */
    val revision: String? = null,
)

/** What the pixels said, kept apart so that "no clear frames" is never shown as "mixed". */
enum class VisualAnswer(val text: String) {
    CLEAR("clear"), SPLIT("the frames point to different kinds"), UNCLEAR("most frames gave no clear answer"), TOO_FEW("too few usable frames")
}

data class Visual(val answer: VisualAnswer, val signal: Signal)

/** Is the picture made larger by CineVault, or only by the screen? */
sealed interface Scaling {
    data object None : Scaling
    data class ScreenOnly(val factor: Float) : Scaling
    data class Enlarged(val width: Int, val height: Int) : Scaling
}

/** What the viewer asked for. [kind] null is Auto. */
data class Selected(val enabled: Boolean, val kind: Kind?, val quality: Quality)

/** What really runs now, from the installed chain and the frame counter. Never copied from [Selected]. */
data class Active(val running: Boolean, val kind: Kind?, val strength: Float, val scaling: Scaling, val standby: String?)

data class PictureDecision(
    val kind: Kind, val confidence: Confidence,
    /** Null when the viewer decided. */
    val source: Source?,
    val choice: ManualChoice?,
    val reason: String,
    val supporting: List<Source>, val disagreeing: List<String>,
    /** Evidence that was left out, and why. */
    val ignored: List<String>,
    /** The file this was decided for. */
    val revision: String?,
) {
    val manual get() = choice != null
    val revisable get() = !manual

    /** Costly anime-only stages: the viewer's word, or library evidence at MEDIUM or better. As in b18. */
    val heavyAnimeEligible get() = kind == Kind.ANIME &&
        (manual || (source == Source.LIBRARY && confidence != Confidence.LOW))

    /** What may be written as a preference. Always null for an automatic decision. */
    fun toStore(): ManualChoice? = choice

    fun explain(): String {
        val first = if (choice != null) "${kind.label}, chosen by you for ${choice.scope.label}."
            else if (source == Source.FALLBACK) "${kind.label}, as a safe default: $reason."
            else "${kind.label}, from ${source!!.label}: $reason."
        return (listOf(first) + disagreeing.map { "$it." }).joinToString(" ")
    }
}

object PictureDecider {
    /**
     * One answer from ALL evidence known now. Callers keep the evidence and call this again when something arrives;
     * they never keep an old answer to apply later, so the order of arrival can't change the result.
     */
    fun decide(revision: String?, choices: List<ManualChoice>, signals: List<Signal>): PictureDecision {
        val ignored = mutableListOf<String>()
        val own = choices.firstOrNull { it.scope == Scope.FILE }
        // An explicit Auto on this file blocks a wider choice. Otherwise film comes before series.
        val choice = if (own != null) own.takeIf { it.kind != null }
            else choices.filter { it.kind != null }.minByOrNull { it.scope }

        val usable = signals.filter { s ->
            val stale = s.source.fromFile && (revision == null || s.revision != revision)
            if (stale) ignored += "${s.source.label}: read from another version of this file"
            !stale
        }
        val auto = automatic(usable)
        if (choice != null) {
            val notes = if (choice.scope == Scope.FILE && choice.revision != null && choice.revision != revision)
                listOf("The file has changed since you chose") else emptyList()
            return PictureDecision(choice.kind!!, Confidence.HIGH, null, choice, "chosen by you",
                auto.supporting.filter { auto.kind == choice.kind }, notes, ignored, revision)
        }
        return auto.copy(ignored = ignored, revision = revision)
    }

    private fun automatic(signals: List<Signal>): PictureDecision {
        fun best(source: Source) = signals.filter { it.source == source && it.kind != null }.maxByOrNull { it.confidence }
        val visual = signals.lastOrNull { it.source == Source.VISUAL }
        val seen = visual?.kind
        val lead = best(Source.LIBRARY) ?: best(Source.EMBEDDED) ?: best(Source.FILENAME)
        val note = when {
            visual == null -> null
            seen == null -> "Visual analysis gave no clear answer: ${visual.reason}"
            lead != null && seen != lead.kind -> "Visual analysis saw ${seen.label.lowercase()}"
            else -> null
        }
        fun made(kind: Kind, c: Confidence, s: Source, reason: String, support: List<Source>, notes: List<String>) =
            PictureDecision(kind, c, s, null, reason, support, notes, emptyList(), null)

        if (lead == null) return if (seen != null)
            // The picture alone: weak, and never enough for heavy stages.
            made(seen, Confidence.LOW, Source.VISUAL, visual!!.reason, listOf(Source.VISUAL), emptyList())
        else made(Kind.FILM, Confidence.LOW, Source.FALLBACK,
            signals.firstOrNull { it.source == Source.LIBRARY }?.reason ?: "nothing reliable is known yet", emptyList(), listOfNotNull(note))

        val library = lead.source == Source.LIBRARY
        val agrees = seen == lead.kind
        // Chinese or Korean animation: the library can't tell the art style, a clear look can.
        if (library && lead.confidence == Confidence.MEDIUM && lead.kind == Kind.ANIMATION && seen == Kind.ANIME && visual!!.confidence >= Confidence.MEDIUM)
            return made(Kind.ANIME, Confidence.MEDIUM, Source.LIBRARY, "animated, and drawn like anime", listOf(Source.LIBRARY, Source.VISUAL), emptyList())
        return made(lead.kind!!, if (library && agrees) Confidence.HIGH else lead.confidence, lead.source, lead.reason,
            listOf(lead.source) + (if (agrees) listOf(Source.VISUAL) else emptyList()), listOfNotNull(note))
    }

    /**
     * Same majority rule as b18 (60% of usable frames, no rival above 30%), but it says which of the two
     * different failures happened. [votes] holds only the frames that gave an answer.
     */
    fun visual(votes: Map<Kind, Int>, usable: Int, revision: String): Visual {
        fun none(a: VisualAnswer) = Visual(a, Signal(Source.VISUAL, null, Confidence.LOW, a.text, revision))
        if (usable < 3) return none(VisualAnswer.TOO_FEW)
        val top = votes.maxByOrNull { it.value } ?: return none(VisualAnswer.UNCLEAR)
        val rival = votes.filterKeys { it != top.key }.values.maxOrNull() ?: 0
        if (rival * 10 > usable * 3) return none(VisualAnswer.SPLIT)
        if (top.value * 10 < usable * 6) return none(if (rival > 0) VisualAnswer.SPLIT else VisualAnswer.UNCLEAR)
        return Visual(VisualAnswer.CLEAR, Signal(Source.VISUAL, top.key, if (top.value >= 4) Confidence.MEDIUM else Confidence.LOW,
            "${top.value} of $usable frames agree", revision))
    }

    /** From what the chain outputs, not from what was planned. All sizes are one eye's, or the whole flat frame. */
    fun scaling(sourceW: Int, sourceH: Int, chainW: Int, chainH: Int, shownW: Int, shownH: Int): Scaling = when {
        sourceW <= 0 || sourceH <= 0 || shownW <= 0 || shownH <= 0 -> Scaling.None
        chainW > sourceW && chainH > sourceH -> Scaling.Enlarged(chainW, chainH)
        else -> minOf(shownW.toFloat() / sourceW, shownH.toFloat() / sourceH).let { if (it > 1.01f) Scaling.ScreenOnly(it) else Scaling.None }
    }
}

/** The one line for the panel: Selected and Active stay separate. */
fun statusLine(selected: Selected, active: Active): String = when {
    !selected.enabled -> "Off"
    !active.running -> "Standby: " + (active.standby ?: "waiting for the film")
    else -> "Active" + when (val s = active.scaling) {
        is Scaling.Enlarged -> ", enlarged to ${s.width} × ${s.height}"
        is Scaling.ScreenOnly -> ", not enlarged: the screen stretches the picture"
        Scaling.None -> ""
    }
}
