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
    val index by rememberRouteIndex(pts)
    Column(Modifier.fillMaxSize()) {
        Top("Putar ulang jejak")
        val route = index
        if (route == null) {
            if (track == null || pts.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Note("Jejak belum tersedia.")
            return@Column
        }
        var map by remember { mutableStateOf<HaulaMap?>(null) }
        val player = rememberPlayer(route, 0.0, map, replay = true)
        val data = player.readout
        val at = data.at
        val paths = remember(pts) { listOf(pts) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = maxWidth >= 600.dp && maxWidth > maxHeight
            val panel = if (side) (maxWidth * .43f).coerceAtMost(400.dp) else 0.dp
            val footer = if (side) 0.dp else (maxHeight * .44f).coerceAtMost(290.dp)
            MapSurface(
                Scene(lib.profile, other = paths, dark = card.luminance() < .4f),
                Modifier.fillMaxSize().padding(end = panel, bottom = footer),
                pts.first(), 14, pts, ready = { map = it },
                frame = MapFrame(DpSize(maxWidth,maxHeight),DpSize(maxWidth-panel,maxHeight-footer)),
                onPan = player::freeCamera,
            )
            if (player.playing && !player.following) {
                Box(Modifier.fillMaxSize().padding(end = panel, bottom = footer).padding(start = 10.dp),
                    contentAlignment = Alignment.CenterStart) { FollowPlayer(player) }
            }
            val area = if (side) Modifier.align(Alignment.CenterEnd).width(panel).fillMaxHeight()
                else Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(footer)
            Surface(area, color = card, shadowElevation = 6.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement=tight) {
                    Txt(h.name, 17, ink, bold, lines = 1)
                    Metrics("Waktu" to if (at.time > 0) dateText(at.time, "HH:mm:ss") else "—",
                        "Jarak" to trailDistance(player.position().passed), "Elevasi" to meters(at.ele))
                    ReplaySlider(route, player)
                    if (route.distance > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = gap,
                            verticalAlignment = Alignment.CenterVertically) {
                            Action(if (player.playing) "Jeda" else "Putar",
                                if (player.playing) I.Pause else I.PlayArrow, Modifier.weight(1f),
                                click = player::toggle)
                            SpeedButton(player, replay = true)
                        }
                        Sub("Simulasi jarak • waktu mengikuti rekaman. Celah antarsegmen dilewati.")
                    } else Sub("Rekaman ini tidak memiliki jarak yang bisa diputar.")
                }
            }
        }
    }
}

@Composable
private fun ReplaySlider(route: RouteIndex, player: RoutePlayer) {
    val current = player.head.value
    val byDistance = route.distance > 0
    val fraction = if (byDistance) route.progress(current,player.reverse,player.range()).fraction.toDouble() else current.index / max(1.0, route.last)
    Slider(fraction.toFloat().coerceIn(0f, 1f), {
        val f = it.toDouble().coerceIn(0.0, 1.0)
        player.seek(if (byDistance) player.atFraction(f.toFloat()) else route.point(f * route.last),center=true)
    }, enabled = route.last > 0)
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
