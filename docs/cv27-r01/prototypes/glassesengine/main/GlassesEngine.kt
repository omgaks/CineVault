package com.sole.cinevault.glasses.engine

enum class Phase { DISCONNECTED, IDENTIFYING, PLAIN_SCREEN, READY, SWITCHING, GUIDED }

/** A label for the trace. It never decides a mode. */
enum class Link { NONE, FIRST, MODE_CHANGE, QUICK_SAME_PRODUCT, QUICK_UNPROVEN, NEW_DISPLAY }

sealed interface GlassesEvent { val atMs: Long }
/** Full list. Used at app start, and whenever callbacks may have been missed. */
data class Snapshot(val displays: List<DisplayFacts>, override val atMs: Long) : GlassesEvent
data class Added(val display: DisplayFacts, override val atMs: Long) : GlassesEvent
data class Removed(val id: Int, override val atMs: Long) : GlassesEvent
data class Changed(val display: DisplayFacts, override val atMs: Long) : GlassesEvent
data class UserSaysKind(val kind: DisplayKind, override val atMs: Long) : GlassesEvent
/** "I see 3D", "I see 2D", or null to follow the screen again. */
data class UserSaysMode(val mode: EyeMode?, override val atMs: Long) : GlassesEvent
data class UserAsksFor(val target: EyeMode, override val atMs: Long) : GlassesEvent
data class AdapterReplied(val request: ModeRequest, val outcome: Outcome, override val atMs: Long) : GlassesEvent
data class AudioChanged(val kind: AudioKind, override val atMs: Long) : GlassesEvent
data class FilmClosed(override val atMs: Long) : GlassesEvent
data class Tick(override val atMs: Long) : GlassesEvent

data class Pending(val request: ModeRequest, val deadlineMs: Long)
data class Lost(val display: DisplayFacts, val kind: DisplayKind?, val was3d: Boolean, val atMs: Long)

data class GlassesState(
    val phase: Phase = Phase.DISCONNECTED,
    /** Goes up on every connection, even when Android reuses the display id. Not a reason to open a second window. */
    val attachment: Long = 0,
    val display: DisplayFacts? = null,
    val others: List<DisplayFacts> = emptyList(),
    val kind: DisplayKind? = null,
    val link: Link = Link.NONE,
    val observed: ModeClaim = ModeClaim(EyeMode.UNKNOWN, Evidence.NONE),
    val reported: ModeClaim? = null,
    val user: EyeMode? = null,
    val pending: Pending? = null,
    /** 3D was on before the gap. A reason to ask, never a reason to draw 3D. */
    val had3d: Boolean = false,
    val refused: Boolean = false,
    val ticket: Long = 0,
    val lost: Lost? = null,
    /** Safe to save: answers by model. No mode is ever saved. */
    val kinds: Map<String, DisplayKind> = emptyMap(),
    val audio: AudioKind = AudioKind.UNKNOWN,
) {
    /** The person wins, then the glasses, then the screen shape. A reply the shape contradicts is not used. */
    val mode: ModeClaim get() = user?.let { ModeClaim(it, Evidence.CONFIRMED_BY_USER) }
        ?: reported?.takeIf { fitsShape(it.mode) } ?: observed

    /** Full SBS needs the wide shape. No other mode may have it. */
    internal fun fitsShape(m: EyeMode) = (observed.mode == EyeMode.FULL_SBS) == (m == EyeMode.FULL_SBS)

    fun promptReturnTo3d(filmShown: Boolean, filmAllows3d: Boolean) =
        kind == DisplayKind.GLASSES && had3d && !mode.mode.is3d && filmShown && filmAllows3d
}

class GlassesEngine(
    adapters: List<GlassesAdapter> = emptyList(),
    private val knownGlasses: (String?) -> Boolean = { false },
    private val simulation: Boolean = false,
    private val timeoutMs: Long = 4_000,
    private val quickMs: Long = 8_000,
    savedKinds: Map<String, DisplayKind> = emptyMap(),
    private val clock: () -> Long = { 0L },
) {
    private val adapters = adapters.filter { simulation || !it.simulated }
    var state = GlassesState(kinds = savedKinds)
        private set

    fun adapter(): GlassesAdapter = state.display?.let(::adapterFor) ?: GenericDisplayAdapter
    private fun adapterFor(d: DisplayFacts) =
        adapters.firstOrNull { it.match(d) == Match.EXACT } ?: GenericDisplayAdapter

    fun canSwitch(): Boolean = state.let { s ->
        s.kind == DisplayKind.GLASSES && !s.refused && s.display?.let { mayCommand(adapterFor(it), it, simulation) } == true
    }

    /** Call from one thread only. */
    fun on(event: GlassesEvent) {
        val before = state.pending?.request
        state = reduce(expire(state, event.atMs), event)
        val request = state.pending?.request ?: return
        if (request == before) return
        try {
            adapter().request(request) { outcome -> on(AdapterReplied(request, outcome, clock())) }
        } catch (_: Exception) {
            on(AdapterReplied(request, Outcome.FAILED, event.atMs))
        }
    }

    private fun reduce(s: GlassesState, e: GlassesEvent): GlassesState = when (e) {
        is Snapshot -> snapshot(s, e)
        is Added -> when {
            s.display == null -> attach(s, e.display, e.atMs)
            // Removal and return arrived as one: the same id, but a new connection.
            s.display.id == e.display.id -> attach(detach(s, e.atMs), e.display, e.atMs)
            else -> s.copy(others = s.others.filter { it.id != e.display.id } + e.display)
        }
        is Removed -> if (s.display?.id == e.id) next(detach(s, e.atMs), e.atMs)
            else s.copy(others = s.others.filter { it.id != e.id })
        is Changed -> changed(s, e.display)
        is UserSaysKind -> if (s.display == null) s else settle(s.copy(
            kind = e.kind, pending = null,
            kinds = s.display.productKey?.let { s.kinds + (it to e.kind) } ?: s.kinds,
        ))
        // A manual choice also ends any request still waiting.
        is UserSaysMode -> if (s.kind != DisplayKind.GLASSES) s else settle(s.copy(user = e.mode, pending = null))
        is UserAsksFor -> ask(s, e)
        is AdapterReplied -> replied(s, e)
        is AudioChanged -> s.copy(audio = e.kind)
        is FilmClosed -> if (s.had3d) settle(s.copy(had3d = false)) else s
        is Tick -> s
    }

    private fun snapshot(s: GlassesState, e: Snapshot): GlassesState {
        val same = e.displays.firstOrNull { it.id == s.display?.id && it.productKey == s.display.productKey && it.name == s.display.name }
        if (same != null) return changed(s, same).copy(others = e.displays - same)
        val gone = if (s.display != null) detach(s, e.atMs) else s
        return next(gone.copy(others = e.displays), e.atMs)
    }

    private fun next(s: GlassesState, now: Long) =
        s.others.firstOrNull()?.let { attach(s.copy(others = s.others - it), it, now) } ?: s

    private fun attach(s: GlassesState, d: DisplayFacts, now: Long): GlassesState {
        val lost = s.lost
        val quick = lost != null && now - lost.atMs <= quickMs
        val sameProduct = quick && d.productKey != null && d.productKey == lost?.display?.productKey
        val sameName = quick && d.productKey == null && lost?.display?.productKey == null &&
            d.name != null && d.name == lost?.display?.name
        val likely = sameProduct || sameName
        val kind = d.productKey?.let(s.kinds::get)
            ?: DisplayKind.GLASSES.takeIf { knownGlasses(d.name) || adapterFor(d) !== GenericDisplayAdapter }
            ?: lost?.kind.takeIf { likely } // carries "what is it", never "which mode is it in"
        return settle(s.copy(
            attachment = s.attachment + 1, display = d, kind = kind,
            link = when {
                lost == null -> Link.FIRST
                sameProduct -> Link.QUICK_SAME_PRODUCT
                quick -> Link.QUICK_UNPROVEN
                else -> Link.NEW_DISPLAY
            },
            observed = observedMode(d.width, d.height), reported = null, user = null, pending = null,
            had3d = likely && lost?.was3d == true, refused = false, lost = null,
        ))
    }

    private fun detach(s: GlassesState, now: Long): GlassesState {
        val d = s.display ?: return s
        val was3d = s.mode.mode.is3d || s.pending?.request?.target?.is3d == true || s.had3d
        return GlassesState(attachment = s.attachment, others = s.others, ticket = s.ticket, kinds = s.kinds,
            lost = Lost(d, s.kind, was3d, now),
            // Sound through the glasses cannot be assumed after an unplug. Android will report the new route.
            audio = if (s.audio == AudioKind.GLASSES) AudioKind.UNKNOWN else s.audio)
    }

    private fun changed(s: GlassesState, d: DisplayFacts): GlassesState {
        if (s.display?.id != d.id) return s.copy(others = s.others.map { if (it.id == d.id) d else it })
        if (d.width <= 0 || d.height <= 0) return s // window being rebuilt: keep the last good reading
        if (d.width == s.display.width && d.height == s.display.height) return s.copy(display = d)
        // A new shape is newer than anything said about the old one.
        val now = observedMode(d.width, d.height)
        // Leaving the wide shape after asking for 2D ends the request. It still does not prove 2D.
        val left3d = s.pending?.request?.target == EyeMode.TWO_D && now.mode == EyeMode.ORDINARY_FRAME
        return settle(s.copy(display = d, link = Link.MODE_CHANGE, observed = now, user = null, reported = null,
            pending = if (left3d) null else s.pending))
    }

    private fun ask(s: GlassesState, e: UserAsksFor): GlassesState {
        if (s.kind != DisplayKind.GLASSES || s.pending != null || s.mode.mode == e.target) return s
        val d = s.display ?: return s
        if (s.refused || !mayCommand(adapterFor(d), d, simulation)) return s.copy(phase = Phase.GUIDED)
        val request = ModeRequest(s.attachment, s.ticket + 1, e.target)
        return s.copy(phase = Phase.SWITCHING, ticket = request.ticket, user = null, pending = Pending(request, e.atMs + timeoutMs))
    }

    private fun replied(s: GlassesState, e: AdapterReplied): GlassesState {
        if (s.pending?.request != e.request) return s // late, or from an earlier connection
        return when (e.outcome) {
            Outcome.CONFIRMED -> settle(s.copy(reported = ModeClaim(e.request.target,
                if (adapter().simulated) Evidence.SIMULATED else Evidence.CONFIRMED_BY_HARDWARE)))
            Outcome.SENT_UNCONFIRMED -> s // wait for the screen shape or the timeout
            Outcome.DENIED, Outcome.UNSUPPORTED -> s.copy(phase = Phase.GUIDED, pending = null, refused = true)
            Outcome.FAILED -> s.copy(phase = Phase.GUIDED, pending = null)
        }
    }

    /** A request that ran out of time is over. Nothing is sent again. */
    private fun expire(s: GlassesState, now: Long) =
        if (s.pending != null && now >= s.pending.deadlineMs) s.copy(phase = Phase.GUIDED, pending = null, reported = null) else s

    private fun settle(s: GlassesState): GlassesState {
        val target = s.pending?.request?.target
        val done = target != null && s.mode.mode == target
        val waiting = target != null && !done
        val seen3d = s.mode.mode.is3d
        return s.copy(
            pending = if (done) null else s.pending, had3d = s.had3d && !seen3d,
            phase = when {
                s.display == null -> Phase.DISCONNECTED
                s.kind == null -> Phase.IDENTIFYING
                s.kind != DisplayKind.GLASSES -> Phase.PLAIN_SCREEN
                waiting -> Phase.SWITCHING
                s.had3d && !seen3d -> Phase.GUIDED
                else -> Phase.READY
            },
        )
    }
}

/** The single line for Quick Connect and Cinema Void. It says how the app knows. */
fun statusLine(s: GlassesState, guide: String): String = when (s.phase) {
    Phase.DISCONNECTED -> "No glasses connected"
    Phase.IDENTIFYING -> "What did you connect?"
    Phase.PLAIN_SCREEN -> if (s.kind == DisplayKind.TV) "TV connected" else "Monitor connected"
    Phase.SWITCHING -> "Asking the glasses…"
    Phase.GUIDED -> guide
    Phase.READY -> "Glasses · " + when {
        s.mode.evidence == Evidence.SIMULATED -> "simulated, not real hardware"
        s.mode.mode == EyeMode.UNKNOWN -> "picture not known yet"
        s.mode.mode == EyeMode.ORDINARY_FRAME -> "normal picture"
        else -> (if (s.mode.mode.is3d) "3D" else "2D") + when (s.mode.evidence) {
            Evidence.CONFIRMED_BY_HARDWARE -> ", confirmed by the glasses"
            Evidence.CONFIRMED_BY_USER -> ", set by you"
            else -> ", seen from the screen shape"
        }
    }
}
