package id.haula.trail

import kotlin.math.*

internal val playRates = doubleArrayOf(.5, 1.0, 2.0, 4.0, 12.0, .25, .1, 1.0, .75, 1.5, 3.0, 8.0)
internal val playLabels = listOf("0,5×", "1×", "2×", "4×", "12×", "0,25×", "0,1×", "Asli", "0,75×", "1,5×", "3×", "8×")

/** Simulation metres per second. The time labels of a recording remain untouched.
 * A 5 km trail takes about 124 s at 1×, independent of GPX sampling density. */
internal fun previewPace(length: Double) = length / (1.75 * sqrt(length)).coerceIn(16.0, 300.0)

internal class PlaybackClock(
    private val route: RouteIndex,
    part: RoutePart?,
    start: RouteSample,
    private val reverse: Boolean = false,
    private val realtime: Boolean = false,
) {
    private val first = part?.start ?: route.point(0.0)
    private val finish = part?.end ?: route.point(route.last)
    private val pace = previewPace(finish.along - first.along)
    private var lastTime = Long.MIN_VALUE
    private var gap = 0.0
    private val direction=if(reverse) -1 else 1
    var point = when {
        reverse && (start.index <= first.index || start.index > finish.index) -> finish
        reverse -> start
        start.index < first.index || start.index >= finish.index || (!realtime && start.along >= finish.along) -> first
        else -> start
    }
        private set
    val done get() = if(reverse) point.index<=first.index else point.index>=finish.index
    private var clockMs = point.at.time.toDouble()
    private var end = boundary()

    /** Use a short, symmetric window measured along this leg. Coincident
     * points and breaks must never imply a made-up direction of travel. */
    fun heading(): Double? {
        val before = route.at(max(first.along,point.along-8.0),point.segment).at
        val after = route.at(min(finish.along,point.along+8.0),point.segment).at
        return if (distance(before,after) < .5) null else if (reverse) bearing(after,before) else bearing(before,after)
    }

    private fun boundary():RouteSample = if(reverse) {
        if(point.segment==first.segment) first else route.point(route.first(point.segment).toDouble())
    } else if (point.segment == finish.segment) finish
    else route.point(route.end(point.segment).toDouble())

    private fun timed(dt:Double):RouteSample {
        clockMs+=direction*dt*1000.0
        if ((clockMs-end.at.time)*direction>=0) return end
        var lo=route.first(point.segment)
        var hi=route.end(point.segment)
        val ps=route.points
        while (lo+1<hi) {
            val m=(lo+hi) ushr 1
            if (ps[m].time<=clockMs) lo=m else hi=m
        }
        val interval=ps[hi].time-ps[lo].time
        if (interval<=0) return end
        return route.point(lo+((clockMs-ps[lo].time)/interval).coerceIn(0.0,1.0))
    }

    /** Time is from the display clock. Never catch up a long missed frame or
     * blend between two disconnected pieces of a recording. */
    fun waitAt(nanos: Long) { lastTime=nanos }
    fun frame(nanos: Long, rate: Double, limit: Double = Double.POSITIVE_INFINITY): RouteSample {
        if (done || nanos <= lastTime) return point
        val before = lastTime
        lastTime = nanos
        if (before == Long.MIN_VALUE || rate <= 0 || !rate.isFinite() || limit.isNaN() || limit <= 0)
            return point
        val dt = min(if(realtime) 500_000_000L else 50_000_000L, nanos - before) * 1e-9
        if ((point.index-end.index)*direction >= 0) {
            gap += dt
            if (gap + 1e-9 >= .45) {
                gap = 0.0
                point = route.point(if(reverse) route.end(point.segment-1).toDouble() else route.first(point.segment+1).toDouble())
                clockMs=point.at.time.toDouble()
                end = boundary()
            }
            return point
        }
        if (realtime && route.timed) point=timed(dt)
        else {
            val target = point.along + direction * min(pace, limit) * rate * dt
            point = if ((target-end.along)*direction >= -1e-8) end else route.at(target, point.segment)
        }
        return point
    }
}
