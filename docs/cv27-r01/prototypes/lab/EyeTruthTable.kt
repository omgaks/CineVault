// Lane V, CV27-R01. Host-only. Runs the app's own pure planners (b18, 3fd155e8) over every combination and
// then traces surface pixels back to the film with a model of the drawing steps. Not a device test.
package com.sole.cinevault.lanev

import com.sole.cinevault.glasses.display.*
import com.sole.cinevault.glasses.stereo.*
import com.sole.cinevault.picture.*
import com.sole.cinevault.picture.stereo.*
import java.io.File
import kotlin.math.abs

enum class Pack { MONO, SBS, TB }
data class Film(val id: String, val name: String, val parent: String, val w: Int, val h: Int, val pack: Pack, val view: Float,
                val sdr: Boolean = true, val safe: Boolean = true, val note: String = "")
enum class Glasses(val sw: Int, val sh: Int, val hw3d: Boolean, val forced: Boolean, val auto: Boolean) {
    HW2D(1920, 1080, false, false, true), HW3D(3840, 1080, true, false, true),
    HW2D_FORCED(1920, 1080, false, true, true), HW3D_AUTO_OFF(3840, 1080, true, false, false)
}
enum class Cap { CLEAN, FULL_PACKED, FULL_LEFT, FULL_RIGHT }
/** One film view seen: which, how much of it is visible, its drawn width/height against the true shape. */
data class Seen(val view: Int, val part: Float, val shape: Float)

val films = listOf(
    Film("2D", "Film.mkv", "Movies", 1920, 1080, Pack.MONO, 16f / 9),
    Film("2D scope", "Film.mkv", "Movies", 1920, 800, Pack.MONO, 2.4f),
    Film("HSBS 16:9, HSBS in name", "Film.HSBS.1080p.mkv", "Movies", 1920, 1080, Pack.SBS, 16f / 9),
    Film("HSBS 16:9, only '3D' in name", "Film.3D.1080p.mkv", "Movies", 1920, 1080, Pack.SBS, 16f / 9),
    Film("HSBS 16:9, no marker", "Film.mkv", "Movies", 1920, 1080, Pack.SBS, 16f / 9),
    Film("HSBS 1920x800, HSBS in name", "Film.HSBS.mkv", "Movies", 1920, 800, Pack.SBS, 2.4f),
    Film("HSBS 1920x800, no marker", "Film.mkv", "Movies", 1920, 800, Pack.SBS, 2.4f),
    Film("HSBS 1920x800, 'Full' in title", "Full.Film.HSBS.mkv", "Movies", 1920, 800, Pack.SBS, 2.4f),
    Film("FSBS 3840x1080, FSBS in name", "Film.FSBS.mkv", "Movies", 3840, 1080, Pack.SBS, 16f / 9),
    Film("FSBS 3840x1080, 'Half' in title, SBS", "Half.Film.SBS.mkv", "Movies", 3840, 1080, Pack.SBS, 16f / 9),
    Film("FSBS 3840x1080, no marker", "Film.mkv", "Movies", 3840, 1080, Pack.SBS, 16f / 9),
    Film("FSBS 7680x2160, FSBS in name", "Film.FSBS.mkv", "Movies", 7680, 2160, Pack.SBS, 16f / 9),
    Film("HTB 16:9, HTAB in name", "Film.HTAB.mkv", "Movies", 1920, 1080, Pack.TB, 16f / 9),
    Film("FTB 1920x2160, FTAB in name", "Film.FTAB.mkv", "Movies", 1920, 2160, Pack.TB, 16f / 9),
    Film("HSBS 16:9 untagged colour", "Film.HSBS.1080p.mkv", "Movies", 1920, 1080, Pack.SBS, 16f / 9, sdr = false),
    Film("HSBS 16:9 HDR10", "Film.HSBS.1080p.mkv", "Movies", 1920, 1080, Pack.SBS, 16f / 9, sdr = false, safe = false),
    Film("CineVault packed clip 1280x360", "CineVault_b18_Full-Packed_20270101_120000_ab12.mp4", "CineVault", 1280, 360, Pack.SBS, 16f / 9),
    Film("HSBS 1920x800 HDR10", "Film.HSBS.mkv", "Movies", 1920, 800, Pack.SBS, 2.4f, sdr = false, safe = false),
)
/** The owner's two measured tiers are b17 isolated-test numbers; they only decide admission here. */
val gpu = StereoGpu(true, null, listOf(
    StereoTiming(StereoTier.BALANCED, 6.1f, 6.37f, 9.4f, 1.5f, .6f, 4.5f, 12), StereoTiming(StereoTier.LITE, 2.1f, 2.57f, 3.3f, .7f, .1f, 1.4f, 12)))

internal class Out(val decision: StereoPlaybackDecision, val kind: StereoEvidenceKind, val passes: List<PicturePass>, val eyes: EyePresentation,
          val black: String?, val rebuild: String, val aspect: Float,
          /** surface pixel -> film uv, or null for black */ val map: (Float, Float) -> Pair<Float, Float>?)

/** [frozen] models B-09: the output shape taken from an old window. */
internal fun run(f: Film, packing: PackingChoice, global: StereoModeChoice, g: Glasses, rebuildOn: Boolean, look: Boolean, frozen: Float? = null, b17: Boolean = false): Out {
    val media = TechnicalMedia(f.w, f.h, 1f, "video/avc", null, null, f.name, f.parent)
    // The b17 rule is still in the file (TechnicalMedia.decision) but nothing calls it any more.
    val decision = if (b17) media.decision(packing.mode ?: global.toOverride(), true) else media.resolved(packing, global, true)
    val plan = ExternalStereoRenderPlanner.plan(decision, true)
    val active = g.forced || (g.auto && looksLikeDualEyeDisplay(g.sw, g.sh))       // GlassesDisplay3d.active
    val surfaceDual = g.auto && looksLikeDualEyeDisplay(g.sw, g.sh)
    val request = OutputRequest(plan.mode, active || surfaceDual)
    val aspect = media.eyeAspect(request.mode, packing)
    val ask = when { !request.dual -> PictureEyeRequest.NONE; request.native -> PictureEyeRequest.SIDE_BY_SIDE
        request.vertical -> PictureEyeRequest.TOP_BOTTOM; else -> PictureEyeRequest.COPY }
    val confirmed = if (packing == PackingChoice.HALF_SBS && global == StereoModeChoice.OFF) null else packing
    val source = StereoRebuildSource(f.w, f.h, 1f, 23.976f, 0, f.sdr, false, confirmed, true)
    val rebuild = if (rebuildOn) StereoRebuildPolicy.plan(true, request.native, source, gpu, false, null) else null
    val chain = PictureFusionPlanner.plan(PictureFusionPlanner.Input(look, PictureContent.FILM, false,
        PictureFusionPlanner.Source(f.w, f.h, f.sdr, f.safe), g.sw, g.sh, ask, PictureAdaptivePerformancePolicy.Load.NORMAL, false,
        PictureShaderParams.OFF, rebuild))
    val matches = chain.eyeStage && request.dual
    val eyes = request.applied(matches)
    // PlayerVideoSurface.kt:122 and PictureController.eyeStagePending: wanted, colour-safe, never installed.
    val pendingForever = request.native && !chain.eyeStage && f.safe
    val black = when { eyes.maskSingleEye -> "mask: no eye stage"; pendingForever -> "mask: waiting for a stage that is never installed"; else -> null }
    val outAspect = frozen ?: (g.sw.toFloat() / g.sh / 2f)
    val live = g.sw.toFloat() / g.sh / 2f
    val map: (Float, Float) -> Pair<Float, Float>? = fun(px: Float, py: Float): Pair<Float, Float>? {
        if (black != null) return null
        if (!request.dual) { // one frame, shape kept (RESIZE_MODE_FIT)
            val a = f.w.toFloat() / f.h; val s = g.sw.toFloat() / g.sh
            val w = if (a >= s) g.sw.toFloat() else g.sh * a; val h = if (a >= s) g.sw / a else g.sh.toFloat()
            val u = (px - (g.sw - w) / 2) / w; val v = (py - (g.sh - h) / 2) / h
            return if (u in 0f..1f && v in 0f..1f) u to v else null
        }
        if (!chain.eyeStage) return px / g.sw to py / g.sh // decoder stretched over the surface (RESIZE_MODE_FILL)
        val (fw, fh) = if (ask == PictureEyeRequest.SIDE_BY_SIDE) PackedEyeGeometry.nativeSbsOutputSize(f.h, outAspect)
            else PackedEyeGeometry.packedOutputSize(if (ask == PictureEyeRequest.TOP_BOTTOM) maxOf(f.h / 2, (f.w / outAspect.coerceIn(1f, 3f)).toInt()) else f.h, outAspect.coerceIn(1f, 3f))
        // Media3 fits the last pass onto the surface, shape kept.
        val fa = fw.toFloat() / fh; val s = g.sw.toFloat() / g.sh
        val w = if (fa >= s) g.sw.toFloat() else g.sh * fa; val h = if (fa >= s) g.sw / fa else g.sh.toFloat()
        val x = (px - (g.sw - w) / 2) / w; val y = (py - (g.sh - h) / 2) / h
        if (x !in 0f..1f || y !in 0f..1f) return null
        // The shader: uv -> eye -> per-eye fit -> source eye. REBUILD_COLUMNS doubles columns and keeps uv.
        val eye = if (x < .5f) 0 else 1; val ex = x * 2 - eye
        val ratio = aspect / live
        val u = (ex - .5f) / minOf(1f, ratio) + .5f; val v = (y - .5f) / minOf(1f, 1f / ratio) + .5f
        if (u !in 0f..1f || v !in 0f..1f) return null
        return when (ask) { PictureEyeRequest.SIDE_BY_SIDE -> (u / 2 + eye / 2f) to v
            PictureEyeRequest.TOP_BOTTOM -> u to (v / 2 + eye / 2f); else -> u to v }
    }
    return Out(decision, media.evidence(packing).kind, chain.passes, eyes, black, rebuild?.let { if (it.runs) "runs" else it.reason } ?: "off", aspect, map)
}

/** What lies inside a rectangle of the surface: connected copies of film views, measured on a grid. */
internal fun look(f: Film, o: Out, x0: Int, x1: Int, h: Int): List<Seen> {
    data class P(val view: Int, val u: Float, val v: Float)
    fun at(x: Float, y: Float): P? = o.map(x, y)?.let { (u, v) -> when (f.pack) {
        Pack.MONO -> P(0, u, v); Pack.SBS -> if (u < .5f) P(0, u * 2, v) else P(1, u * 2 - 1, v)
        Pack.TB -> if (v < .5f) P(0, u, v * 2) else P(1, u, v * 2 - 1) } }
    val n = 240; val cols = (0 until n).map { x0 + (it + .5f) * (x1 - x0) / n }; val rows = (0 until n).map { (it + .5f) * h / n }
    val out = mutableListOf<Seen>()
    // Scan both axes: a new copy starts when the view changes or its coordinate jumps back.
    val cells = Array(n) { i -> Array(n) { j -> at(cols[i], rows[j]) } }
    val done = Array(n) { BooleanArray(n) }
    for (i in 0 until n) for (j in 0 until n) { val s = cells[i][j] ?: continue; if (done[i][j]) continue
        val q = ArrayDeque(listOf(i to j)); done[i][j] = true; var a = n; var b = -1; var c = n; var d = -1
        while (q.isNotEmpty()) { val (x, y) = q.removeFirst(); val p = cells[x][y]!!; a = minOf(a, x); b = maxOf(b, x); c = minOf(c, y); d = maxOf(d, y)
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val xx = x + dx; val yy = y + dy
                if (xx !in 0 until n || yy !in 0 until n || done[xx][yy]) continue
                val k = cells[xx][yy] ?: continue
                if (k.view != p.view || (dx != 0 && (k.u - p.u) * dx <= 0) || (dy != 0 && (k.v - p.v) * dy <= 0)) continue
                done[xx][yy] = true; q.add(xx to yy) } }
        if (b - a < 4 || d - c < 4) continue
        val p = cells[a][c]!!; val r = cells[b][d]!!
        val du = (r.u - p.u) / (cols[b] - cols[a]); val dv = (r.v - p.v) / (rows[d] - rows[c])
        val shape = (1 / du) / (1 / dv)
        out += Seen(s.view, minOf(1f, (r.u - p.u + 1f / n) * (r.v - p.v + 1f / n)), shape / f.view) }
    return out
}

internal fun verdict(f: Film, o: Out, g: Glasses): String {
    if (o.black != null) return "BLACK"
    val eyes = if (g.hw3d) listOf(look(f, o, 0, g.sw / 2, g.sh), look(f, o, g.sw / 2, g.sw, g.sh)) else look(f, o, 0, g.sw, g.sh).let { listOf(it, it) }
    val n = eyes.map { it.size }; val stereo = f.pack != Pack.MONO
    val shape = eyes.flatten().map { it.shape }
    val bent = shape.any { abs(it - 1f) > .05f }; val cut = eyes.flatten().any { it.part < .93f }
    val s = shape.firstOrNull()?.let { "%.2f".format(it) }
    return when {
        cut && g.hw3d -> "CUT (each eye gets part of the frame)"
        g.hw3d && stereo && n.all { it == 2 } -> "FOUR VIEWS (two in each eye)"
        !g.hw3d && n[0] == 4 -> "FOUR VIEWS (flat screen, packed twice)"
        !g.hw3d && stereo && n[0] == 2 -> "pair shown flat"
        !g.hw3d && !stereo && n[0] == 2 -> "DOUBLED (2D film twice on a flat screen)"
        g.hw3d && stereo && n.all { it == 1 } && eyes[0][0].view == 0 && eyes[1][0].view == 1 -> if (bent) "WRONG SHAPE x$s" else "3D correct"
        !stereo && n.all { it == 1 } -> if (bent) "WRONG SHAPE x$s" else "2D correct"
        else -> "OTHER $eyes"
    }
}

fun main(a: Array<String>) {
    val out = File(a[0]); val rows = mutableListOf(listOf("film", "confirmed", "global", "glasses", "rebuild", "look", "capture", "evidence", "effective", "passes", "eyeAspect", "rebuildState", "verdict", "captureImage", "captureViews").joinToString("\t"))
    val seen = linkedMapOf<List<String>, MutableSet<String>>(); var n = 0; var lookChanges = 0; var rebuildChanges = 0
    for (f in films) for (p in PackingChoice.entries) for (c in listOf(StereoModeChoice.AUTO, StereoModeChoice.OFF)) for (g in Glasses.entries) {
        var base: String? = null
        for (r in listOf(false, true)) for (l in listOf(false, true)) {
            val o = run(f, p, c, g, r, l); val v = verdict(f, o, g)
            if (base == null) base = v else if (v != base) { if (r) rebuildChanges++ else lookChanges++ }
            val active = g.forced || (g.auto && looksLikeDualEyeDisplay(g.sw, g.sh))
            for (m in Cap.entries) { n++
                val half = active && (m == Cap.FULL_LEFT || m == Cap.FULL_RIGHT)
                val x0 = if (half && m == Cap.FULL_RIGHT) g.sw / 2 else 0; val x1 = if (half && m == Cap.FULL_LEFT) g.sw / 2 else g.sw
                val s = minOf(1.0, 1280.0 / (x1 - x0), 720.0 / g.sh)
                val image = if (m == Cap.CLEAN && active && !o.eyes.packed) "refused" else "${((x1 - x0) * s).toInt() / 4 * 4}x${(g.sh * s).toInt() / 2 * 2}"
                val views = if (o.black != null) "0 (film area black or stretched under the mask)" else look(f, o, x0, x1, g.sh).size.toString()
                rows += listOf(f.id, p.label, c.label, g.name, r, l, m, o.kind, o.decision.mode, o.passes.joinToString("+"), "%.3f".format(o.aspect), o.rebuild, v, image, views).joinToString("\t") }
            seen.getOrPut(listOf(f.id, g.name, v)) { linkedSetOf() } += "${p.label}${if (c == StereoModeChoice.OFF) "/3D Off" else ""}"
        }
    }
    out.writeText(rows.joinToString("\n"))
    println("rows=$n rebuildChangedGeometry=$rebuildChanges lookChangedGeometry=$lookChanges")
    println(rows.drop(1).groupingBy { it.split("\t")[12].replace(Regex("x[0-9.]+$"), "") }.eachCount().entries.sortedByDescending { it.value }.joinToString("\n") { "${it.value}\t${it.key}" })
    for ((k, v) in seen) println(k.joinToString(" | ") + " | " + v.joinToString(", "))
    println("--- Glasses in 3D, nothing confirmed, b17 rule against b18 rule")
    for (f in films) { val v = listOf(true, false).map { verdict(f, run(f, PackingChoice.AUTO, StereoModeChoice.AUTO, Glasses.HW3D, false, true, b17 = it), Glasses.HW3D) }
        println("${f.id} | b17 ${v[0]} | b18 ${v[1]}${if (v[0] != v[1]) " | CHANGED" else ""}") }
    println("--- B-09: output shape frozen from a 1920x1080 window, now 3840x1080")
    for (id in listOf("2D", "HSBS 1920x800, HSBS in name", "HSBS 16:9, HSBS in name")) { val f = films.first { it.id == id }
        val p = if (f.pack == Pack.SBS) PackingChoice.HALF_SBS else PackingChoice.AUTO
        val o = run(f, p, StereoModeChoice.AUTO, Glasses.HW3D, false, true, frozen = 1920f / 1080 / 2)
        println("$id | ${verdict(f, o, Glasses.HW3D)} | left ${look(f, o, 0, 1920, 1080)} right ${look(f, o, 1920, 3840, 1080)}") }
}
