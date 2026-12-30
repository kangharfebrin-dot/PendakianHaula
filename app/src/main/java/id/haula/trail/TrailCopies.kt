package id.haula.trail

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

/** Exclude a whole leg if a visit to any closed circle is possible, even
 * between two outside fixes. No invented boundary points or joins. */
internal fun trimmedTrail(points: List<Geo>, radius: Int, extra: List<Geo> = emptyList(),
                          check: () -> Unit = {}): Trail? {
    if (points.size < 2 || radius !in 1..10000 || extra.size > 4) return null
    val zones = listOf(points.first(),points.last()) + extra
    if (zones.any { !it.valid() }) return null
    val result = ArrayList<Geo>()
    var emitting = false
    val prev = DoubleArray(zones.size) { distance(zones[it],points.first()) }
    for (i in 1 until points.size) {
        if (i and 1023 == 0) check()
        val p = points[i]
        if (!p.valid()) return null
        val q = points[i-1]
        val limit = distance(q,p)+2*(radius+1)
        var safe = !p.start
        // Triangle inequality and 1 m margin for exported decimal rounding.
        for (j in zones.indices) {
            val d = distance(zones[j],p)
            safe = safe && prev[j]+d > limit
            prev[j] = d
        }
        if (safe) {
            if (!emitting) result.add(q.copy(time=0L,start=true))
            result.add(p.copy(time=0L,start=false))
        }
        emitting = safe
    }
    return if (result.size >= 2) Trail("Jalur",result) else null
}
