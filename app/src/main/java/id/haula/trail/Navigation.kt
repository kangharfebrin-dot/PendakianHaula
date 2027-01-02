package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*

import android.hardware.GeomagneticField
import androidx.activity.compose.BackHandler

@Composable
fun mapExpansion(): Boolean {
    val v = hub
    val default = lib.profile.field.graphics.full
    DisposableEffect(v,v.dest.key) {
        if (default) v.expandedMap = true
        onDispose { v.expandedMap = false }
    }
    BackHandler(v.expandedMap) { v.expandedMap = false }
    return v.expandedMap
}

@Composable
fun DirectionButtons(heading: Boolean, rotate: (Boolean)->Unit) {
    val v = hub
    val expanded = v.expandedMap
    Glyph(if (expanded) I.FullscreenExit else I.Fullscreen,
        if (expanded) "Keluar layar penuh" else "Layar penuh",card) { v.expandedMap = !expanded }
    Glyph(I.Explore,if(heading) "Utara di atas" else "Ikuti arah HP",
        if(heading) Pine else card,if(heading) white else accent) { rotate(!heading) }
}

@Composable
fun BoxScope.HeadingEffect(map: HaulaMap?, enabled: Boolean, p: Geo?, indicator: Boolean = false,scene:Scene?=null) {
    val sketch=indicator && scene?.stepSketch==true && scene.profile.field.graphics.stepHint && scene.position!=null
    val signal = if (enabled || sketch || (indicator && p != null)) sensorBearing() else SensorBearing()
    val angle = signal.angle
    val here=p ?: scene?.position?.takeIf { sketch }
    val offset = remember(here) {
        here?.let { GeomagneticField(it.lat.toFloat(),it.lon.toFloat(),it.ele?.toFloat() ?: 0f,now()).declination } ?: 0f
    }
    val bearingFilter=remember(map) { WalkingBearing() }
    val degrees=remember(angle,offset) { bearingFilter.read(angle?.takeIf { it.isFinite() }?.let { (it+offset+360f)%360 },
        scene?.motionSpeed,android.os.SystemClock.elapsedRealtime()) }
    if(sketch && map!=null && scene!=null) WalkPreview(map,scene,degrees.takeUnless { signal.weak })
    SideEffect {
        map?.face(if (indicator && p != null) degrees else null,signal.weak)
        map?.setHeading(if (enabled) degrees else null)
    }
    if (enabled) {
        Box(Modifier.align(Alignment.BottomStart).padding(start=10.dp,bottom=if (hub.expandedMap) 38.dp else 104.dp)) {
            Tag(if(degrees==null) "Menunggu kompas" else "${degrees.roundToInt()%360}° • " +
                when { signal.weak -> "kompas lemah"; p==null -> "magnetik"; else -> "geografis" }, ink, card)
        }
    }
}

@Composable
fun rememberStops(t: Trail?) = produceState<List<Milestone>>(emptyList(),t) {
    value = if (t==null) emptyList() else withContext(Dispatchers.Default) { itinerary(t) }
}

@Composable
fun ItineraryPanel(t: Trail) {
    val stops by rememberStops(t)
    val v = hub
    if (stops.isEmpty()) return
    var show by rememberSaveable { mutableStateOf(false) }
    Item("Urutan pos • ${stops.size}","Perkiraan jarak mengikuti GPX",I.Route) { show = !show }
    if (show) {
        Sub("Waypoint dalam 100 m dari jalur. Periksa urutan pada rute berulang. Celah antarsegmen tidak dihitung.")
        var limit by rememberSaveable { mutableIntStateOf(20) }
        stops.take(limit).forEachIndexed { i,stop ->
            val prev = stops.getOrNull(i-1)
            val delta = when {
                prev==null && stop.leg==0 -> km(stop.along)+" dari awal"
                prev?.leg!=stop.leg -> "Segmen baru"
                else -> km(stop.along - prev.along)+" dari sebelumnya"
            }
            Item(stop.pin.name,delta,I.Place,km(stop.along)) { v.push(Screen.MAP,t.id,at=stop.pin.at) }
        }
        if(limit < stops.size) Link("Pos lainnya") { limit += 20 }
    }
}
