package id.haula.trail

import android.location.GnssStatus
import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.delay

/** Transient receiver diagnostics. These contain no coordinates and are never persisted. */
internal data class Satellite(val constellation: Int, val svid: Int, val used: Boolean,
    val cn: Float = Float.NaN,val az: Float = Float.NaN,val elevation: Float = Float.NaN)
internal data class SatelliteGroup(val system: String, val visible: Int, val used: Int)
internal data class SkyReport(val groups: List<SatelliteGroup>,val satellites:List<Satellite> = emptyList()) {
    val strengths=satellites.mapNotNull { it.cn.takeIf { n-> n>0f && n.isFinite() } }.sorted()
    val median:Float?=if(strengths.isEmpty()) null else
        (strengths[(strengths.size-1)/2]+strengths[strengths.size/2])*.5f
    val strong=strengths.count { it>=32f }
    val total = groups.sumOf { it.visible }
    val used = groups.sumOf { it.used }
}

internal fun GnssStatus.distinctSky()=skyReport(List(satelliteCount) { i->
    Satellite(getConstellationType(i),getSvid(i),usedInFix(i),getCn0DbHz(i),getAzimuthDegrees(i),getElevationDegrees(i))
})

internal fun skyReport(signals: List<Satellite>): SkyReport {
    // One satellite can be reported on multiple carrier frequencies.
    val unique=ArrayList<Satellite>()
    val groups = signals.groupBy { it.constellation }.map { (system, rows) ->
        val name = when (system) {
            GnssStatus.CONSTELLATION_GPS -> "GPS"
            GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
            GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
            GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
            GnssStatus.CONSTELLATION_QZSS -> "QZSS"
            GnssStatus.CONSTELLATION_SBAS -> "SBAS"
            GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
            else -> "Lainnya"
        }
        val satellites = rows.groupBy { it.svid }
        for (bands in satellites.values) {
            val best=bands.maxBy { if(it.cn.isFinite()) it.cn else -1f }
            unique+=best.copy(used=bands.any { it.used })
        }
        SatelliteGroup(name, satellites.size, satellites.values.count { bands -> bands.any { it.used } })
    }
    return SkyReport(groups.sortedWith(compareByDescending<SatelliteGroup> { it.used }.thenBy { it.system }),unique)
}

/** Keep the last point as stale context, never as live directions. */
internal fun Live.withoutGuidance(statusText:String,next:FixInsight=FixInsight(recovering=true)) =
    copy(status=statusText,insight=next,progress=null,offRoute=false,fork=null,speed=0.0,
        accuracy=null,acceptedAt=null,autoStopped=false)

/** An old marker is still useful for orientation, but must not steer the compass. */
internal fun Live.fixRemainingMs(elapsed: Long): Long {
    val stamp = acceptedAt ?: return 0L
    if (fix == null || accuracy == null || accuracy !in .01..48.0 || stamp < 0L || stamp > elapsed) return 0L
    val window = maxOf(12_000L, interval * 2_000L + 2_000L)
    return (window - (elapsed - stamp)).coerceAtLeast(0L)
}

@Composable
internal fun currentRecordedPosition(live: Live): Boolean {
    // One wakeup at expiry, instead of repainting the map every second.
    val stamp = live.acceptedAt ?: return false
    val accuracy = live.accuracy ?: return false
    var fresh by remember(stamp, accuracy, live.interval) {
        mutableStateOf(live.fixRemainingMs(SystemClock.elapsedRealtime()) > 0)
    }
    LaunchedEffect(stamp, accuracy, live.interval) {
        delay(live.fixRemainingMs(SystemClock.elapsedRealtime()))
        fresh = false
    }
    return fresh && live.fixRemainingMs(SystemClock.elapsedRealtime()) > 0
}
