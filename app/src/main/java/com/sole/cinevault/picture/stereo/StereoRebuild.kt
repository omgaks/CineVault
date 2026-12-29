package com.sole.cinevault.picture.stereo

import com.sole.cinevault.glasses.stereo.PackingChoice

/** Best first. BALANCED follows edges; LITE is one fixed six-column filter in a single pass. */
enum class StereoTier(val label: String) { BALANCED("Balanced"), LITE("Lite") }

/**
 * One tier's speed on this GPU, in milliseconds per frame at 1920 x 1080 packed, on a test picture. Measured only
 * while no film plays, after a warm-up, over [samples] groups of frames. [slowMs] is the time that nine groups
 * in ten stay under, and the one that decides. [setupMs] (building the shaders) and [firstMs] (the first frame) happen
 * once and are kept apart. [submitMs] is what the processor spends handing the work over. [gpuMs] is the GPU's own
 * clock, null where the driver has none or gives an impossible answer.
 */
data class StereoTiming(
    val tier: StereoTier, val typicalMs: Float, val slowMs: Float, val firstMs: Float, val setupMs: Float,
    val submitMs: Float, val gpuMs: Float?, val samples: Int,
) {
    /** A spread this wide says that something else was using the GPU: no answer, neither good nor bad. */
    val reliable get() = samples >= MIN_SAMPLES && typicalMs > 0f && slowMs.isFinite() && slowMs <= typicalMs * MAX_SPREAD

    companion object { const val MIN_SAMPLES = 8; const val MAX_SPREAD = 1.6f }
}

/** What the device check found: does it draw the right picture, and how fast is each tier it may use. */
data class StereoGpu(val works: Boolean, val fault: Fault?, val timings: List<StereoTiming> = emptyList()) {
    enum class Fault { TOO_SMALL, IMPRECISE, WRONG_PICTURE, UNSTEADY, FAILED }

    fun timing(tier: StereoTier) = timings.firstOrNull { it.tier == tier && it.reliable }

    fun write() = "$works;${fault?.name ?: ""};" + timings.joinToString("|") {
        listOf(it.tier.name, it.typicalMs, it.slowMs, it.firstMs, it.setupMs, it.submitMs, it.gpuMs ?: "", it.samples).joinToString(",") }

    companion object {
        fun read(text: String?): StereoGpu? {
            val (works, fault, rest) = text?.split(";")?.takeIf { it.size == 3 } ?: return null
            if (works == "false") return StereoGpu(false, Fault.entries.firstOrNull { it.name == fault } ?: Fault.FAILED)
            if (works != "true") return null
            val timings = rest.split("|").map { line ->
                val f = line.split(",").takeIf { it.size == 8 } ?: return null
                fun ms(i: Int) = f[i].toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f }
                StereoTiming(StereoTier.entries.firstOrNull { it.name == f[0] } ?: return null, ms(1) ?: return null, ms(2) ?: return null,
                    ms(3) ?: return null, ms(4) ?: return null, ms(5) ?: return null, ms(6), f[7].toIntOrNull() ?: return null)
            }
            // A "works" without one reliable time isn't an answer the check can give.
            return StereoGpu(true, null, timings).takeIf { g -> g.timings.any { it.reliable } }
        }
    }
}

/**
 * The film as the decoder reports it, never its name. [confirmed] is the layout the owner saved for this very
 * file. [local] is false unless the player, the picture and the saved layout agree on one unprotected local file.
 */
internal data class StereoRebuildSource(
    val width: Int, val height: Int, val pixelRatio: Float = 1f, val frameRate: Float = 0f, val rotation: Int = 0,
    val verifiedSdr: Boolean = false, val protectedFilm: Boolean = false,
    val confirmed: PackingChoice? = null, val local: Boolean = true,
)

data class StereoRebuildPlan(val runs: Boolean, val reason: String, val tier: StereoTier? = null)

/** What is known about the layout. Only the first lets the rebuild run. */
enum class StereoLayoutProof(val label: String) {
    CONFIRMED_HALF("Half side by side, confirmed by you for this file"),
    FULL("Full side by side"),
    OTHER("2D or top and bottom, chosen by you"),
    MISMATCH("Half side by side chosen, but the picture's shape doesn't fit"),
    PENDING("Not confirmed"),
    NOT_LOCAL("Not a film stored on this device"),
    /** No film format yet, for example while the player sets itself up again. It says nothing about your choice. */
    WAITING("Waiting for the film"),
}

/** Pure rules: whether the columns are rebuilt for this film, and the plain reason either way. */
internal object StereoRebuildPolicy {
    /** Twice this must fit the largest texture the GPU offers; the device check asks for it. */
    const val MAX_PACKED_WIDTH = 2048
    const val CHECKING = "testing this device's graphics"
    const val PAUSE = "pause the film for a few seconds, so this device's speed can be tested"
    const val NO_FORMAT = "waiting for the film's format"
    const val HOT = "the device is hot"
    const val CONFIRM = "confirm this film as Half SBS in Cinema Void › 3D Cinema first"
    /** The pass may take this share of a frame. The rest is for the decoder, the picture pass and the screen. */
    private const val MAX_SHARE = 0.3f
    /** For a file that doesn't state its frame rate. */
    const val UNKNOWN_RATE = 30f
    /** Shapes one eye of a film can have. */
    private val EYE_SHAPES = 1.3f..2.8f

    fun plan(
        requested: Boolean, sideBySide: Boolean, source: StereoRebuildSource?, gpu: StereoGpu?,
        underPressure: Boolean, stopped: String?, hot: Boolean = false,
        /** The best tier still allowed for this film, and whether the device test is running now. */
        ceiling: StereoTier = StereoTier.BALANCED, checking: Boolean = false,
    ): StereoRebuildPlan {
        fun no(reason: String) = StereoRebuildPlan(false, reason)
        if (!requested) return no("off")
        if (!sideBySide) return no("only for side-by-side 3D films on 3D glasses")
        if (source == null || source.width < 4 || source.height <= 0) return no(NO_FORMAT)
        if (source.protectedFilm) return no("protected films are left alone")
        if (!source.verifiedSdr) return no("the film isn't proven SDR")
        if (source.rotation % 360 != 0) return no("the film is stored rotated")
        when (layout(source)) {
            StereoLayoutProof.FULL -> return no("Full side by side has every column already")
            StereoLayoutProof.OTHER -> return no("you marked this film as 2D or top and bottom")
            StereoLayoutProof.MISMATCH -> return no("the Half SBS layout chosen for this film doesn't fit its shape")
            StereoLayoutProof.PENDING -> return no(CONFIRM)
            StereoLayoutProof.WAITING -> return no(NO_FORMAT)
            StereoLayoutProof.NOT_LOCAL -> return no("only for unprotected films stored on this device")
            StereoLayoutProof.CONFIRMED_HALF -> Unit
        }
        if (source.width % 2 != 0 || source.width > MAX_PACKED_WIDTH || source.height > MAX_PACKED_WIDTH) return no("this film's size isn't supported")
        if (gpu == null) return no(if (checking) CHECKING else PAUSE)
        if (!gpu.works) return no(when (gpu.fault) {
            StereoGpu.Fault.TOO_SMALL -> "this device's graphics can't draw a picture that wide"
            StereoGpu.Fault.IMPRECISE -> "this device's graphics aren't precise enough"
            StereoGpu.Fault.WRONG_PICTURE -> "this device drew the test picture wrong"
            StereoGpu.Fault.UNSTEADY -> "this device's speed couldn't be measured reliably: switch it off and on to try again"
            else -> "the test on this device's graphics failed"
        })
        val tier = StereoTier.entries.firstOrNull { it >= ceiling && (cost(source, gpu, it) ?: Float.MAX_VALUE) <= limit(source) }
            ?: return no("too slow on this device for this film")
        if (stopped != null) return no("stopped for this film: $stopped")
        if (hot) return no(HOT)
        if (underPressure) return no("the device is under heavy load")
        return StereoRebuildPlan(true, "${tier.label}: each eye rebuilt from ${source.width / 2} to ${source.width} columns", tier)
    }

    /** Expected milliseconds per frame, scaled from the check's size to this film's. */
    fun cost(source: StereoRebuildSource, gpu: StereoGpu, tier: StereoTier): Float? =
        gpu.timing(tier)?.slowMs?.let { it * (source.width.toFloat() * source.height) / (1920f * 1080f) }

    /** The most this pass may cost per frame of this film. */
    fun limit(source: StereoRebuildSource): Float = MAX_SHARE * 1000f / rate(source)

    /** Unknown counts as 30: a wrong guess then costs quality, not smooth playback. */
    private fun rate(s: StereoRebuildSource) = s.frameRate.takeIf { it.isFinite() && it in 1f..240f } ?: UNKNOWN_RATE

    /**
     * A file name, a folder, a mark inside the file or the picture's shape is a hint, and a hint never starts the
     * rebuild. Only your saved Half SBS choice for this very file does. The shape can overrule that choice, never
     * replace it.
     */
    fun layout(s: StereoRebuildSource): StereoLayoutProof {
        if (!s.local) return StereoLayoutProof.NOT_LOCAL
        if (s.width <= 0 || s.height <= 0) return StereoLayoutProof.WAITING
        val packed = s.width.toFloat() / s.height * (s.pixelRatio.takeIf { it.isFinite() && it > 0f } ?: 1f)
        return when (s.confirmed) {
            PackingChoice.HALF_SBS -> if (packed in EYE_SHAPES) StereoLayoutProof.CONFIRMED_HALF else StereoLayoutProof.MISMATCH
            PackingChoice.FULL_SBS -> StereoLayoutProof.FULL
            PackingChoice.MONO, PackingChoice.HALF_TB, PackingChoice.FULL_TB -> StereoLayoutProof.OTHER
            null, PackingChoice.AUTO -> StereoLayoutProof.PENDING
        }
    }
}

/**
 * Keeps playback smooth: two bad windows in a row, away from start-up, first ease the rebuild to a lighter tier and
 * then, if that isn't enough, end it for this film. It never climbs back during the film. A tier that was too much
 * once would be too much again, and every try would cost dropped frames; the next film starts at the top.
 */
internal class StereoRebuildGuard(private val settleMs: Long = 6_000L) {
    var stopped: String? = null
        private set
    /** The best tier still allowed for this film. */
    var ceiling = StereoTier.BALANCED
        private set
    private var bad = 0

    fun newFilm() { stopped = null; ceiling = StereoTier.BALANCED; bad = 0 }
    fun installed() { bad = 0 }
    fun stop(reason: String) { if (stopped == null) stopped = reason }

    /**
     * True when [now] is too much. The player reports drops in windows of any length, so the share of frames lost
     * decides, never the bare count.
     */
    fun dropped(frames: Int, elapsedMs: Long, fps: Float, sinceChangeMs: Long): Boolean {
        if (stopped != null || sinceChangeMs < settleMs) return false
        val shown = (fps.takeIf { it.isFinite() && it > 0f } ?: 24f) * elapsedMs.coerceAtLeast(1L) / 1000f
        bad = if (frames >= 8 && frames / shown > MAX_LOST) bad + 1 else 0
        if (bad < 2) return false
        bad = 0
        return true
    }

    /** The lighter tier to go on with, or null when the rebuild has to end for this film because of [reason]. */
    fun ease(now: StereoTier, reason: String, allowed: (StereoTier) -> Boolean): StereoTier? {
        val lighter = StereoTier.entries.firstOrNull { it > now && allowed(it) }
        if (stopped != null || lighter == null) { stop(reason); return null }
        ceiling = lighter
        bad = 0
        return lighter
    }

    private companion object { const val MAX_LOST = 0.08f }
}

/** The device check's answer. TOO_SLOW is judged per film and shows in the reason and the benchmark instead. */
enum class StereoDeviceCheck { NOT_CHECKED, CHECKING, PASSED, TOO_SMALL, IMPRECISE, WRONG_PICTURE, UNSTEADY, FAILED }

/**
 * An isolated test: the rebuild alone, on a test picture, while no film plays. It decides whether a film may try it.
 * It is not how playback performs.
 */
data class StereoBenchmark(
    /** The deciding (slow) milliseconds per frame at 1920 x 1080 packed, for the tier in use or the one that would be. */
    val isolatedGpuMs: Float,
    /** The same, scaled to this film's size, and the most this film allows. Null while no film format is known. */
    val scaledToFilmMs: Float?, val filmLimitMs: Float?,
    val timings: List<StereoTiming> = emptyList(),
)

/** What really happened while the film played, since the chain was last set up. */
data class StereoPlayback(
    /** Frames the rebuild pass really drew. */
    val framesRebuilt: Long, val lastFrameTimeUs: Long?,
    /** Dropped frames as the player reports them, in batches and from any cause, not only this pass. */
    val droppedFrames: Long,
    /** The rebuild pass alone by the driver's clock, only while the Test Lab measures: see LiveGpuTiming. */
    val gpuMsDuringPlayback: Float? = null,
)

/**
 * For the Test Lab and shared snapshots, contract version [CONTRACT]: requested and effective are separate,
 * every number is measured or null, and nothing here can name a film. [generation] rises with every change of
 * the chain. [stopped] is set once the rebuild was ended for this film; [reason] always says why it runs or not.
 */
data class StereoRebuildState(
    val requested: Boolean, val effective: Boolean, val reason: String, val stopped: String?,
    val layout: StereoLayoutProof, val deviceCheck: StereoDeviceCheck,
    /** Android's own word for the heat now, or null where Android can't tell (before Android 10). */
    val thermal: String?,
    val generation: Int, val benchmark: StereoBenchmark?, val playback: StereoPlayback,
    /** The tier really drawing now, or null. [ceiling] is the best one still allowed for this film. */
    val tier: StereoTier?, val ceiling: StereoTier,
    /** Packed film pixels: left, top, right, bottom of each eye. Empty while no film format is known. */
    val eyes: List<List<Int>>, val outputWidth: Int?, val outputHeight: Int?,
    val temporary: Boolean = false, val requestedTier: StereoTier? = null, val benchmarkTier: StereoTier? = null,
    /** Frames a second as the file states them, or null. The limit then counts 30, the stricter guess. */
    val frameRate: Float? = null,
) {
    // Short names the Test Lab reads.
    val frames get() = playback.framesRebuilt
    val gpuFrameMs get() = benchmark?.isolatedGpuMs

    /**
     * One Test Lab step in the Lab's own words, compared with a state read a moment [before] while the film
     * played. Passing means that this pass really drew frames, not that they looked right on the glasses.
     */
    fun labResult(before: StereoRebuildState): String = when {
        !requested -> "SKIP · off"
        before.generation != generation -> "SKIP · interrupted"
        !effective -> "BLOCKED · $reason"
        playback.framesRebuilt > before.playback.framesRebuilt -> "PASS · +${playback.framesRebuilt - before.playback.framesRebuilt} frames rebuilt" + (tier?.let { " · ${it.label}" } ?: "")
        else -> "FAIL · no new frames"
    }

    /** Fixed keys and fixed words, ready for a report file. A value that wasn't measured says so. */
    fun report(): Map<String, String> {
        fun ms(v: Float?) = v?.let { "%.1f".format(java.util.Locale.US, it) } ?: NOT_MEASURED
        return linkedMapOf(
            "contract" to "$CONTRACT",
            "requested" to "$requested", "effective" to "$effective", "reason" to reason, "stopped" to (stopped ?: "no"),
            "layout" to layout.name, "deviceCheck" to deviceCheck.name, "thermal" to (thermal ?: NOT_MEASURED),
            "temporary" to "$temporary", "requestedTier" to (requestedTier?.name ?: if (requested) "adaptive" else "off"),
            "benchmarkTier" to (benchmarkTier?.name ?: "none"),
            "generation" to "$generation", "tier" to (tier?.name ?: "none"), "ceiling" to ceiling.name,
            "isolatedBenchmark.gpuMs" to ms(benchmark?.isolatedGpuMs),
            "isolatedBenchmark.scaledToFilmMs" to ms(benchmark?.scaledToFilmMs),
            "isolatedBenchmark.filmLimitMs" to ms(benchmark?.filmLimitMs),
            "film.frameRate" to (frameRate?.let { "%.3f".format(java.util.Locale.US, it) } ?: "not stated, counted as ${StereoRebuildPolicy.UNKNOWN_RATE.toInt()}"),
            *StereoTier.entries.flatMap { t ->
                val m = benchmark?.timings?.firstOrNull { it.tier == t }
                val k = "isolatedBenchmark.${t.name.lowercase()}"
                listOf("$k.typicalMs" to ms(m?.typicalMs), "$k.slowMs" to ms(m?.slowMs), "$k.firstFrameMs" to ms(m?.firstMs), "$k.setupMs" to ms(m?.setupMs),
                    "$k.submitMs" to ms(m?.submitMs), "$k.gpuClockMs" to ms(m?.gpuMs), "$k.samples" to (m?.samples?.toString() ?: NOT_MEASURED),
                    "$k.reliable" to (m?.reliable?.toString() ?: NOT_MEASURED))
            }.toTypedArray(),
            "isolatedBenchmark.conditions" to "1920x1080 packed to 3840x1080, test picture, film paused",
            "playback.framesRebuilt" to "${playback.framesRebuilt}",
            "playback.droppedFramesAnyCause" to "${playback.droppedFrames}",
            "playback.gpuMs" to ms(playback.gpuMsDuringPlayback),
        )
    }

    companion object {
        const val CONTRACT = 4
        const val NOT_MEASURED = "not measured"

        fun thermalName(status: Int): String = when (status) {
            0 -> "NONE"; 1 -> "LIGHT"; 2 -> "MODERATE"; 3 -> "SEVERE"; 4 -> "CRITICAL"; 5 -> "EMERGENCY"; 6 -> "SHUTDOWN"
            else -> "UNKNOWN"
        }
    }
}

/** Shape is not consent to reconstruct. Require the controller, title binding and local item to agree. */
internal fun confirmedRebuildSource(
    bound: String, scheme: String?, playing: String?, drm: Boolean, confirmedHalf: Boolean,
): Boolean = confirmedHalf && !drm && bound.startsWith("/") && !bound.startsWith("//") &&
    (scheme == null || scheme == "file") && playing == bound
