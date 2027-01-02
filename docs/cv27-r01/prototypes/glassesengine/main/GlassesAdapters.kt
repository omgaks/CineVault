package com.sole.cinevault.glasses.engine

enum class Match { NONE, POSSIBLE, EXACT }

/** One switch request. [attachment] and [ticket] stop an old answer acting on a new connection. */
data class ModeRequest(val attachment: Long, val ticket: Long, val target: EyeMode)

enum class Outcome {
    /** The glasses read back the target mode. */
    CONFIRMED,
    /** Sent, but nothing came back. This is not success. */
    SENT_UNCONFIRMED,
    DENIED, UNSUPPORTED, FAILED,
}

interface GlassesAdapter {
    val id: String
    val simulated: Boolean
    /** One plain line telling the person which control to use. */
    val guide: String
    fun match(display: DisplayFacts): Match
    fun capabilities(display: DisplayFacts): Set<CapabilityClaim>
    /** Called only after [mayCommand] said yes and the person tapped. Answer on the engine's thread. */
    fun request(request: ModeRequest, reply: (Outcome) -> Unit)
}

/**
 * The only place that allows a command. Needs all of: exact model, the maker's documentation,
 * and a hardware check of that model. A mock passes only inside a simulation.
 */
fun mayCommand(adapter: GlassesAdapter, display: DisplayFacts, simulation: Boolean): Boolean {
    if (adapter.match(display) != Match.EXACT) return false
    val set = adapter.capabilities(display).filter { it.capability == Capability.SET_MODE }.map { it.evidence }
    if (Evidence.DOCUMENTED !in set) return false
    return if (adapter.simulated) simulation else Evidence.CONFIRMED_BY_HARDWARE in set
}

/** Any external display. It watches the shape and explains the button. It commands nothing. */
object GenericDisplayAdapter : GlassesAdapter {
    override val id = "generic"
    override val simulated = false
    override val guide = "Use the 3D control on your glasses"
    override fun match(display: DisplayFacts) = Match.POSSIBLE
    override fun capabilities(display: DisplayFacts) = emptySet<CapabilityClaim>()
    override fun request(request: ModeRequest, reply: (Outcome) -> Unit) = reply(Outcome.UNSUPPORTED)
}

/** MOCK. Contains no vendor code, command or protocol, and matches invented display names only. */
class MockAdapter(
    override val id: String,
    private val displayName: String,
    override val guide: String,
    private val claims: Set<CapabilityClaim>,
) : GlassesAdapter {
    override val simulated = true
    val requests = mutableListOf<ModeRequest>()
    private val replies = mutableListOf<(Outcome) -> Unit>()

    override fun match(display: DisplayFacts) = if (display.name == displayName) Match.EXACT else Match.NONE
    override fun capabilities(display: DisplayFacts) = claims
    override fun request(request: ModeRequest, reply: (Outcome) -> Unit) { requests += request; replies += reply }

    /** Test control: answer a request now. Not calling it simulates silence. */
    fun answer(outcome: Outcome, index: Int = requests.lastIndex) { replies.getOrNull(index)?.invoke(outcome) }
}

object Mocks {
    private fun documented(vararg c: Capability) = c.map { CapabilityClaim(it, Evidence.DOCUMENTED) }.toSet()

    /** No public switch was found for Air 4 Pro, so the mock has none either. */
    fun rayNeo() = MockAdapter("mock-rayneo", "MOCK RAYNEO", "Press Volume and Spatial Mode together", emptySet())

    /** XREAL's own tool can switch. No call for other apps was found. */
    fun xreal() = MockAdapter("mock-xreal", "MOCK XREAL", "Double-click the red X button, then 3D Mode", emptySet())

    /** VITURE documents 2D/3D switching. Readback is not documented; the mock only simulates it. */
    fun viture() = MockAdapter("mock-viture", "MOCK VITURE", "Use the 3D control on your glasses",
        documented(Capability.SET_MODE, Capability.BRIGHTNESS, Capability.VOLUME, Capability.HEAD_TRACKING))
}
