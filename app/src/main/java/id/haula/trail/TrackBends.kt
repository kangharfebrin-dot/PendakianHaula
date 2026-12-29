package id.haula.trail

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlin.math.*

internal data class TrackBend(val point: RouteSample, val angle: Double) {
    val label get() = when {
        abs(angle) >= 150 -> "Tikungan balik"
        angle > 0 -> "Lengkung kanan"
        else -> "Lengkung kiri"
    }
}

/** Observe changes in the GPX geometry only. This has no graph of intersections
 * and is deliberately not a turn-by-turn instruction or an alarm. */
internal fun RouteIndex.bends(check: () -> Unit = {}): List<TrackBend> {
    val result = mutableListOf<TrackBend>()
    val c = course.cumulative
    for (leg in 0 until segments) {
        val start = first(leg)
        val end = end(leg)
        var lastChecked = Double.NEGATIVE_INFINITY
        for (i in start+1 until end) {
            if (i%512 == 0) check()
            if (c[i]-c[start] < 12 || c[end]-c[i] < 12 || c[i]-lastChecked < 3) continue
            lastChecked = c[i]
            val a = at(c[i]-20,leg).at
            val b = points[i]
            val d = at(c[i]+20,leg).at
            if (distance(a,b) < 9 || distance(b,d) < 9) continue
            val angle = azimuth(bearing(b,d)-bearing(a,b)+180)-180
            if (abs(angle) < 55) continue
            val previous = result.lastOrNull()
            if (previous != null && previous.point.segment == leg && c[i] - previous.point.along < 35) {
                if (abs(previous.angle) >= abs(angle)) continue
                result.removeAt(result.lastIndex)
            }
            result.add(TrackBend(point(i.toDouble()),angle))
        }
    }
    return result
}

internal fun List<TrackBend>.aheadOf(location: RouteSample): TrackBend? =
    firstOrNull { it.point.segment == location.segment && it.point.along > location.along + 3 }

@Composable
internal fun rememberBends(route: RouteIndex): State<List<TrackBend>?> =
    produceState<List<TrackBend>?>(null,route) {
        value = null
        value = withContext(Dispatchers.Default) { route.bends { ensureActive() } }
    }
