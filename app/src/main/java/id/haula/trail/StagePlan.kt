package id.haula.trail

/** Stops use fractional route indices rather than coordinates: a GPX can pass
 * the same shelter twice. Only lengths measured inside a GPX segment count. */
internal data class WalkStage(
    val from: RouteSample, val to: RouteSample, val departure: Long,
    val moving: Long, val rest: Long,
) {
    val end get()=departure+moving+rest
    val distance get()=to.along-from.along
    val ascent get()=to.up-from.up
    val descent get()=to.down-from.down
    val gap get()=to.segment!=from.segment
}

internal class WalkDays(route: RouteIndex, cuts: DoubleArray, start: Int, private val pace: WalkPace) {
    val stages: List<WalkStage> = buildList {
        var a=route.point(0.0)
        var begin=start.coerceIn(0,1439).toLong()
        val ends=cuts.filter { it.isFinite() && it>0 && it<route.last }
            .distinct().sorted().take(14)+route.last
        for (index in ends) {
            val b=route.point(index)
            if (index!=route.last && (b.along-a.along<1 || route.distance-b.along<1)) continue
            val walk=pace.moving(b.along-a.along,b.up-a.up)
            val leg=WalkStage(a,b,begin,walk,pace.pauses(walk))
            add(leg)
            // Restart at the same local clock time on a subsequent day.
            // A stage can itself take more than 24 hours.
            begin+=((leg.end-begin)/1440+1)*1440
            a=b
        }
    }
    val finish get()=stages.last().end
    val days get()=1+finish/1440
    val moving get()=stages.sumOf { it.moving }
    val pauses get()=stages.sumOf { it.rest }
    fun eta(p: RouteSample): Long {
        val s=stages.firstOrNull { it.to.index >= p.index } ?: return finish
        return s.departure+pace.total(p.along-s.from.along,p.up-s.from.up)
    }
}

internal data class WaterSpan(val start: RouteSample,val end: RouteSample) {
    val meters get() = end.along-start.along
}

/** Distances between mapped water candidates, not confirmed refills.
 * Never rank a gap across a GPX discontinuity as a walkable interval. */
internal fun waterGaps(route: RouteIndex, stops: List<Milestone>): List<WaterSpan> {
    val sources=stops.filter { it.pin.type=="Sumber air" && it.offset in 0.0..50.0 }
        .groupBy { it.leg }
    return buildList {
        for (leg in 0 until route.segments) {
            var start=route.point(route.first(leg).toDouble())
            val end=route.point(route.end(leg).toDouble())
            for (water in sources[leg].orEmpty().sortedBy { it.along }) {
                if (water.along-start.along<1 || water.along>end.along) continue
                val point=route.at(water.along,leg)
                add(WaterSpan(start,point))
                start=point
            }
            if (end.along>start.along) add(WaterSpan(start,end))
        }
    }.sortedByDescending { it.meters }
}

internal fun upcomingStops(stops: List<Milestone>, points: List<Geo>, match: Match): List<Milestone> {
    val next=nextStop(stops,points,match) ?: return emptyList()
    return stops.asSequence().dropWhile { it !== next }.takeWhile { it.leg==next.leg }.take(3).toList()
}
