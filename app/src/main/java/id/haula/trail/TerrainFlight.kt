package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal data class FlightMarker(val at: Geo, val pivot: Geo, val heading: Double?)

internal fun RouteIndex.marker(at: RouteSample, detached: Geo?, reverse:Boolean=false): FlightMarker {
    val a = this.at(at.along-8,at.segment).at
    val b = this.at(at.along+8,at.segment).at
    return FlightMarker(at.at,detached ?: at.at,if (distance(a,b) < .5) null else if (reverse) bearing(b,a) else bearing(a,b))
}

/** Only the camera origin moves. Reuse the mesh for a kilometre or more and
 * stage the adjacent scene before the playhead can reach the current edge. */
internal const val FLY_RADIUS = 2400.0
internal fun nextSceneCenter(center: Geo?, at: Geo) =
    if (center == null || distance(center,at) > FLY_RADIUS*.47) at else center

@Composable
internal fun rememberFlightRoute(points: List<Geo>, d: Destination): Pair<RouteIndex,Double>? {
    val state by produceState<Pair<RouteIndex,Double>?>(null,points,d) {
        value = null
        if (points.size >= 2) value = withContext(Dispatchers.Default) {
            val route = RouteIndex(points) { ensureActive() }
            if (route.distance < 1.0) return@withContext null
            // Preserve the selected pass of a doubled-back trail. Nearest is
            // ambiguous when an ascent and descent share the same track.
            val cursor = d.routeCursor?.takeIf { it.isFinite() && it in 0.0..route.last }
                ?: d.at?.takeIf { d.extra == "Titik jalur" }?.let { route.nearest(it,30.0)?.index } ?: 0.0
            route to cursor
        }
    }
    return state
}

@Composable
internal fun BoxScope.FlightBar(
    route: RouteIndex, player: RoutePlayer, engaged: Boolean, launch: () -> Unit, follow: () -> Unit, detach: () -> Unit,
) {
    val pos = player.readout
    val playing = player.playing
    Row(Modifier.align(Alignment.BottomCenter).padding(start=10.dp,end=10.dp,bottom=8.dp)
        .widthIn(max=460.dp).fillMaxWidth().background(card,round).padding(horizontal=6.dp,vertical=3.dp),
        horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
        Glyph(if (playing) I.Pause else I.PlayArrow,if (playing) "Jeda 3D" else "Putar 3D",
            accent,MaterialTheme.colorScheme.onPrimary,48) { if (playing) player.stop() else launch() }
        Column(Modifier.weight(1f).padding(horizontal=5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Txt(if (engaged) trailDistance(pos.along)+" / "+trailDistance(route.distance)
                else "Putar jalur 3D",12,ink,bold,lines=1)
            player.nextCheck?.takeIf { engaged }?.let {
                Txt(it.pin.name+" • "+trailDistance(kotlin.math.abs(it.along-pos.along)),11,muted,lines=1)
            }
            Gauge(pos.along,route.distance)
        }
        SpeedButton(player)
        if (engaged) {
            if (player.following) Glyph(I.GpsFixed,"Lepas kamera 3D",accent,MaterialTheme.colorScheme.onPrimary,48,detach)
            else Glyph(I.MyLocation,"Ikuti indikator 3D",soft,accent,48,follow)
        }
    }
}

@Composable
internal fun FlightSeek(route: RouteIndex,player: RoutePlayer,seek: (RouteSample)->Unit) {
    val current = player.readout
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Txt("Segmen ${current.segment+1}/${route.segments}",12,ink,bold)
        Sub("Sisa "+trailDistance(route.distance-current.along))
    }
    if (route.totals.low != null) {
        RouteChart(route,current,86,player.head,pick = seek)
        Metrics("Elevasi GPX" to meters(current.at.ele), "Lereng jalur" to percentGrade(route.slope(current)),
            "Naik tersisa" to meters((route.totals.up-current.up).takeIf { route.verticalKnown }))
    }
    Slider((current.along/route.distance).toFloat().coerceIn(0f,1f),
        { seek(route.at(it*route.distance)) },Modifier.semantics { contentDescription="Posisi simulasi 3D" })
    Sub("Geser medan untuk melihat sekitar sambil memutar. Tombol bidik kembali ke indikator. Geser pengatur jarak untuk berhenti di titik pilihan.")
}
