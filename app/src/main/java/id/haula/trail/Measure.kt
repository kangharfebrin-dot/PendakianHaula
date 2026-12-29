package id.haula.trail

import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Transient edits belong to the ViewModel until the user explicitly saves a new Trail. */
internal data class AnchorEdit(val index: Int, val before: Geo?, val after: Geo?)
internal data class Sketch(
    val points: List<Geo> = emptyList(),
    val undone: List<AnchorEdit> = emptyList(),
    val done: List<AnchorEdit> = emptyList(),
) {
    val dirty get() = points.isNotEmpty() || undone.isNotEmpty() || done.isNotEmpty()
    val canUndo get() = done.isNotEmpty() || points.isNotEmpty()
    fun canAdd(at: Geo) = at.valid() && points.lastOrNull()?.let { distance(it, at) >= 1.0 } != false
    private fun apply(edit: AnchorEdit, back: Boolean): List<Geo> {
        val data = points.toMutableList()
        if ((if (back) edit.after else edit.before) != null) data.removeAt(edit.index)
        (if (back) edit.before else edit.after)?.let { data.add(edit.index,it) }
        if (data.isNotEmpty() && !data.first().start) data[0] = data[0].copy(start=true)
        if (data.size > 1 && data[1].start && edit.index == 0) data[1] = data[1].copy(start=false)
        return data
    }
    private fun edit(at: Int, remove: Boolean, point: Geo?): Sketch {
        if (at !in 0..points.size || remove && at == points.size || point?.valid() == false) return this
        val p = point?.let { Geo(it.lat,it.lon,start=at == 0) }
        val left = points.getOrNull(at-1)
        val right = points.getOrNull(if (remove) at+1 else at)
        if (p!=null && (left!=null && distance(p,left)<1.0 || right!=null && distance(p,right)<1.0)) return this
        val change = AnchorEdit(at,if (remove) points[at] else null,p)
        if (change.before == change.after) return this
        return Sketch(apply(change,false),done=done+change)
    }
    fun add(at: Geo) = edit(points.size,false,at)
    fun insert(index: Int,at: Geo) = edit(index,false,at)
    fun move(index: Int,at: Geo) = edit(index,true,at)
    fun remove(index: Int) = edit(index,true,null)
    fun undo(): Sketch {
        val change = done.lastOrNull() ?: if (points.isEmpty()) return this
            else AnchorEdit(points.lastIndex,null,points.last())
        return Sketch(apply(change,true),undone+change,done.dropLast(1))
    }
    fun redo(): Sketch {
        val change = undone.lastOrNull() ?: return this
        return Sketch(apply(change,false),undone.dropLast(1),done+change)
    }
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
