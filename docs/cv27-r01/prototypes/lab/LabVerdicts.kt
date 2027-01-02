// Lane V, CV27-R01. Proposed pure data model for Test Lab results (sections 11 and 13). Research, not app code.
// No Android, no film names, no paths. Codex may copy it into glasses/capture/.
package com.sole.cinevault.lanev

/** Where a fact comes from. Two kinds of GPU number can never be shown as one. */
enum class Source(val label: String) {
    APP("Read by CineVault"), FILE("Saved file opened and checked"),
    GPU_LIVE("Real GPU time, film playing"), GPU_TEST("Speed test, test picture, film paused"), PERSON("Your answer")
}

/** What the app itself found. [OBSERVED] = seen, but the app can't say if it is right. It never counts as passed. */
enum class Machine { NOT_RUN, PASS, FAIL, OBSERVED, INTERRUPTED, NOT_APPLICABLE }

/** What the person said. [CANNOT_TELL] is an answer and closes the question without passing it. */
enum class Human { NOT_NEEDED, AWAITING, GOOD, BAD, CANNOT_TELL }

/** Something missing before the check could start. Never used for a check that started and failed. */
enum class Blocker(val label: String) {
    NO_GLASSES("connect the glasses"), GLASSES_2D("switch the glasses to 3D"), GLASSES_3D("switch the glasses to 2D"),
    LAYOUT("confirm the 3D layout"), HDR("needs an SDR film"), SIZE("film size not supported"), NOT_PLAYING("press Play"),
    RECORDING("finish the recording"), HOT("let the device cool"), SPACE("free some storage"), NO_TRACK("film has no such track")
}

data class Reading(val name: String, val value: String, val source: Source, val samples: Int? = null)

data class Check(
    val id: String, val needsPerson: Boolean, val machine: Machine = Machine.NOT_RUN, val human: Human = if (needsPerson) Human.AWAITING else Human.NOT_NEEDED,
    val blocker: Blocker? = null, val reason: String? = null, val readings: List<Reading> = emptyList(),
    /** How much of the planned time was really measured, so a stop at 38 of 60 s keeps its value. */
    val measuredMs: Long = 0, val plannedMs: Long = 0,
) {
    val state: State get() = when {
        machine == Machine.FAIL || human == Human.BAD -> State.FAILED
        machine == Machine.NOT_APPLICABLE -> State.NOT_APPLICABLE
        blocker != null -> State.BLOCKED
        machine == Machine.NOT_RUN -> State.NOT_RUN
        machine == Machine.INTERRUPTED -> State.PARTLY
        needsPerson && human == Human.AWAITING -> State.AWAITING_YOU
        human == Human.CANNOT_TELL -> State.PARTLY
        // Observed needs a person. Without one nothing was proven.
        machine == Machine.OBSERVED && human != Human.GOOD -> State.PARTLY
        else -> State.PASSED
    }
}

enum class State(val label: String) {
    PASSED("Passed"), FAILED("Failed"), AWAITING_YOU("Awaiting Your Review"), BLOCKED("Blocked"),
    PARTLY("Partly tested"), NOT_RUN("Not run"), NOT_APPLICABLE("Not for this film")
}

/** One run. It is bound to one build and one device, and saved after every change. */
data class Run(val id: String, val build: String, val device: String, val glasses: String, val startedAt: Long, val checks: List<Check>) {
    /** The worst thing first. Checks that don't apply to this film are left out of the count. */
    val overall: State get() {
        val s = checks.map { it.state }.filter { it != State.NOT_APPLICABLE }
        return listOf(State.FAILED, State.BLOCKED, State.AWAITING_YOU, State.PARTLY, State.NOT_RUN).firstOrNull { it in s }
            ?: if (s.isEmpty()) State.NOT_APPLICABLE else State.PASSED
    }
    val line: String get() {
        val s = checks.map { it.state }.filter { it != State.NOT_APPLICABLE }
        return "${overall.label} · ${s.count { it == State.PASSED }} of ${s.size} passed" +
            s.filter { it == State.AWAITING_YOU }.size.let { if (it > 0) " · $it need you" else "" }
    }
    fun answer(id: String, a: Human) = copy(checks = checks.map { c ->
        if (c.id != id || !c.needsPerson || c.machine == Machine.NOT_RUN || a == Human.NOT_NEEDED) c else c.copy(human = a) })
}

/**
 * Physical acceptance is a separate record. It is never derived from one run: a requirement is accepted for one
 * build on one device, by the owner, and a new build makes it open again unless the change can't reach it.
 */
data class Acceptance(val requirement: String, val build: String, val device: String, val runIds: List<String>, val acceptedBy: String?, val at: Long?) {
    fun holdsFor(build: String, device: String, touched: Set<String>) =
        acceptedBy != null && runIds.isNotEmpty() && device == this.device && (build == this.build || requirement !in touched)
}
