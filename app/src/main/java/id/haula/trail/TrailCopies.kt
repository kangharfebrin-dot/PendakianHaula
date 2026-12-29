package id.haula.trail

import kotlin.math.*

/** Compare recorded geometry, including all breaks. Different names, elevations and
 * timestamps are allowed. The user can still keep a distinct annotated copy. */
internal fun Trail.sameGeometry(other: Trail): Boolean {
    if (points.size < 2 || points.size != other.points.size) return false
    return points.indices.all { i ->
        val a = points[i]
        val b = other.points[i]
        a.lat == b.lat && a.lon == b.lon && (i == 0 || a.start == b.start)
    }
}

internal fun joinTrails(sources: List<Trail>, title: String): Trail {
    require(sources.size >= 2 && sources.all { it.points.size >= 2 } && title.isNotBlank())
    val pins = sources.sumOf { it.pins.size.toLong() }
    require(pins <= 3000 && sources.sumOf { it.points.size.toLong() } + pins <= Gpx.LIMIT) {
        "Gabungan melebihi batas 150.000 titik atau 3.000 penanda."
    }
    return Trail(title.trim(),sources.flatMap { t ->
        t.points.mapIndexed { i,p -> if (i == 0) p.copy(start=true) else p }
    },sources.flatMap { t -> t.pins.map { it.copy(id=uid()) } })
}

/** Drop any leg which might enter the two closed circles, even if both endpoints
 * lie outside. Triangle inequality gives a conservative bound on the entire arc. */
internal fun trimmedTrail(points: List<Geo>, radius: Int): Trail? {
    if (points.size < 2 || radius !in 1..10000) return null
    val first = points.first()
    val last = points.last()
    val result = ArrayList<Geo>()
    var emitting = false
    var a = 0.0
    var b = distance(first,last)
    for (i in 1 until points.size) {
        val p = points[i]
        val q = points[i-1]
        val c = distance(first,p)
        val d = distance(last,p)
        val length = distance(q,p)
        // Margin also covers rounding to GPX decimal coordinates.
        val safe = !p.start && min(a+c,b+d) > length+2*(radius+1)
        if (safe) {
            if (!emitting) result.add(q.copy(time=0L,start=true))
            result.add(p.copy(time=0L,start=false))
        }
        emitting = safe
        a=c
        b=d
    }
    return if (result.size >= 2) Trail("Jalur",result) else null
}
