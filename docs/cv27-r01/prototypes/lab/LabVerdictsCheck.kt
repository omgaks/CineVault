// Host checks of LabVerdicts.kt and of the b18 report rule it would replace.
package com.sole.cinevault.lanev

import com.sole.cinevault.glasses.capture.*
import java.util.zip.*

private var n = 0
private fun same(what: String, want: Any?, got: Any?) { n++; check(want == got) { "$what: wanted $want, got $got" } }

private fun b18(plan: LabPlan, results: Map<String, String>, human: String): String {
    val bytes = java.io.ByteArrayOutputStream()
    ZipOutputStream(bytes).use { it.labReport("r", results, human, plan = plan) }
    ZipInputStream(bytes.toByteArray().inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break
        if (e.name == "report.json") return com.google.gson.JsonParser.parseString(z.readBytes().decodeToString()).asJsonObject["overall"].asString } }
    error("no report")
}

fun main() {
    // The best answers each b18 step can give, copied from TestLab.kt:384-566.
    val best = mapOf("picture.active" to "OBSERVED · enabled, GPU processing unverified", "picture.compare" to "OBSERVED · controller switch only, no image comparison")
    for ((name, plan) in LabPlan.presets) println("b18 best possible, every answer PASS: $name -> ${b18(plan, plan.steps.associateWith { best[it] ?: "PASS · x" }, "PASS")}")
    val play = LabPlan.presets.first().second
    println("b18 film without subtitles, subtitles answered SKIP, rest PASS: " + b18(play, play.steps.associateWith { "PASS" }, humanVerdict(labObservations.keys.associateWith { if (it == "subtitles") "SKIP" else "PASS" })))

    val ok = Check("frames", false, Machine.PASS); val eye = Check("alignment", true, Machine.OBSERVED)
    same("waiting", State.AWAITING_YOU, eye.state); same("good", State.PASSED, eye.copy(human = Human.GOOD).state)
    same("observed alone never passes", State.PARTLY, Check("x", false, Machine.OBSERVED).state)
    same("machine pass doesn't replace the person", State.AWAITING_YOU, eye.copy(machine = Machine.PASS).state)
    same("person can't hide a failure", State.FAILED, eye.copy(machine = Machine.FAIL, human = Human.GOOD).state)
    same("started then failed isn't blocked", State.FAILED, ok.copy(machine = Machine.FAIL, blocker = Blocker.SPACE).state)
    same("blocked", State.BLOCKED, ok.copy(machine = Machine.NOT_RUN, blocker = Blocker.GLASSES_2D).state)
    val stop = Check("rebuild", false, Machine.INTERRUPTED, measuredMs = 38_000, plannedMs = 60_000); same("interrupted keeps time", State.PARTLY, stop.state)
    val subs = Check("subtitles", true, Machine.NOT_APPLICABLE)
    val run = Run("r", "b18", "Xiaomi Pad 7", "RayNeo Air 4 Pro", 0, listOf(ok, eye, subs))
    same("not for this film doesn't count", "Awaiting Your Review · 1 of 2 passed · 1 need you", run.line)
    same("answered", State.PASSED, run.answer("alignment", Human.GOOD).overall); same("bad wins", State.FAILED, run.answer("alignment", Human.BAD).overall)
    same("no answer before it ran", Human.AWAITING, run.copy(checks = listOf(eye.copy(machine = Machine.NOT_RUN))).answer("alignment", Human.GOOD).checks[0].human)
    same("only not applicable", State.NOT_APPLICABLE, run.copy(checks = listOf(subs)).overall)
    // Every state combination gives one state, and nothing passes without a pass or a good answer.
    for (m in Machine.entries) for (h in Human.entries) for (b in listOf(null) + Blocker.entries) for (p in listOf(true, false)) {
        val c = Check("x", p, m, h, b); n++
        if (c.state == State.PASSED) check(b == null && (m == Machine.PASS || h == Human.GOOD) && (!p || h != Human.AWAITING)) { "$c" } }
    val a = Acceptance("3D geometry", "b18", "Pad", listOf("r"), "owner", 1)
    same("same build", true, a.holdsFor("b18", "Pad", setOf("3D geometry"))); same("touched", false, a.holdsFor("b19", "Pad", setOf("3D geometry")))
    same("untouched", true, a.holdsFor("b19", "Pad", setOf("audio"))); same("other device", false, a.holdsFor("b18", "Vivo", emptySet())); same("not accepted", false, a.copy(acceptedBy = null).holdsFor("b18", "Pad", emptySet()))
    println("model checks passed: $n")

    // Recording clocks, real app classes: where the limits sit.
    val pts = CapturePts(); pts.submit(0); same("first", 1, pts.submitted)
    same("same time twice", true, runCatching { pts.submit(0) }.isFailure); same("late order", true, runCatching { pts.accept(5) }.isFailure)
    pts.accept(0); same("complete", true, pts.complete()); pts.submit(179_999_000); same("one frame left", false, pts.complete()); same("over 180 s", true, runCatching { pts.submit(180_000_001) }.isFailure)
    val queue = CapturePts(); repeat(64) { queue.submit(it + 0L) }; same("encoder 64 frames behind", true, runCatching { queue.submit(64) }.isFailure)
    for ((limit, name) in listOf(CaptureClock() to "default", CaptureClock(180_000, 360_000) to "extended")) { var t = 0L; while (limit.tick(t, false)) t += 39; println("$name recording ends at ${limit.elapsed} ms") }
    println("audio guard 100 ms: allowed steady drift 90 s = ${100_000 / 90} ppm, 180 s = ${100_000 / 180} ppm")
}
