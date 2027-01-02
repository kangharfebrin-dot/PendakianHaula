package id.haula.trail

import kotlin.math.*

/** A cursor is a fractional input index. Retains the side of a GPX break even
 * when two positions have the exact same distance from the start. */
internal data class RouteSample(
    val index: Double, val segment: Int, val at: Geo, val along: Double,
    val up: Double, val down: Double,
)
internal data class RoutePart(val start: RouteSample, val end: RouteSample) {
    val length get() = end.along - start.along
    val gain get() = end.up - start.up
    val loss get() = end.down - start.down
    val grade get() = if (length < 5.0 || start.at.ele == null || end.at.ele == null) null
        else (end.at.ele - start.at.ele) * 100 / length
    val elapsed get() = if (start.at.time > 0 && end.at.time > start.at.time)
        end.at.time - start.at.time else null
}

internal class RouteIndex(val points: List<Geo>, check: () -> Unit = {}) {
    init { require(points.isNotEmpty()) }
    val course = Course(points)
    val distance get() = course.cumulative.last()
    val totals: Stats
    val highest: Int
    val lowest: Int
    val climbs: List<RoutePart>
    val grades = DoubleArray(5) // descent, level, ascent, steep ascent, unknown
    private val rise = DoubleArray(points.size)
    private val fall = DoubleArray(points.size)
    private val blanks = IntArray(points.size)
    private val breaks: IntArray
    val segments get() = breaks.size
    val verticalKnown get() = totals.high != null && grades.take(4).any { it > 0 }
    val last get() = points.lastIndex.toDouble()
    var timed = points.size>1
        private set
    private var fingerprint=1L
    val bookmarkKey get() = "tour42:" + fingerprint.toString(36)

    init {
        val stats = PathStats()
        val starts = mutableListOf<Int>()
        var hi = -1
        var lo = -1
        val hills = mutableListOf<Pair<Int,Int>>()
        var foot = -1
        var summit = -1
        fun finish() {
            if (foot >= 0 && summit > foot && points[summit].ele!! - points[foot].ele!! >= 30 &&
                course.cumulative[summit] - course.cumulative[foot] >= 100) hills.add(foot to summit)
            foot = -1
            summit = -1
        }
        for (i in points.indices) {
            if (i % 512 == 0) check()
            val p = points[i]
            if (p.time<=0L || i>0 && !p.start && p.time<=points[i-1].time) timed=false
            fingerprint = 31L*fingerprint+p.hashCode()
            if (i == 0 || p.start) {
                finish()
                starts.add(i)
            }
            stats.add(p)
            rise[i] = stats.result.up
            fall[i] = stats.result.down
            val h = p.ele
            blanks[i] = (if (i > 0) blanks[i-1] else 0) + if (h == null) 1 else 0
            if (i > 0 && !p.start) {
                val len = course.cumulative[i] - course.cumulative[i-1]
                val a = points[i-1].ele
                val band = if (len < 1.0 || a == null || h == null) 4 else gradeBand((h-a)/len)
                grades[band] += len
            }
            if (h == null) { finish(); continue }
            if (hi < 0 || h > points[hi].ele!!) hi = i
            if (lo < 0 || h < points[lo].ele!!) lo = i
            if (summit != -1 && points[summit].ele!! - h >= 12) finish()
            if (foot == -1 || h < points[foot].ele!!) { foot = i; summit = i }
            if (h > points[summit].ele!!) summit = i
        }
        finish()
        totals = stats.result
        highest = hi
        lowest = lo
        breaks = starts.toIntArray()
        climbs = hills.map { (a,b) -> RoutePart(point(a.toDouble()),point(b.toDouble())) }
    }

    fun first(leg: Int) = breaks[leg]
    fun end(leg: Int) = if (leg + 1 < breaks.size) breaks[leg + 1] - 1 else points.lastIndex
    private fun legOf(index: Int) = breaks.binarySearch(index).let { if (it < 0) -it-2 else it }
    fun point(index: Double): RouteSample {
        val k = index.coerceIn(0.0, last)
        val i = k.toInt()
        val a = points[i]
        if (k == i.toDouble() || points[i+1].start)
            return RouteSample(i.toDouble(),legOf(i),a,course.cumulative[i],rise[i],fall[i])
        val b = points[i+1]
        val f = k-i
        fun inBetween(v: DoubleArray) = v[i] + f*(v[i+1] - v[i])
        val h = if (a.ele == null || b.ele == null) null else a.ele + f*(b.ele-a.ele)
        val time = if (a.time > 0 && b.time > a.time) a.time + ((b.time-a.time)*f).roundToLong() else 0L
        val p = Geo(a.lat + f*(b.lat-a.lat), a.lon + f*(b.lon-a.lon), h, time, estimated = h != null)
        return RouteSample(k,legOf(i),p,inBetween(course.cumulative),inBetween(rise),inBetween(fall))
    }

    /** Binary search, including in long GPXs. Global ties choose the preceding leg. */
    fun at(m: Double, leg: Int? = null): RouteSample {
        var a = if (leg == null) 0 else first(leg)
        var b = if (leg == null) points.lastIndex else end(leg)
        val c = course.cumulative
        if (m <= c[a]) return point(a.toDouble())
        if (m >= c[b]) return point(b.toDouble())
        while (a + 1 < b) {
            val mid = (a+b) ushr 1
            if (c[mid] >= m) b = mid else a = mid
        }
        if (c[b] == m || points[b].start || c[b] == c[a]) return point(b.toDouble())
        return point(a + (m-c[a])/(c[b]-c[a]))
    }

    fun ahead(at:RouteSample, reverse:Boolean, metres:Double) =
        this.at(at.along + if(reverse) -metres else metres,at.segment)

    /** A match can arrive before the new backtrack has replaced the old course.
     * Never advance a live preview across a break or use a mismatched distance. */
    fun locateMatch(match: Match): RouteSample? {
        if (match.index !in points.indices || !match.covered.isFinite() ||
            !match.total.isFinite() || abs(distance - match.total) > .5) return null
        val leg = legOf(match.index)
        val prev = max(first(leg), match.index-1)
        if (match.covered !in (course.cumulative[prev]-.5)..(course.cumulative[match.index]+.5)) return null
        return at(match.covered,leg).takeIf { distance(it.at,match.closestPoint) < 5 }
    }

    fun climbAhead(here: RouteSample) = climbs.firstOrNull {
        it.start.segment == here.segment && it.end.along > here.along
    }

    fun segment(leg: Int) = RoutePart(point(first(leg).toDouble()), point(end(leg).toDouble()))

    fun nearest(to: Geo, maxMeters: Double): RouteSample? {
        val match = course.locate(to) ?: return null
        if (match.offset > maxMeters) return null
        return at(match.covered,legOf(match.index))
    }

    /** Use a short local baseline to reduce noise. Don't bridge missing height data. */
    fun around(sample: RouteSample): RoutePart {
        val a = at(sample.along - 30, sample.segment)
        val b = at(sample.along + 30, sample.segment)
        return RoutePart(a,b)
    }

    fun elevationsKnown(a:RouteSample,b:RouteSample) = a.at.ele!=null && b.at.ele!=null &&
        blanks[ceil(b.index).toInt()]==blanks[a.index.toInt()]

    fun slope(sample: RouteSample): Double? {
        val part = around(sample)
        if (sample.at.ele == null || blanks[ceil(part.end.index).toInt()] != blanks[part.start.index.toInt()])
            return null
        return part.grade
    }

    fun slice(part: RoutePart): List<Geo> {
        require(part.start.segment == part.end.segment && part.start.index <= part.end.index)
        return buildList {
            add(part.start.at.copy(start = true))
            for (i in (part.start.index.toInt()+1) until ceil(part.end.index).toInt()) add(points[i])
            if (part.end.index > part.start.index) add(part.end.at.copy(start = false))
        }
    }
}

internal fun gradeBand(ratio: Double): Int = when {
    ratio < -.05 -> 0
    ratio < .05 -> 1
    ratio < .15 -> 2
    else -> 3
}

/** Split independently per GPX segment. Rows are generated on demand by the
 * list. A sparse GPX can cross many kilometre boundaries within one edge. */
internal class RouteSplits(private val route: RouteIndex, val step: Int) {
    init { require(step in listOf(0,500,1000,5000)) }
    private val rows = IntArray(route.segments + 1)
    val count get() = rows.last()
    init {
        for (i in 0 until route.segments) {
            val n = route.course.cumulative[route.end(i)] - route.course.cumulative[route.first(i)]
            val parts = if (step == 0) 1L else max(1L,ceil(n/step - 1e-9).toLong())
            rows[i+1] = min(1_000_000L,rows[i] + parts).toInt()
        }
    }
    val limited get() = count >= 1_000_000
    fun part(row: Int): RoutePart {
        require(row in 0 until count)
        var leg = 0
        var end = route.segments
        while (leg+1 < end) {
            val mid = (leg+end) ushr 1
            if (rows[mid] <= row) leg = mid else end = mid
        }
        val whole = route.segment(leg)
        if (step == 0) return whole
        val offset = whole.start.along + (row - rows[leg]).toDouble() * step
        val start = if (row == rows[leg]) whole.start else route.at(offset,leg)
        val stop = if (row + 1 == rows[leg+1] && rows[leg+1] < 1_000_000) whole.end
            else route.at(offset+step,leg)
        return RoutePart(start,stop)
    }
}
