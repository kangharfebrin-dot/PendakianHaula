package id.haula.trail

import java.util.Locale
import kotlin.math.*

internal fun azimuth(x: Double) = ((x % 360.0) + 360.0) % 360.0

/** Initial bearing on a sphere. The destination is only a coordinate and does
 * not imply access, line of sight, or a traversable path. */
internal fun projectPoint(origin: Geo, degrees: Double, meters: Double): Geo? {
    if (!origin.valid() || degrees !in 0.0..360.0 || meters !in .1..200000.0) return null
    val d = meters / EARTH
    val angle = azimuth(degrees) * RAD
    val lat = origin.lat * RAD
    val next = asin((sin(lat)*cos(d) + cos(lat)*sin(d)*cos(angle)).coerceIn(-1.0,1.0))
    val delta = atan2(sin(angle)*sin(d)*cos(lat), cos(d)-sin(lat)*sin(next))
    val lon = origin.lon + delta/RAD
    return Geo(next / RAD, if (lon in -180.0..180.0) lon else azimuth(lon+180)-180).takeIf { it.valid() }
}

internal fun dms(at: Geo): String {
    fun axis(x: Double, pos: String, neg: String): String {
        val s = (abs(x)*36000).roundToInt()
        return String.format(Locale.US,"%d°%02d′%04.1f″ %s",s/36000,s/600%60,(s%600)/10.0,if (x < 0) neg else pos)
    }
    return axis(at.lat,"LU","LS") + "   " + axis(at.lon,"BT","BB")
}

internal fun compassSector(deg: Double): String =
    listOf("U","TL","T","Tg","S","BD","B","BL")[(azimuth(deg + 22.5)/45).toInt() % 8]

internal fun headingText(deg: Double): String =
    "${azimuth(deg).roundToInt() % 360}° ${compassSector(deg)}"

internal fun deviceTilt(x: Float, y: Float, z: Float): Double? {
    if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
    val along = hypot(x.toDouble(),y.toDouble())
    if (hypot(along,z.toDouble()) !in 8.0..11.6) return null
    return atan2(along,abs(z.toDouble())) / RAD
}

internal data class PeakBearing(val peak: Peak, val range: Double, val bearing: Double)

internal fun surroundingPeaks(origin: Geo, peaks: List<Peak>, radius: Double): List<PeakBearing> {
    if (radius !in 1.0..200000.0 || !origin.valid()) return emptyList()
    val dLat = radius / EARTH / RAD
    return peaks.asSequence().filter { it.at.valid() && abs(it.at.lat - origin.lat) <= dLat }
        .mapNotNull { peak ->
            val d = distance(origin,peak.at)
            if (d > radius || d < 1) null else PeakBearing(peak,d,bearing(origin,peak.at))
        }.sortedBy { it.range }.toList()
}
