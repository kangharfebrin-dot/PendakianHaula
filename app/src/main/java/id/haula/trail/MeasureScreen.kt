package id.haula.trail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import org.mapsforge.map.model.common.Observer

@Composable
private fun RulerTarget() {
    Canvas(Modifier.size(36.dp)) {
        for (halo in listOf(true, false)) {
            val color = if (halo) white else Deep
            val width = if (halo) 4.dp.toPx() else 2.dp.toPx()
            drawCircle(color, 7.dp.toPx(), style = Stroke(width))
            for (v in listOf(Offset(1f,0f), Offset(-1f,0f), Offset(0f,1f), Offset(0f,-1f))) {
                drawLine(color, center + v * 9.dp.toPx(), center + v * 15.dp.toPx(), width, StrokeCap.Round)
            }
        }
        drawCircle(Deep, 1.7.dp.toPx())
    }
}

/** Observe camera events only while measuring. Reading the center never requests a map redraw. */
@Composable
private fun RulerPanel(
    map: HaulaMap?, origin: Geo, sketch: Sketch, add: (Geo) -> Unit, save: () -> Unit,
    modifier: Modifier,
) {
    val db = repo
    val center by produceState(origin, map) {
        val view = map ?: return@produceState
        val camera = view.model.mapViewPosition
        callbackFlow {
            val observer = Observer { trySend(view.centerPoint) }
            camera.addObserver(observer)
            trySend(view.centerPoint)
            awaitClose { camera.removeObserver(observer) }
        }.conflate().distinctUntilChanged().collect { value = it }
    }
    val spot by produceState<Geo?>(null, center) {
        value = null
        delay(120)
        value = withContext(Dispatchers.IO) { estimatedPoint(center) { db.terrain?.elevation(it) } }
    }
    val last = sketch.points.lastOrNull()
    val length = remember(sketch.points) { sketch.points.stats().distance }
    val aiming = last != null && distance(last, center) >= 1.0
    val previous = if (aiming) last else sketch.points.getOrNull(sketch.points.size - 2)
    val end = if (aiming) center else last
    val height = spot?.takeIf { it.lat == center.lat && it.lon == center.lon }?.ele
    Column(modifier.background(card).verticalScroll(rememberScrollState()).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
            Ic(I.GpsFixed, accent, 17)
            Txt(coords(center), 12, ink, bold, Modifier.weight(1f))
            Txt(if (height == null) "Elevasi —" else "≈ " + meters(height), 12, accent, bold)
        }
        if (last == null) {
            Sub("Ketuk peta atau geser bidikan ke titik awal. Ukuran mengikuti garis lurus antartitik.")
        } else {
            val leg = if (previous == null || end == null) "—" else trailDistance(distance(previous,end))
            val heading = if (previous == null || end == null) "—" else directionText(previous,end)
            Metrics(
                "Total • ${sketch.points.size} titik" to trailDistance(length),
                (if (aiming) "Ke bidikan" else "Ruas akhir") to leg,
                "Arah" to heading,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Action("Tambah titik", I.Add, Modifier.weight(1.25f), orange = true,
                enabled = map != null && sketch.canAdd(center)) { map?.let { add(it.centerPoint) } }
            Action("Simpan", I.Check, Modifier.weight(1f), enabled = sketch.points.size >= 2, click = save)
        }
    }
}

@Composable
private fun MeasureDetails(points: List<Geo>, inspect: (Geo) -> Unit, close: () -> Unit) {
    val db = repo
    val samples by produceState<List<Geo>?>(null, points) {
        value = withContext(Dispatchers.IO) {
            measureProfile(points) { ensureActive(); db.terrain?.elevation(it) }
        }
    }
    AlertDialog(
        onDismissRequest = close, containerColor = card,
        title = { Title("Profil pengukuran") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = gap) {
                Sub("Perkiraan medan sepanjang garis lurus. Periksa jalur di lapangan.", color = warn)
                val profile = samples
                if (profile == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    val stats = remember(profile) { profile.stats() }
                    val complete = profile.all { it.ele != null }
                    Metrics("Panjang" to trailDistance(points.stats().distance),
                        "Terendah" to meters(stats.low), "Tertinggi" to meters(stats.high))
                    if (complete) {
                        val change = profile.last().ele!! - profile.first().ele!!
                        val delta = (if (change > 0) "+" else "") + meters(change)
                        Sub("Beda tinggi ujung $delta  •  Naik ≈ ${meters(stats.up)}  •  Turun ≈ ${meters(stats.down)}")
                    } else Sub("Sebagian elevasi tidak tersedia. Celah dibiarkan kosong.")
                    ElevationChart(profile, inspect = inspect)
                }
            }
        },
        confirmButton = { Link("Tutup", click = close) },
    )
}

@Composable
fun RouteEditor(d: Destination) {
    val v = hub
    val db = repo
    val data = lib
    val source = data.trail(d.id)
    val peaks by db.peaks.collectAsStateWithLifecycle()
    var sketch by remember { mutableStateOf(v.draft) }
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    var lens by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(false) }
    var profile by rememberSaveable { mutableStateOf(false) }
    var map by remember { mutableStateOf<HaulaMap?>(null) }
    var latitude by rememberSaveable { mutableDoubleStateOf((d.at ?: v.mapCenter).lat) }
    var longitude by rememberSaveable { mutableDoubleStateOf((d.at ?: v.mapCenter).lon) }
    var zoom by rememberSaveable { mutableIntStateOf(d.extra.toIntOrNull() ?: v.mapZoom) }
    val origin = Geo(latitude,longitude)
    fun update(next: Sketch) {
        sketch = next
        v.draft = next
    }
    fun add(at: Geo) {
        if (name || editing>=0) return
        if (sketch.canAdd(at)) update(sketch.add(at))
        else v.message = "Geser bidikan setidaknya 1 m dari titik terakhir."
    }
    fun leave() {
        if (editing >= 0) editing = -1
        else if (name) name = false
        else if (!sketch.dirty) v.back()
        else v.ask("Tinggalkan sketsa?", "Titik yang belum disimpan akan hilang.", "Keluar") {
            update(Sketch())
            v.back()
        }
    }
    BackHandler { leave() }
    val points = sketch.points
    var snap by rememberSaveable { mutableStateOf(false) }
    val useNetwork = name && snap && points.size in 2..24
    val preview by produceState<Result<List<Geo>>?>(null,useNetwork,points) {
        value = null
        if (useNetwork) value = runCatching {
            val graph = db.ctx.assets.walkGraph(points,true)
            withContext(Dispatchers.Default) {
                graph.trace(points) { ensureActive() } ?: error("Tidak ada sambungan")
            }
        }
    }
    val projected = preview?.getOrNull().takeIf { useNetwork }
    LaunchedEffect(projected) { if (projected!=null) map?.fit(projected) }
    fun save(title: String) {
        val path = if (useNetwork) projected ?: return else points
        v.runTask("Menyimpan sketsa") {
            val anchors = withContext(Dispatchers.IO) {
                path.map { p -> estimatedPoint(p) { ensureActive(); db.terrain?.elevation(it) } }
            }
            val trail = Trail(title, anchors,
                note = if (useNetwork) "Sketsa pada setapak peta. Periksa akses dan kondisi lapangan." else "Sketsa manual. Garis lurus antartitik belum diverifikasi di lapangan.")
            db.save(trail)
            update(Sketch())
            v.replace(Screen.ROUTE, trail.id)
        }
    }
    val panel: @Composable (Modifier) -> Unit = { modifier ->
        if (editing in points.indices) {
            fun choose(i: Int) { editing=i; map?.move(points[i]) }
            fun finish(next: Sketch) {
                if (next == sketch) v.message = "Geser bidikan minimal 1 m dari titik yang berdekatan."
                else { editing = -1; update(next) }
            }
            Column(modifier.background(card).verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=tight) {
                Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=tight) {
                    IconButton({ choose(editing-1) }, enabled=editing>0) { Ic(I.SkipPrevious,label="Titik sebelumnya") }
                    Column(Modifier.weight(1f)) {
                        Txt("Titik ${editing+1} dari ${points.size}",14,ink,bold)
                        Sub(coords(points[editing]))
                    }
                    IconButton({ choose(editing+1) },enabled=editing<points.lastIndex) { Ic(I.SkipNext,label="Titik berikut") }
                    Glyph(I.Close,"Batal menyunting") { editing=-1 }
                }
                Sub("Geser bidikan ke lokasi pengganti atau sisipkan titik setelah pilihan.")
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
                    Action("Pindah",mod=Modifier.weight(1f)) { map?.let { finish(sketch.move(editing,it.centerPoint)) } }
                    Action("Sisipkan",mod=Modifier.weight(1f),alt=true) { map?.let { finish(sketch.insert(editing+1,it.centerPoint)) } }
                    Glyph(I.DeleteOutline,"Hapus titik",tint=bad) { finish(sketch.remove(editing)) }
                }
            }
        } else if (!name) RulerPanel(map, origin, sketch, ::add, { name = true }, modifier)
        else {
            var title by rememberSaveable { mutableStateOf("") }
            Column(modifier.background(card).verticalScroll(rememberScrollState()).padding(15.dp),
                verticalArrangement = gap) {
                Field("Nama sketsa", title) { title = it }
                if (points.size<=24) SwitchRow("Ikuti setapak peta",snap,
                    "Cari sambungan hingga 18 m dari tiap titik. Hasil menjadi jalur baru.") { snap=it }
                else Sub("Maksimal 24 titik untuk pencarian setapak.")
                when {
                    !useNetwork -> Sub("Garis lurus antartitik. Sketsa disimpan sebagai jalur baru.")
                    preview==null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    projected==null -> Note("Setapak tidak tersambung atau area terlalu luas. Coba titik lebih dekat. Tidak ada garis pengganti.",true)
                    else -> {
                        val length=remember(projected){projected.stats().distance}
                        Sub("${projected.size} titik • ${trailDistance(length)} mengikuti peta. Periksa arah, aturan akses dan kondisi.")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    Action("Batal", mod = Modifier.weight(1f), alt = true) { name = false }
                    Action("Simpan", I.Check, Modifier.weight(1.25f), enabled = title.isNotBlank() && points.size >= 2 && (!useNetwork || projected!=null)) {
                        save(title.trim())
                    }
                }
            }
        }
    }
    val drawMap: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            MapSurface(
                Scene(data.profile, reference = projected ?: points, ruler = projected==null, dark = card.luminance() < .45f,
                    secondary = if (projected!=null) points else source?.points.orEmpty(), target = points.getOrNull(editing),
                    peaks = if (data.profile.showPeaks) peaks else emptyList(),
                    pins = if (data.profile.showPins) data.pins + source?.pins.orEmpty() else emptyList()),
                Modifier.fillMaxSize(), origin, zoom, fit = points, fitInitially = false,
                tap = ::add, hold = { p ->
                    val limit=map?.touchRadius(p) ?: 0.0
                    val hit=points.indices.minByOrNull { distance(points[it],p) }
                    if (!name && editing<0 && hit!=null && distance(points[hit],p)<=limit) {
                        editing=hit
                        map?.move(points[hit])
                    } else add(p)
                },
                ready = { map = it },
            )
            val editingPoint=editing in points.indices
            Box(Modifier.align(Alignment.Center)) {
                RulerTarget()
            }
            DisposableEffect(map,editingPoint,lens) {
                val view = map
                view?.magnify = editingPoint && lens
                onDispose { view?.magnify = false }
            }
            if (editingPoint) Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                Glyph(I.Search,if (lens) "Matikan pembesar" else "Pembesar titik",
                    if (lens) accent else card,if (lens) MaterialTheme.colorScheme.onPrimary else accent) { lens=!lens }
            }
            if (!name && editing<0 && points.isNotEmpty()) Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                Glyph(I.Edit,"Sunting titik sketsa",card) {
                    val at = map?.centerPoint ?: origin
                    editing = points.indices.minBy { distance(at,points[it]) }
                    map?.move(points[editing])
                }
            }
        }
    }
    DisposableEffect(map) {
        val view = map
        onDispose {
            if (view != null) {
                latitude = view.centerPoint.lat
                longitude = view.centerPoint.lon
                zoom = view.level
            }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Glyph(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", card, click = ::leave)
            Txt("Ukur jarak", 17, ink, bold, Modifier.weight(1f).padding(start = 8.dp), lines = 2)
            IconButton({ update(sketch.undo()) }, enabled = !name && editing < 0 && sketch.canUndo) {
                Ic(Icons.AutoMirrored.Outlined.Undo, LocalContentColor.current, label = "Batalkan titik terakhir")
            }
            IconButton({ update(sketch.redo()) }, enabled = !name && editing < 0 && sketch.undone.isNotEmpty()) {
                Ic(Icons.AutoMirrored.Outlined.Redo, LocalContentColor.current, label = "Kembalikan titik")
            }
            IconButton({ profile = true }, enabled = !name && editing < 0 && points.size >= 2) {
                Ic(Icons.AutoMirrored.Outlined.ShowChart, LocalContentColor.current, label = "Profil pengukuran")
            }
            IconButton({
                v.ask("Kosongkan sketsa?", "Semua titik pengukuran ini akan dihapus.", "Kosongkan") {
                    update(Sketch())
                }
            }, enabled = !name && editing < 0 && sketch.dirty) { Ic(I.DeleteOutline, LocalContentColor.current, label = "Kosongkan sketsa") }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            if (maxWidth >= 550.dp && maxHeight < 470.dp) {
                Row(Modifier.fillMaxSize()) {
                    drawMap(Modifier.weight(1f).fillMaxHeight())
                    panel(Modifier.width(292.dp).fillMaxHeight())
                }
            } else {
                val limit = maxHeight * (if (name) .78f else .49f)
                Column(Modifier.fillMaxSize()) {
                    drawMap(Modifier.fillMaxWidth().weight(1f))
                    panel(Modifier.fillMaxWidth().heightIn(max = limit))
                }
            }
        }
    }
    if (profile) MeasureDetails(points, inspect = {
        profile = false
        map?.move(it, maxOf(14, map?.level ?: zoom))
    }, close = { profile = false })
}
