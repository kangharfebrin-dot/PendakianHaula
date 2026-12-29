package id.haula.trail

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

internal val timeZones = listOf("Jam HP", "WIB", "WITA", "WIT")
internal fun timeZoneAt(index: Int): ZoneId = when (index) {
    1 -> ZoneId.of("Asia/Jakarta")
    2 -> ZoneId.of("Asia/Makassar")
    3 -> ZoneId.of("Asia/Jayapura")
    else -> ZoneId.systemDefault()
}

internal fun durationText(minutes: Long): String = when {
    minutes <= 0 -> "0 mnt"
    minutes < 60 -> "$minutes mnt"
    minutes % 60L == 0L -> "${minutes/60} jam"
    else -> "${minutes/60} j ${minutes%60} mnt"
}
internal fun timeText(minutes: Long): String {
    val day = Math.floorDiv(minutes,1440L)
    val hm = LocalTime.ofSecondOfDay(Math.floorMod(minutes,1440L)*60L).format(DateTimeFormatter.ofPattern("HH:mm"))
    return hm + when {
        day == 0L -> ""
        day > 0L -> " (+${day} hari)"
        else -> " (${day} hari)"
    }
}

/** Scenario based entirely on explicit user inputs. Horizontal speed in km/h,
 * plus minutes per 100 m climbed, plus a pause after each completed walking hour. */
internal data class WalkPace(val speed: Double = 3.0, val climb: Int = 10, val rest: Int = 10) {
    init { require(speed in .5..12.0 && climb in 0..60 && rest in 0..60) }
    fun moving(meters: Double, ascent: Double): Long =
        ceil(meters / 1000.0 / speed * 60.0 + ascent / 100.0 * climb - 1e-8).toLong().coerceAtLeast(0)
    fun pauses(minutes: Long) = ((minutes-1).coerceAtLeast(0)/60) * rest
    fun total(meters: Double, ascent: Double): Long =
        moving(meters, ascent).let { it + pauses(it) }
    fun until(sample: RouteSample) = total(sample.along, sample.up)
}

/** Compare clock times in the same zone and on the actual arrival date.
 * This compares with a flat-horizon approximation, not available visibility. */
internal fun daylightMargin(end: Geo, date: LocalDate, arrival: Long, zone: ZoneId): Long? {
    if (arrival !in 0L..(366L * 1440)) return null
    val moment = date.atStartOfDay().plusMinutes(arrival)
    val sun = daylight(end, moment.toLocalDate(), zone) ?: return null
    val rise = LocalTime.parse(sun.first)
    val set = LocalTime.parse(sun.second)
    if (rise >= set) return null
    return if (moment.toLocalTime() < rise) null else
        java.time.Duration.between(moment,LocalDateTime.of(moment.toLocalDate(), set)).toMinutes()
}
