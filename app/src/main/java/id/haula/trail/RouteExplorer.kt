package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.text.style.TextAlign

@Composable
internal fun RouteExplorer(d: Destination) {
    val data = lib
    val db = repo
    val recorded = d.extra == "rekaman"
    val source = if (recorded) {
        val h = data.hikes.find { it.id == d.id } ?: return
        val loaded by produceState<Pair<Trail,QualityTrace>?>(null, h.id) {
            val samples = db.points(h.id)
            value = withContext(Dispatchers.Default) {
                Trail(h.name,samples.map { it.geo() },data.pins.filter { it.hike == h.id },id=h.id) to QualityTrace(samples)
            }
        }
        loaded
    } else null
    val trail = if (recorded) source?.first else data.trail(d.id)
    // Start both jobs together. An unfinished projection must never be treated as
    // an empty list of waypoints when saving sections or drafting a schedule.
    val index by rememberRouteIndex(trail?.points.orEmpty())
    val projected by key(trail?.id) {
        produceState<List<Milestone>?>(null, trail) {
            value = null
            val source = trail ?: return@produceState
            value = if (source.pins.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
                nearRoute(source.points, source.pins, 100.0, repeated=true) { ensureActive() }
            }
        }
    }
    val route = index
    val stops = projected
    if (trail == null || route == null || route.points.size < 2 || stops == null) {
        Column {
            Top("Jelajahi jalur")
            if (trail != null && trail.points.size < 2 || !recorded && trail == null)
                Note("Data jalur belum mencukupi.")
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }
    val start = d.routeCursor ?: d.extra.toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.0, route.last) ?: 0.0
    ExplorerBody(trail, route, start, recorded, stops, source?.second)
}

@Composable
private fun ExplorerBody(
    trail: Trail, route: RouteIndex, initial: Double, recorded: Boolean, stops: List<Milestone>, quality: QualityTrace?,
) {
    val v = hub
    val profile = lib.profile
    val saved = rememberSaveableStateHolder()
    var tab by rememberSaveable { mutableIntStateOf(when(v.dest.tool) {
        "B07" -> 1
        "P05","N01" -> 4
        else -> 0
    }) }
    var fullscreen by rememberSaveable { mutableStateOf(profile.field.graphics.full) }
    var layers by remember { mutableStateOf(false) }
    var probe by remember { mutableStateOf(v.dest.tool=="B15") }
    var measurement by remember { mutableStateOf<Geo?>(null) }
    var showQuality by rememberSaveable { mutableStateOf(v.dest.tool=="P02") }
    var guides by rememberSaveable { mutableStateOf(true) }
    var rings by rememberSaveable { mutableStateOf(false) }
    var map by remember { mutableStateOf<HaulaMap?>(null) }
    var from by rememberSaveable { mutableDoubleStateOf(-1.0) }
    var to by rememberSaveable { mutableDoubleStateOf(-1.0) }
    var focused by remember { mutableStateOf<Pin?>(null) }
    val pins = remember(tab,focused,trail.pins,profile.showPins) {
        val pins = if (profile.showPins) trail.pins else emptyList()
        val chosen = focused
        if (tab == 3 && chosen != null && pins.none { it.id == chosen.id }) listOf(chosen) + pins else pins
    }
    val part = remember(route, from, to) {
        if (from >= 0 && to >= from) RoutePart(route.point(from), route.point(to)) else null
    }
    val player = rememberPlayer(route, initial, map, part, knownStops=stops)
    val section = remember(route, part) { if (part == null) emptyList() else route.slice(part) }
    fun pick(point: RouteSample, center: Boolean = true) {
        player.seek(point)
        if (center) map?.move(point.at)
    }
    fun show(part: RoutePart) {
        from = part.start.index
        to = part.end.index
        pick(part.start, false)
        map?.fit(route.slice(part))
    }
    fun clearPart() { from = -1.0; to = -1.0 }
    fun copySection() {
        player.stop()
        val keep = part ?: return
        val copy = section
        val selected = stops.filter {
            it.leg == keep.start.segment && it.along in keep.start.along..keep.end.along
        }.map { it.pin }.distinctBy { it.id }
        val details = "Buat jalur baru sepanjang ${km(keep.length)} dengan ${selected.size} penanda. Jalur asal tetap utuh."
        v.ask("Simpan ruas?", details, "Simpan") {
            val t = Trail(trail.name + " • " + km(keep.start.along) + " – " + km(keep.end.along), copy, selected)
            v.db.save(t)
            v.push(Screen.ROUTE, t.id)
        }
    }
    fun toggle() {
        if (probe) probe = false
        player.toggle()
    }
    BackHandler(fullscreen) { fullscreen = false }
    BackHandler(probe) { probe = false }
    val idle=idleControls()
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().tourTouch(player).revealOnTouch(idle)) {
        val side = maxWidth >= 600.dp && maxWidth > maxHeight
        val chartWidth = if (side && !fullscreen) (maxWidth * .46f).coerceAtMost(440.dp) else 0.dp
        val chartHeight = if (side || fullscreen) 0.dp else (maxHeight * .49f).coerceAtMost(460.dp)
        val sample = player.readout
        val frame = MapFrame(DpSize(maxWidth, maxHeight), DpSize(maxWidth-chartWidth, maxHeight-chartHeight))
        Box(Modifier.fillMaxSize().padding(end = chartWidth, bottom = chartHeight)) {
            MapSurface(
                Scene(profile, reference = route.points, pins = pins, previewTools = true,
                    highlight = section, guides = guides, rings = rings, quality = quality.takeIf { showQuality }, dark = card.luminance() < .45f),
                Modifier.fillMaxSize(), route.points.first(), 13, route.points,
                onPan = player::freeCamera,
                fitInitially = v.dest.routeCursor==null,
                ready = { view->
                    map=view
                    if(v.dest.routeCursor!=null && !view.restoredView) {
                        val pt=player.head.value.at
                        val plane=view.plane
                        val span=v.dest.viewSpan
                        val z=if(span!=null && span>0) kotlin.math.log2(kotlin.math.cos(pt.lat*RAD)*2*kotlin.math.PI*EARTH*
                            view.resources.displayMetrics.widthPixels/span/plane.tile) else 15.0
                        view.restore(pt,z,v.dest.viewAngle?:0.0)
                    }
                },
                inspect = { at ->
                    val found = route.nearest(at, map?.touchRadius(at) ?: 0.0)
                    if (found != null) {
                        clearPart()
                        pick(found, false)
                        if (tab != 0) tab = 0
                    }
                    found != null
                },
                zoomButtons = false, frame = frame,
            )
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                Glyph(I.ArrowBack, "Kembali", card) { if (fullscreen) fullscreen = false else v.back() }
                Column(Modifier.weight(1f).clip(small).background(card).padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Txt(trail.name, 13, ink, bold, lines = 1)
                    val post=player.nextCheck?.takeIf { player.playing || player.autoPause }
                    if (post!=null) Txt(post.pin.name+" • "+trailDistance(kotlin.math.abs(sample.along-post.along)),12,muted,lines=1)
                    else player.position().let { Sub(km(it.passed) + " / " + km(it.length) + "  •  " + meters(sample.at.ele)) }
                }
                var views by remember { mutableStateOf(false) }
                Box {
                    Glyph(I.Public, "Ubah tampilan tur", card) { views=true }
                    DropdownMenu(views,{views=false}) {
                        for (earth in listOf(true,false)) DropdownMenuItem(text={Txt(if(earth) "Jelajahi Bumi" else "Medan 3D")},
                            onClick={
                                views=false
                                val pos=player.head.value.at
                                v.changeView(if(earth) Screen.EARTH_VIEW else Screen.TERRAIN,v.dest.id,pos,
                                    if(earth)"dekat" else "Titik jalur",map?.plane?.angle ?: 0.0,
                                    map?.let { it.plane.metersPerPixel(pos)*minOf(it.viewportWidth,it.viewportHeight) },player)
                            })
                    }
                }
                Glyph(if (fullscreen) I.FullscreenExit else I.Fullscreen,
                    if (fullscreen) "Keluar layar penuh" else "Layar penuh", card) { fullscreen = !fullscreen }
            }
            if(idle.visible) BoxWithConstraints(Modifier.fillMaxSize().padding(top = 70.dp, bottom = 12.dp, end = 10.dp)) {
                val short = maxHeight < 212.dp
                val tools: @Composable () -> Unit = {
                    Glyph(I.Layers, "Lapisan peta", card) { player.stop(); layers = true }
                    Glyph(I.Add, "Perbesar", card) { map?.zoomBy(1) }
                    Glyph(I.Remove, "Perkecil", card) { map?.zoomBy(-1) }
                    Glyph(I.ZoomOutMap, "Seluruh jalur", card) {
                        player.freeCamera()
                        if (!player.playing) clearPart()
                        map?.fit(route.points)
                    }
                }
                if (short) Row(Modifier.align(Alignment.TopEnd).horizontalScroll(rememberScrollState()), horizontalArrangement = tight) { tools() }
                else Column(Modifier.align(Alignment.TopEnd),verticalArrangement = tight) { tools() }
            }
            if (showQuality && quality != null && !probe) {
                val band = quality.bands.getOrNull(kotlin.math.ceil(sample.index).toInt())?.toInt() ?: -1
                Box(Modifier.align(Alignment.TopStart).padding(start=10.dp,top=76.dp)) {
                    Tag("GPS • " + (qualityLabels.getOrNull(band) ?: "Awal atau jeda"),ink,card)
                }
            }
            if (player.playing && !player.following) {
                Box(Modifier.align(Alignment.CenterStart).padding(start = 10.dp)) { FollowPlayer(player) }
            } else ProbeControl(probe,{ player.stop(); probe = it }) { measurement = map?.centerPoint }
            if (fullscreen && !probe && route.distance > 0 && tab == 0) {
                Row(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 10.dp)
                    .clip(pill).background(card).padding(start = 2.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SpeedButton(player)
                    Glyph(if (player.playing) I.Pause else I.PlayArrow,
                        if (player.playing) "Jeda simulasi" else "Simulasikan jalur",
                        accent, MaterialTheme.colorScheme.onPrimary, click = ::toggle)
                }
            }
        }
        if (!fullscreen) {
            val area = if (side) Modifier.align(Alignment.CenterEnd).width(chartWidth).fillMaxHeight()
                else Modifier.align(Alignment.BottomCenter).height(chartHeight).fillMaxWidth()
            Surface(area, color = card, shadowElevation = 6.dp) {
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    val labels = listOf("Profil", "Ruas", "Tanjakan", "Pos", "Waktu")
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        labels.forEachIndexed { i, name ->
                            val on = i == tab
                            val width = if (i == 2) 1.34f else if (i == 3) .73f else 1f
                            Box(Modifier.weight(width).clip(small).background(if (on) accent else Color.Transparent)
                                .clickable { player.stop(); tab = i }.heightIn(min = 42.dp),
                                contentAlignment = Alignment.Center) {
                                Txt(name, 12, if (on) MaterialTheme.colorScheme.onPrimary else muted,
                                    bold, align = TextAlign.Center)
                            }
                        }
                    }
                    saved.SaveableStateProvider(tab) {
                        when (tab) {
                            0 -> ProfilePanel(trail.id, route, player, stops, from, part, section, ::toggle,
                                { pick(it) }, { player.stop(); from = player.head.value.index; to = -1.0 },
                                {
                                    player.stop()
                                    val sample = player.head.value
                                    val a = route.point(from)
                                    when {
                                        a.segment != sample.segment -> v.message = "Pilih dua titik dalam satu segmen."
                                        abs(a.along - sample.along) < 1 -> v.message = "Jarak kedua titik minimal 1 m."
                                        else -> show(if (a.index < sample.index) RoutePart(a,sample) else RoutePart(sample,a))
                                    }
                                }, { player.stop(); clearPart(); map?.fit(route.points) }, ::copySection)
                            1,2 -> SectionsPanel(route, stops, tab == 2, part, ::show, ::copySection) { tab = 0 }
                            3 -> StopsPanel(route, stops, sample, recorded, { at ->
                                clearPart()
                                focused = null
                                pick(at,false)
                                map?.move(at.at, max(16, map?.level ?: 16))
                            }, player.reverse) { stop ->
                                focused = stop?.pin
                                if (stop != null) {
                                    clearPart()
                                    val onTrail = route.at(stop.along,stop.leg)
                                    pick(onTrail,false)
                                    if (stop.offset < 15) map?.move(stop.pin.at, max(15, map?.level ?: 15))
                                    else map?.fit(listOf(stop.pin.at, onTrail.at))
                                }
                            }
                            else -> TimingPanel(route, trail, stops, recorded, sample) { clearPart(); pick(it) }
                        }
                    }
                }
            }
        }
    }
    measurement?.let { at ->
        ProbeResult(route,at,{ measurement = null; probe = false }) {
            measurement = null
            probe = false
            clearPart()
            tab = 0
            pick(it)
        }
    }
    if (layers) LayerDialog(guides, { guides = it }, rings, { rings = it },
        quality, showQuality, { showQuality = it }) { layers = false }
}
