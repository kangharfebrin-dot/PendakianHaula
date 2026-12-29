package id.haula.trail

import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Transient edits belong to the ViewModel until the user explicitly saves a new Trail. */
internal data class Sketch(val points: List<Geo> = emptyList(), val undone: List<Geo> = emptyList()) {
    val dirty get() = points.isNotEmpty() || undone.isNotEmpty()

    fun canAdd(at: Geo) = at.valid() && points.lastOrNull()?.let { distance(it, at) >= 1.0 } != false

    fun add(at: Geo) = if (!canAdd(at)) this else Sketch(
        points + Geo(at.lat, at.lon, start = points.isEmpty())
    )

    fun undo() = if (points.isEmpty()) this else Sketch(points.dropLast(1), undone + points.last())
    fun redo() = if (undone.isEmpty()) this else Sketch(points + undone.last(), undone.dropLast(1))
}

internal fun trailDistance(value: Double): String =
    if (value < 1000.0) meters(value) else km(value)

private val compassPoints = listOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")
internal fun directionText(a: Geo, b: Geo): String {
    if (distance(a, b) < 1.0) return "—"
    val deg = bearing(a, b).roundToInt() % 360
    return "$deg° " + compassPoints[((deg + 22) / 45) % 8]
}

internal fun estimatedPoint(point: Geo, lookup: (Geo) -> Double?): Geo {
    val h = lookup(point)?.takeIf { it in -1500.0..12000.0 }
    return point.copy(ele = h, estimated = h != null)
}

/**
 * Preview only. Sample the straight sketch on the offline terrain, keeping all
 * anchors and at most 320 extra samples. Never export these as surveyed GPX
 * points, bridge a segment break, or substitute zero for missing elevations.
 */
internal fun measureProfile(points: List<Geo>, lookup: (Geo) -> Double?): List<Geo> {
    val length = points.stats().distance
    return buildList {
        for (i in points.indices) {
            val b = points[i]
            if (i > 0 && !b.start && length > 0) {
                val a = points[i - 1]
                val leg = distance(a, b)
                val samples = floor(min(leg / 60, 320.0 * leg / length)).toInt()
                for (j in 1..samples) {
                    val f = j.toDouble() / (samples + 1)
                    val p = Geo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
                    add(estimatedPoint(p, lookup))
                }
            }
            add(estimatedPoint(b, lookup))
        }
    }
}
