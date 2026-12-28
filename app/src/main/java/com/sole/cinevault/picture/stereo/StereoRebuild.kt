package com.sole.cinevault.picture.stereo

import com.sole.cinevault.glasses.stereo.PackingChoice

/** What the device check found. [frameMs] is the pass alone at 1920 x 1080 packed, on this GPU. */
data class StereoGpu(val works: Boolean, val frameMs: Float?, val fault: Fault?) {
    enum class Fault { TOO_SMALL, IMPRECISE, WRONG_PICTURE, FAILED }

    fun write() = "$works;${frameMs ?: ""};${fault?.name ?: ""}"

    companion object {
        fun read(text: String?): StereoGpu? = text?.split(";")?.takeIf { it.size == 3 }?.let { (works, ms, fault) ->
            val time = ms.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
            // A "works" without a time isn't an answer the check can give.
            if (works == "true" && time != null) StereoGpu(true, time, null)
            else if (works == "false") StereoGpu(false, null, Fault.entries.firstOrNull { it.name == fault } ?: Fault.FAILED) else null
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

data class StereoRebuildPlan(val runs: Boolean, val reason: String)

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
    const val CHECKING = "checking this device's graphics"
    const val NO_FORMAT = "waiting for the film's format"
    const val HOT = "the device is hot"
    const val CONFIRM = "confirm this film as Half SBS in Cinema Void › 3D Cinema first"
    /** The pass may take this share of a frame. The rest is for the decoder, the picture pass and the screen. */
    private const val MAX_SHARE = 0.3f
    /** Shapes one eye of a film can have. */
    private val EYE_SHAPES = 1.3f..2.8f

    fun plan(
        requested: Boolean, sideBySide: Boolean, source: StereoRebuildSource?, gpu: StereoGpu?,
        underPressure: Boolean, stopped: String?, hot: Boolean = false,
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
        if (gpu == null) return no(CHECKING)
        if (!gpu.works) return no(when (gpu.fault) {
            StereoGpu.Fault.TOO_SMALL -> "this device's graphics can't draw a picture that wide"
            StereoGpu.Fault.IMPRECISE -> "this device's graphics aren't precise enough"
            StereoGpu.Fault.WRONG_PICTURE -> "this device drew the test picture wrong"
            else -> "the test on this device's graphics failed"
        })
        val cost = cost(source, gpu)
        if (cost == null || cost > limit(source)) return no("too slow on this device for this film")
        if (stopped != null) return no("stopped for this film: $stopped")
        if (hot) return no(HOT)
        if (underPressure) return no("the device is under heavy load")
        return StereoRebuildPlan(true, "each eye rebuilt from ${source.width / 2} to ${source.width} columns")
    }

    /** Expected milliseconds per frame, scaled from the check's size to this film's. */
    fun cost(source: StereoRebuildSource, gpu: StereoGpu): Float? =
        gpu.frameMs?.let { it * (source.width.toFloat() * source.height) / (1920f * 1080f) }

    /** The most this pass may cost per frame of this film. */
    fun limit(source: StereoRebuildSource): Float = MAX_SHARE * 1000f / rate(source)

    /** Unknown counts as 30: a wrong guess then costs quality, not smooth playback. */
    private fun rate(s: StereoRebuildSource) = s.frameRate.takeIf { it.isFinite() && it in 1f..240f } ?: 30f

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

/** Two bad windows in a row, away from start-up, end the rebuild for this film. */
internal class StereoRebuildGuard(private val settleMs: Long = 6_000L) {
    var stopped: String? = null
        private set
    private var bad = 0

    fun newFilm() { stopped = null; bad = 0 }
    fun installed() { bad = 0 }
    fun stop(reason: String) { if (stopped == null) stopped = reason }

    /**
     * Returns true when the rebuild must stop now. The player reports drops in windows of any length, so the
     * share of frames lost decides, never the bare count.
     */
    fun dropped(frames: Int, elapsedMs: Long, fps: Float, sinceInstallMs: Long): Boolean {
        if (stopped != null || sinceInstallMs < settleMs) return false
        val shown = (fps.takeIf { it.isFinite() && it > 0f } ?: 24f) * elapsedMs.coerceAtLeast(1L) / 1000f
        bad = if (frames >= 8 && frames / shown > MAX_LOST) bad + 1 else 0
        if (bad < 2) return false
        stop("too many dropped frames")
        return true
    }

    private companion object { const val MAX_LOST = 0.08f }
}

/** The device check's answer. TOO_SLOW is judged per film and shows in the reason and the benchmark instead. */
enum class StereoDeviceCheck { NOT_CHECKED, CHECKING, PASSED, TOO_SMALL, IMPRECISE, WRONG_PICTURE, FAILED }

/**
 * An isolated test: the rebuild pass alone, on an invented picture. It decides whether a film may try the pass.
 * It is not how playback performs. A film playing at the same time shares the GPU and makes it read slower.
 */
data class StereoBenchmark(
    /** Milliseconds per frame at 1920 x 1080 packed. */
    val isolatedGpuMs: Float,
    /** The same, scaled to this film's size, and the most this film allows. Null while no film format is known. */
    val scaledToFilmMs: Float?, val filmLimitMs: Float?,
)

/** What really happened while the film played, since the chain was last set up. */
data class StereoPlayback(
    /** Frames the rebuild pass really drew. */
    val framesRebuilt: Long, val lastFrameTimeUs: Long?,
    /** Dropped frames as the player reports them, in batches and from any cause, not only this pass. */
    val droppedFrames: Long,
) {
    /** Media3 reports no GPU time for a frame during playback, so there is none to give. */
    val gpuMsDuringPlayback: Float? get() = null
}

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
    /** Packed film pixels: left, top, right, bottom of each eye. Empty while no film format is known. */
    val eyes: List<List<Int>>, val outputWidth: Int?, val outputHeight: Int?,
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
        playback.framesRebuilt > before.playback.framesRebuilt -> "PASS · +${playback.framesRebuilt - before.playback.framesRebuilt} frames rebuilt"
        else -> "FAIL · no new frames"
    }

    /** Fixed keys and fixed words, ready for a report file. A value that wasn't measured says so. */
    fun report(): Map<String, String> {
        fun ms(v: Float?) = v?.let { "%.1f".format(java.util.Locale.US, it) } ?: NOT_MEASURED
        return linkedMapOf(
            "contract" to "$CONTRACT",
            "requested" to "$requested", "effective" to "$effective", "reason" to reason, "stopped" to (stopped ?: "no"),
            "layout" to layout.name, "deviceCheck" to deviceCheck.name, "thermal" to (thermal ?: NOT_MEASURED),
            "generation" to "$generation",
            "isolatedBenchmark.gpuMs" to ms(benchmark?.isolatedGpuMs),
            "isolatedBenchmark.scaledToFilmMs" to ms(benchmark?.scaledToFilmMs),
            "isolatedBenchmark.filmLimitMs" to ms(benchmark?.filmLimitMs),
            "playback.framesRebuilt" to "${playback.framesRebuilt}",
            "playback.droppedFramesAnyCause" to "${playback.droppedFrames}",
            "playback.gpuMs" to ms(playback.gpuMsDuringPlayback),
        )
    }

    companion object {
        const val CONTRACT = 2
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
