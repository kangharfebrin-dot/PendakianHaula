package id.haula.trail

import kotlin.math.*

internal fun exitRadius(radius: Int) = radius + max(30,radius/3)

internal enum class PinEvent { NONE, ENTER, EXIT }

/** Read fresh fixes only. Reject ambiguous circles on either side of a boundary.
 * Visit history is on the hike, consecutive-fix evidence is deliberately volatile. */
internal class PinGate {
    private var previous = PinEvent.NONE
    private var target = ""
    private var last = -1L
    private var radius = 0
    fun reset() {
        previous = PinEvent.NONE
        last = -1L
    }
    fun update(h: Hike, meters: Double, accuracy: Double, time: Long, elapsed: Long, interval: Int): PinEvent {
        if (target != h.targetPin || radius != h.pinRadius || elapsed-last !in 1L..max(30_000L,interval*3000L)) reset()
        target=h.targetPin
        radius=h.pinRadius
        last=elapsed
        val visit=h.alerts["target:"+target]
        val event=when {
            target.isEmpty() || radius !in 25..500 || meters<0 || !meters.isFinite() ||
                accuracy !in .01..min(25.0,radius*.5) -> PinEvent.NONE
            visit != null && !h.repeatPin -> PinEvent.NONE
            visit != null && !h.pinExited ->
                if (meters-accuracy > exitRadius(radius)) PinEvent.EXIT else PinEvent.NONE
            visit != null && time-visit < 300_000L -> PinEvent.NONE
            meters+accuracy <= radius -> PinEvent.ENTER
            else -> PinEvent.NONE
        }
        if (event!=PinEvent.NONE && previous==event) { reset(); return event }
        previous=event
        return PinEvent.NONE
    }
}
