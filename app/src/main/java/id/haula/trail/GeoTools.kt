package id.haula.trail

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

private val ind = Locale.forLanguageTag("id-ID")

fun num(v: Number, places: Int = 2): String =
    NumberFormat.getNumberInstance(ind)
        .apply {
            maximumFractionDigits = places
            isGroupingUsed = false
        }
        .format(v)

fun money(v: Number) = "Rp" + NumberFormat.getIntegerInstance(ind).format(v)

fun mass(g: Double) = if (g >= 1000) num(g / 1000) + " kg" else num(g, 1) + " g"

fun meters(v: Double?) = if (v == null) "—" else num(v, 0) + " m"

fun km(v: Double) = num(v / 1000) + " km"

fun coords(at: Geo) = String.format(Locale.US, "%.5f, %.5f", at.lat, at.lon)

fun parseCoordinates(text: String): Geo? {
    if (text.trim().getOrNull(8) == '+') return parsePlusCode(text)
    val pair = text.trim().removeSurrounding("(", ")")
        .split(Regex("""\s*[,;]\s*|\s+"""))
    if (pair.size != 2) return null
    val lat = pair[0].toDoubleOrNull() ?: return null
    val lon = pair[1].toDoubleOrNull() ?: return null
    return Geo(lat, lon).takeIf { it.valid() }
}

fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
}

fun dateText(millis: Long, fmt: String = "d MMM yyyy") =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(fmt, ind))

fun dateText(iso: String) = runCatching {
    java.time.LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM yyyy", ind))
}.getOrDefault(iso)

const val EARTH = 6371008.8
const val RAD = PI / 180.0

fun distance(a: Geo, b: Geo): Double {
    val h =
        sin((b.lat - a.lat) * RAD / 2).pow(2) +
            cos(a.lat * RAD) * cos(b.lat * RAD) * sin((b.lon - a.lon) * RAD / 2).pow(2)
    return 2 * EARTH * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

fun bearing(a: Geo, b: Geo): Double {
    val dl = (b.lon - a.lon) * RAD
    return (atan2(
        sin(dl) * cos(b.lat * RAD),
        cos(a.lat * RAD) * sin(b.lat * RAD) - sin(a.lat * RAD) * cos(b.lat * RAD) * cos(dl),
    ) / RAD + 360) % 360
}

fun tileX(lon: Double, zoom: Int) = (lon + 180) / 360 * (1 shl zoom)

fun tileY(lat: Double, zoom: Int) =
    (1 - asinh(tan(lat.coerceIn(-85.0, 85.0) * RAD)) / PI) / 2 * (1 shl zoom)

fun reversePath(points: List<Geo>) =
    points.indices.reversed().map { i ->
        points[i].copy(start = i == points.lastIndex || points[i + 1].start, time = 0)
    }

/** Freeze the outbound part, even after leaving the app or adding new return points. */
fun returnPath(points: List<Geo>, count: Int): List<Geo> {
    if (count !in 2..points.size) return emptyList()
    val prefix = points.subList(0, count)
    if (prefix.indices.none { i -> i > 0 && !prefix[i].start && distance(prefix[i], prefix[i-1]) > 0 }) return emptyList()
    return reversePath(prefix)
}

data class Stats(
    val distance: Double = 0.0,
    val up: Double = 0.0,
    val down: Double = 0.0,
    val high: Double? = null,
    val low: Double? = null,
    val moving: Long = 0,
    val duration: Long = 0,
    val hasEstimate: Boolean = false,
    val segments: Int = 0,
)

class PathStats {
    private var last: Geo? = null
    private var vertical: Double? = null
    var result = Stats()
        private set

    fun add(p: Geo) {
        val prev = last.takeUnless { p.start }
        val d = prev?.let { distance(it, p) } ?: 0.0
        val dt = if (prev != null && prev.time > 0 && p.time > prev.time) p.time - prev.time else 0L
        val e = p.ele
        if (prev == null || e == null) vertical = null
        val change = e?.let { it - (vertical ?: it) } ?: 0.0
        val delta = if (abs(change) >= 4.0) change else 0.0
        if (vertical == null || delta != 0.0) vertical = e
        result = result.run {
            copy(
                distance = distance + d,
                up = up + max(delta, 0.0),
                down = down + max(-delta, 0.0),
                low = if (e == null) low else min(low ?: e, e),
                high = if (e == null) high else max(high ?: e, e),
                moving = moving + if (dt > 0 && d * 1000 / dt > 0.28) dt else 0L,
                duration = duration + dt,
                segments = segments + if (prev == null) 1 else 0,
                hasEstimate = hasEstimate || p.estimated,
            )
        }
        last = p
    }
}

fun List<Geo>.stats() = PathStats().also { forEach(it::add) }.result

data class Match(
    val offset: Double,
    val covered: Double,
    val total: Double,
    val next: Geo,
    val index: Int,
    val closestPoint: Geo,
    val alternative: Double? = null,
    val passEvidence:Int=0,
) {
    val percent
        get() = if (total > 0) covered / total * 100 else 0.0
}

class Course(val points: List<Geo>) {
    val cumulative = DoubleArray(points.size)

    init {
        for (i in 1 until points.size) cumulative[i] =
            cumulative[i - 1] + if (points[i].start) 0.0 else distance(points[i - 1], points[i])
    }

    // Project on each recorded segment, never on a straight line joining two GPX segments.
    fun locate(at: Geo, previous: Double? = null, from: Geo? = null): Match? {
        if (points.isEmpty()) return null
        val mx = cos(at.lat * RAD) * EARTH * RAD
        val my = EARTH * RAD
        val dx = if (from != null) (at.lon-from.lon)*mx else 0.0
        val dy = if (from != null) (at.lat-from.lat)*my else 0.0
        val travel = hypot(dx,dy)
        var early = Double.NaN
        var late = Double.NaN
        var best = Double.MAX_VALUE
        var closest = 0.0
        var progress = 0.0
        var index = 0
        var fraction = 0.0
        for (i in points.indices) {
            val b = points[i]
            val a = if (i == 0 || b.start) b else points[i - 1]
            val x = (a.lon - at.lon) * mx
            val y = (a.lat - at.lat) * my
            val u = (b.lon - a.lon) * mx
            val v = (b.lat - a.lat) * my
            val len = u * u + v * v
            val t = if (len > 0) (-(x * u + y * v) / len).coerceIn(0.0, 1.0) else 1.0
            val d = hypot(x + t * u, y + t * v)
            val m = cumulative[i] - (1 - t) * (cumulative[i] - cumulative[max(0, i - 1)])
            if (d <= 12.0) {
                if (!early.isFinite()) early = m
                late = m
            }
            // Heading only breaks a local tie at a switchback. Never jump to a distant
            // leg merely because the user stopped, turned around or walked off course.
            val continuity = previous?.let { min(16.0, abs(m - it) * .06) } ?: 0.0
            val direction = if (travel in 12.0..120.0 && len>1 && previous!=null &&
                d<15.0 && abs(m-previous)<130)
                (-(dx*u+dy*v)/(travel*sqrt(len))).coerceIn(0.0,1.0)*8.0 else 0.0
            val penalty = continuity + direction
            if (d + penalty < best) {
                best = d + penalty
                closest = d
                progress = m
                index = i
                fraction = t
            }
        }
        var next = index
        while (
            next < points.lastIndex && !points[next + 1].start && cumulative[next] - progress < 25
        ) next++
        val end = points[index]
        val begin = if (index == 0 || end.start) end else points[index - 1]
        val projected = Geo(begin.lat + fraction * (end.lat - begin.lat),
            begin.lon + fraction * (end.lon - begin.lon))
        val alt = if (early.isFinite() && late-early >= 100 && closest <= 12.0)
            (if (progress < (early+late)*.5) late else early) else null
        return Match(closest, progress, cumulative.last(), points[next], index, projected, alt)
    }
}

// Offline EGM96 geoid undulation N (meters, h_WGS84 = H_MSL + N) across Indonesia:
// lat -12..8 step 2 deg (11 rows), lon 94..142 step 4 deg (13 cols).
private val indonesiaGeoid =
    arrayOf(
        intArrayOf(-28, -18, -8, 4, 15, 24, 34, 43, 50, 55, 60, 64, 67),
        intArrayOf(-26, -15, -3, 10, 21, 30, 40, 49, 56, 61, 65, 68, 70),
        intArrayOf(-25, -13, 1, 16, 26, 34, 43, 53, 61, 66, 70, 72, 73),
        intArrayOf(-26, -13, 3, 19, 27, 36, 47, 57, 65, 70, 73, 75, 76),
        intArrayOf(-28, -14, 3, 19, 29, 39, 50, 60, 67, 72, 74, 74, 75),
        intArrayOf(-30, -15, 2, 18, 29, 40, 51, 61, 68, 72, 74, 74, 74),
        intArrayOf(-31, -15, 1, 16, 28, 39, 51, 61, 68, 71, 73, 73, 72),
        intArrayOf(-32, -16, -1, 13, 25, 37, 49, 59, 66, 69, 70, 70, 68),
        intArrayOf(-32, -17, -3, 10, 21, 33, 45, 56, 63, 66, 66, 65, 63),
        intArrayOf(-31, -18, -6, 6, 17, 28, 40, 51, 59, 61, 61, 60, 58),
        intArrayOf(-31, -19, -9, 2, 12, 23, 35, 46, 54, 56, 56, 54, 52),
    )

fun geoidUndulation(lat: Double, lon: Double): Double {
    if (lat !in -12.0..8.0 || lon !in 94.0..142.0) return 0.0
    val fy = ((lat + 12.0) / 2.0).coerceIn(0.0, 10.0)
    val fx = ((lon - 94.0) / 4.0).coerceIn(0.0, 12.0)
    val y0 = floor(fy).toInt().coerceIn(0, 9)
    val x0 = floor(fx).toInt().coerceIn(0, 11)
    val ty = fy - y0
    val tx = fx - x0
    val south = indonesiaGeoid[y0][x0] * (1 - tx) + indonesiaGeoid[y0][x0 + 1] * tx
    val north = indonesiaGeoid[y0 + 1][x0] * (1 - tx) + indonesiaGeoid[y0 + 1][x0 + 1] * tx
    return south * (1 - ty) + north * ty
}

fun wgs84ToMsl(wgs84: Double, lat: Double, lon: Double, exactUndulation: Double? = null): Double =
    wgs84 - (exactUndulation ?: geoidUndulation(lat, lon))

class BarometerAltimeter {
    private var smoothedHpa: Double? = null
    private var offset: Double? = null
    private var lastElapsed = 0L
    private var lastCalElapsed = 0L

    fun onPressure(hpa: Double, elapsedMs: Long) {
        if (!hpa.isFinite() || hpa !in 300.0..1100.0) return
        val prev = smoothedHpa
        smoothedHpa =
            if (prev == null || elapsedMs - lastElapsed > 30_000L) hpa
            else {
                val dtSec = (elapsedMs - lastElapsed).coerceAtLeast(0L) / 1000.0
                val w = (1.0 - exp(-dtSec / 2.0)).coerceIn(0.15, 1.0)
                prev + (hpa - prev) * w
            }
        lastElapsed = elapsedMs
    }

    fun fuse(
        referenceMsl: Double?,
        highConfidence: Boolean,
        elapsedMs: Long,
    ): Pair<Double?, Boolean> {
        val hpa = smoothedHpa
        if (hpa == null || elapsedMs - lastElapsed > 30_000L) return referenceMsl to false
        val rawBaro = 44330.0 * (1.0 - (hpa / 1013.25).pow(0.190294957))
        if (referenceMsl != null && referenceMsl.isFinite()) {
            val targetOffset = referenceMsl - rawBaro
            if (offset == null) {
                offset = targetOffset
                lastCalElapsed = elapsedMs
            } else {
                val dtCal = (elapsedMs - lastCalElapsed).coerceAtLeast(0L) / 600_000.0
                val alpha = (dtCal * if (highConfidence) 1.0 else 0.35).coerceIn(0.0, 0.05)
                offset = offset!! + (targetOffset - offset!!) * alpha
                lastCalElapsed = elapsedMs
            }
        }
        val cal = offset ?: return referenceMsl to false
        return (rawBaro + cal) to true
    }

    fun reset() {
        smoothedHpa = null
        offset = null
        lastElapsed = 0L
        lastCalElapsed = 0L
    }
}

enum class StepState {
    UNKNOWN,
    STEPPING,
    STILL,
}

class StepMotionTracker {
    var active = false
        private set
    private var pendingSteps = 0
    private var lastCounter: Double? = null
    var lastStepElapsed = 0L
        private set

    fun onStepDetected(count: Int, elapsedMs: Long) {
        if (count <= 0) return
        active = true
        pendingSteps += count
        lastStepElapsed = elapsedMs
    }

    fun onStepCounter(total: Double, elapsedMs: Long) {
        if (!total.isFinite() || total < 0.0) return
        active = true
        val prev = lastCounter
        lastCounter = total
        val delta = if (prev != null && total > prev) (total - prev).roundToInt() else 0
        if (delta in 1..200) {
            pendingSteps += delta
            lastStepElapsed = elapsedMs
        }
    }

    fun isRecentlyStepping(elapsedMs: Long): Boolean =
        active && lastStepElapsed>0L && elapsedMs-lastStepElapsed in
            0L..(if(pendingSteps>=2)15_000L else 5_000L)

    fun consumeState(elapsedMs: Long, speedMps: Double? = null): StepState {
        if (!active) return StepState.UNKNOWN
        val sinceLast = if (lastStepElapsed > 0L) elapsedMs - lastStepElapsed else Long.MAX_VALUE
        // Buffered GPS may be delivered after steps that happened later.
        // Keep this evidence for the first fix at or after the sensor event.
        if(sinceLast<0) return StepState.UNKNOWN
        val steps = if (sinceLast <= 15_000L) pendingSteps else 0
        pendingSteps = 0
        return when {
            steps >= 2 || sinceLast <= 6_000L -> StepState.STEPPING
            steps == 0 && sinceLast > 15_000L && (speedMps == null || speedMps < 0.55) ->
                StepState.STILL
            else -> StepState.UNKNOWN
        }
    }

    fun reset() {
        active = false
        pendingSteps = 0
        lastCounter = null
        lastStepElapsed = 0L
    }
}

fun filterFix(
    last: Geo?,
    p: Geo,
    accuracy: Double,
    seconds: Int,
    stepState: StepState = StepState.UNKNOWN,
): String? {
    if (!p.valid() || !accuracy.isFinite() || accuracy <= 0 || accuracy > 48)
        return "Akurasi rendah"
    if (last == null || p.start) return null
    val dt = (p.time - last.time) / 1000.0
    if (dt <= 0) return "Waktu tidak berurutan"
    val d = distance(last, p)
    val minMove =
        when (stepState) {
            StepState.STEPPING -> max(2.5, min(accuracy * .40, 8.0))
            StepState.STILL -> max(12.0, min(accuracy * 1.35, 26.0))
            StepState.UNKNOWN -> max(3.0, min(accuracy * .65, 15.0))
        }
    if (d < minMove) return "Diam"
    val maxTravel = min(dt * 9, max(30, seconds * 2) * 9 + max(0.0, dt - max(30, seconds * 2)) * 3)
    if (d > min(maxTravel, max(120, seconds * 4) * 9.0) + accuracy) return "Lonjakan GPS"
    return null
}
