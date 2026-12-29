package id.haula.trail

import kotlin.math.*

/** Only retain small local edges that have an explicit relevant OSM tag.
 * A private or prohibited way can be queried but is never highlighted. */
internal enum class TrailDetail(val label: String) {
    Stairs("Tangga"),
    Bridge("Jembatan"),
    Private("Akses privat"),
    Closed("Akses dilarang"),
    Destination("Akses khusus tujuan"),
}

internal fun trailDetail(highway: String?, bridge: Boolean, access: String?): TrailDetail? {
    if (highway == null) return null
    return when {
        access == "private" -> TrailDetail.Private
        access == "no" -> TrailDetail.Closed
        access == "destination" -> TrailDetail.Destination
        bridge -> TrailDetail.Bridge
        highway == "steps" -> TrailDetail.Stairs
        else -> null
    }
}

internal class DetailEdge(
    val kind: TrailDetail, val ax: Float, val ay: Float, val bx: Float, val by: Float,
) {
    fun distanceTo(x: Double, y: Double): Double {
        val dx = bx.toDouble()-ax
        val dy = by.toDouble()-ay
        val l2 = dx*dx + dy*dy
        val t = if (l2 == 0.0) 0.0 else (((x-ax)*dx + (y-ay)*dy)/l2).coerceIn(0.0,1.0)
        return hypot(x - ax - t*dx, y - ay - t*dy)
    }
}
