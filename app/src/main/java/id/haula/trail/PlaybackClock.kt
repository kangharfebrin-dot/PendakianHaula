package id.haula.trail

import kotlin.math.*

internal val playRates = doubleArrayOf(.5, 1.0, 2.0, 4.0, 12.0, .25)
internal val playLabels = listOf("0,5×", "1×", "2×", "4×", "12×", "0,25×")

/** Simulation metres per second. The time labels of a recording remain untouched.
 * A 5 km trail takes about 124 s at 1×, independent of GPX sampling density. */
internal fun previewPace(length: Double) = length / (1.75 * sqrt(length)).coerceIn(16.0, 300.0)

internal class PlaybackClock(
    private val route: RouteIndex,
    part: RoutePart?,
    start: RouteSample,
) {
    private val first = part?.start ?: route.point(0.0)
    private val finish = part?.end ?: route.point(route.last)
    private val pace = previewPace(finish.along - first.along)
    private var lastTime = Long.MIN_VALUE
    private var gap = 0.0
    var point = if (start.index < first.index || start.index >= finish.index ||
        start.along >= finish.along) first else start
        private set
    val done get() = point.index >= finish.index
    private var end = boundary()

    /** Use a short, symmetric window measured along this leg. Coincident
     * points and breaks must never imply a made-up direction of travel. */
    fun heading(): Double? {
        val before = route.at(max(first.along,point.along-8.0),point.segment).at
        val after = route.at(min(finish.along,point.along+8.0),point.segment).at
        return if (distance(before,after) < .5) null else bearing(before,after)
    }

    private fun boundary() = if (point.segment == finish.segment) finish
        else route.point(route.end(point.segment).toDouble())

    /** Time is from the display clock. Never catch up a long missed frame or
     * blend between two disconnected pieces of a recording. */
    fun frame(nanos: Long, rate: Double, limit: Double = Double.POSITIVE_INFINITY): RouteSample {
        if (done || nanos <= lastTime) return point
        val before = lastTime
        lastTime = nanos
        if (before == Long.MIN_VALUE || rate <= 0 || !rate.isFinite() || limit.isNaN() || limit <= 0)
            return point
        val dt = min(50_000_000L, nanos - before) * 1e-9
        if (point.index >= end.index) {
            gap += dt
            if (gap + 1e-9 >= .45) {
                gap = 0.0
                point = route.point(route.first(point.segment + 1).toDouble())
                end = boundary()
            }
            return point
        }
        val target = point.along + min(pace, limit) * rate * dt
        point = if (target >= end.along - 1e-8) end else route.at(target, point.segment)
        return point
    }
}
