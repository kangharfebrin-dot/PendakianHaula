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


@Composable
fun Replay(id: String) {
    val db = repo
    val h = lib.history.find { it.id==id } ?: return
    val track by produceState<List<Geo>?>(null,id) { value = db.path(id) }
    val pts = track.orEmpty()
    var index by rememberSaveable(id) { mutableIntStateOf(0) }
    var play by remember { mutableStateOf(false) }
    var speed by rememberSaveable { mutableIntStateOf(1) }
    val course = remember(pts) { Course(pts) }
    val step = listOf(1,4,12)[speed]
    LaunchedEffect(play,speed) {
        while (play && index < pts.lastIndex) {
            delay(120)
            index = minOf(pts.lastIndex,index+step)
        }
        play = false
    }
    Column(Modifier.fillMaxSize()) {
        Top("Putar ulang jejak")
        val at = pts.getOrNull(index)
        if (at == null) {
            if (track==null) CircularProgressIndicator() else Note("Jejak belum tersedia.")
            return@Column
        }
        MapSurface(
            Scene(lib.profile, path=pts.subList(0,index+1),other=listOf(pts),position=at,dark=card.luminance()<.4f),
            Modifier.fillMaxWidth().weight(1f),pts.first(),14,pts
        )
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=tight) {
            Txt(h.name,17,ink,bold,lines=1)
            Metrics("Waktu" to dateText(at.time,"HH:mm:ss"),"Jarak" to km(course.cumulative[index]),
                "Elevasi" to meters(at.ele))
            Slider(index.toFloat(),{ play=false; index=it.roundToInt().coerceIn(0,pts.lastIndex) },
                valueRange=0f..maxOf(1,pts.lastIndex).toFloat())
            Choices(listOf("1×","4×","12×"),speed) { speed=it }
            Sub("Kecepatan mengikuti urutan sampel. Jeda dan bagian tanpa data dilewati.")
            Action(if(play) "Jeda" else "Putar",if(play) I.Pause else I.PlayArrow) {
                if(index>=pts.lastIndex) index=0
                play=!play
            }
        }
    }
}

@Composable
fun Visited() {
    val v = hub
    val db = repo
    val all by db.peaks.collectAsStateWithLifecycle()
    val visits = lib.history.filter { it.reached }
    val ids = visits.map { it.peakKey }.toSet()
    val peaks = remember(all,ids) { all.filter { it.key in ids } }
    val pins = remember(peaks) { peaks.map { Pin(it.name,it.at,"Puncak") } }
    Column(Modifier.fillMaxSize()) {
        Top("Puncak yang dicapai")
        if (pins.isEmpty()) {
            Box(Modifier.padding(16.dp)) {
                Note("Peta membutuhkan perjalanan yang terhubung dengan gunung di katalog dan ditandai mencapai puncak di jurnal.")
            }
        } else {
            MapSurface(Scene(lib.profile,pins=pins,dark=card.luminance()<.4f),
                Modifier.fillMaxWidth().weight(1f),pins.first().at,12,pins.map { it.at },
                tap={ at -> peaks.minByOrNull { distance(it.at,at) }?.let { v.push(Screen.PEAK,it.key) } })
            Column(Modifier.fillMaxWidth().heightIn(max=220.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
                Cap("${peaks.size} puncak dari katalog")
                peaks.forEach { p ->
                    Item(p.name, p.region, I.Flag, "${visits.count { it.peakKey==p.key }} kali") { v.push(Screen.PEAK,p.key) }
                }
            }
        }
    }
}
