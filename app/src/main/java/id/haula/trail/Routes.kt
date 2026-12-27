package id.haula.trail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun RouteLibrary() {
    val v = hub
    val data = lib
    var q by rememberSaveable { mutableStateOf("") }
    var favorite by rememberSaveable { mutableStateOf(false) }
    val routes =
        data.trails
            .filter { it.name.contains(q, true) && (!favorite || it.starred) }
            .sortedByDescending { it.imported }
    Column {
        Top(
            "Koleksi jalur",
            action = { Glyph(I.EditRoad, "Buat rute sendiri", card) { v.push(Screen.EDIT_ROUTE) } },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = gap,
        ) {
            item { Action("Impor GPX", I.FileUpload, orange = true) { v.importRoute() } }
            if (data.trails.isEmpty())
                item {
                    Empty(
                        "Belum ada jalur",
                        "Peta Indonesia sudah tersedia. Impor .gpx dari penyimpanan atau buat sketsa rute di peta.",
                        I.Route,
                        "Gambar rute di peta",
                    ) {
                        v.push(Screen.EDIT_ROUTE)
                    }
                }
            else
                item {
                    Column(verticalArrangement = gap) {
                        Field("Cari jalur", q) { q = it }
                        Choices(listOf("Semua", "Favorit"), if (favorite) 1 else 0) {
                            favorite = it == 1
                        }
                    }
                }
            items(routes, key = { it.id }) { t ->
                val stats = remember(t) { t.points.stats() }
                Panel(click = { v.push(Screen.ROUTE, t.id) }) {
                    Item(
                        t.name,
                        dateText(t.imported) + " • ${t.pins.size} titik",
                        if (t.starred) I.Star else I.Route,
                        km(stats.distance),
                    )
                    if (t.points.size > 1) {
                        Gauge(1, 1, Clay)
                        Metrics(
                            "Naik" to meters(stats.up),
                            "Turun" to meters(stats.down),
                            "Tertinggi" to meters(stats.high),
                        )
                    }
                }
            }
            item { Action("Titik saya", I.Place, alt = true) { v.push(Screen.PINS) } }
        }
    }
}

@Composable
fun RoutePage(id: String) {
    val v = hub
    val db = repo
    val data = lib
    val t = data.trail(id) ?: return
    val s = remember(t.points) { t.points.stats() }
    val fit = remember(t) { t.points.ifEmpty { t.pins.map { it.at } } }
    val valid = t.points.size >= 2
    var rename by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }
    val others = data.trails.filter { it.id != id && it.points.size > 1 }
    var compare by rememberSaveable { mutableStateOf("") }
    val other = data.trail(compare)
    Page(
        "Detail jalur",
        action = {
            Glyph(if (t.starred) I.Star else I.StarBorder, "Favorit", card) {
                db.save(t.copy(starred = !t.starred))
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title(t.name, Modifier.weight(1f))
            Glyph(I.Edit, "Ganti nama") { rename = true }
        }
        Box(Modifier.fillMaxWidth().height(234.dp).clip(round)) {
            MapSurface(
                Scene(
                    data.profile,
                    reference = t.points,
                    pins = t.pins,
                    secondary = other?.points.orEmpty(),
                ),
                Modifier.fillMaxSize(),
                fit.firstOrNull() ?: v.mapCenter,
                12,
                fit + other?.points.orEmpty(),
                simple = true,
            )
            Box(Modifier.align(Alignment.TopEnd).padding(9.dp)) {
                Glyph(I.OpenInFull, "Buka peta", card) { v.push(Screen.MAP, t.id, compare) }
            }
        }
        if (valid) {
            Panel {
                Metrics(
                    "Jarak" to km(s.distance),
                    "Naik" to meters(s.up),
                    "Turun" to meters(s.down),
                )
                ItineraryPanel(t)
                ElevationChart(t.points, inspect = { at -> v.push(Screen.MAP, id = t.id, at = at) })
                Sub("${s.segments} segmen • ${t.points.size} titik jalur • ${t.pins.size} waypoint")
                if (s.duration > 0) Sub("Waktu rekaman • " + clock(s.duration))
                if (s.segments > 1)
                    Note(
                        "Segmen terputus ditampilkan apa adanya. Periksa celah rute sebelum mengikutinya.",
                        true,
                    )
                if (t.points.any { it.ele == null })
                    Note(
                        "Ada ketinggian yang tidak diketahui. Total naik dan turun dapat kurang lengkap.",
                        true,
                    )
            }
            Action("Ikuti jalur", I.Navigation, orange = true) {
                if (data.current != null) v.root(Screen.TRACK) else v.push(Screen.PREP, extra = id)
            }
            Action("Buat rencana dari jalur", I.EventNote, alt = true) {
                v.push(Screen.EDIT_PLAN, extra = "trail:$id")
            }
            Action("Jalur di medan 3D", I.Terrain, alt = true) {
                v.push(Screen.TERRAIN, id = t.id, extra = t.name)
            }
            if (others.isNotEmpty())
                Panel {
                    Pick(
                        "Bandingkan jalur",
                        other?.name ?: "Pilih pembanding",
                        listOf("Tanpa pembanding") + others.map { it.name },
                    ) { i ->
                        compare = others.getOrNull(i - 1)?.id.orEmpty()
                    }
                    if (other != null) {
                        val otherStats = remember(other) { other.points.stats() }
                        Metrics(
                            "Jarak" to km(otherStats.distance),
                            "Naik" to meters(otherStats.up),
                            "Turun" to meters(otherStats.down),
                        )
                        Action("Bandingkan di peta", I.Layers, alt = true) {
                            v.push(Screen.MAP, t.id, compare)
                        }
                    }
                }
        }
        if (t.pins.isNotEmpty()) {
            Section("Waypoint")
            Panel {
                t.pins.take(30).forEach { p ->
                    Item(p.name, p.type + " • " + coords(p.at), I.Place, meters(p.at.ele)) {
                        v.push(Screen.MAP, id = t.id, extra = p.name, at = p.at)
                    }
                }
                if (t.pins.size > 30) Sub("Semua ${t.pins.size} titik terlihat di peta.")
            }
        }
        Panel {
            Item("Catatan", t.note.ifBlank { "Tambah keterangan" }, I.EditNote) { editNote = true }
            if (valid)
                Item("Balik arah", "Simpan salinan dengan urutan terbalik", I.SwapVert) {
                    val r =
                        t.copy(
                            id = uid(),
                            name = t.name + " • balik",
                            points = reversePath(t.points),
                            pins = t.pins.reversed(),
                            imported = now(),
                            starred = false,
                        )
                    db.save(r)
                    v.replace(Screen.ROUTE, r.id)
                }
            Item("Ekspor GPX", "Termasuk waypoint", I.FileDownload) {
                v.export(t.name + ".gpx") { Gpx.write(t, it) }
            }
        }
        if (data.current?.trail != id)
            Link("Hapus jalur", bad) {
                v.ask(
                    "Hapus jalur?",
                    "Referensi jalur ini akan dilepas dari rencana dan laporan pendakian. Jejak aktual tetap tersedia.",
                ) {
                    db.change { l ->
                        l.copy(
                            trails = l.trails.filterNot { it.id == id },
                            plans = l.plans.map { if (it.trail == id) it.copy(trail = "") else it },
                            hikes = l.hikes.map { if (it.trail == id) it.copy(trail = "") else it },
                        )
                    }
                    v.back()
                }
            }
    }
    if (rename) AskText("Ganti nama", t.name, { rename = false }) { db.save(t.copy(name = it)) }
    if (editNote)
        AskText("Catatan jalur", t.note, { editNote = false }) { db.save(t.copy(note = it)) }
}

@Composable
fun RouteEditor(d: Destination) {
    val v = hub
    val db = repo
    var points by remember { mutableStateOf(v.draft) }
    var name by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<HaulaMap?>(null) }
    fun add(at: Geo) {
        points =
            points +
                at.copy(start = points.isEmpty(), ele = db.terrain?.elevation(at), estimated = true)
        v.draft = points
    }
    fun finish() {
        v.draft = emptyList()
        v.back()
    }
    BackHandler {
        if (points.isEmpty()) finish()
        else
            v.ask("Tinggalkan sketsa?", "Titik yang belum disimpan akan hilang.", "Keluar") {
                finish()
            }
    }
    Column {
        Top(
            "Gambar jalur",
            action = {
                Glyph(I.Undo, "Batalkan titik terakhir") {
                    points = points.dropLast(1)
                    v.draft = points
                }
            },
        )
        Box(Modifier.weight(1f)) {
            MapSurface(
                Scene(lib.profile, reference = points),
                Modifier.fillMaxSize(),
                d.at ?: v.mapCenter,
                v.mapZoom,
                tap = { add(it) },
                hold = { add(it) },
                ready = { map = it },
            )
            Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                Tag("Ketuk untuk menandai titik", Deep, Lime)
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = gap) {
            Sub(
                "Garis lurus antartitik, tanpa validasi jalur. Periksa medan sebelum digunakan.",
                color = warn,
            )
            Action("Simpan " + km(points.stats().distance), I.Check, enabled = points.size >= 2) {
                name = true
            }
        }
    }
    if (name)
        AskText("Nama sketsa", close = { name = false }) { title ->
            val t =
                Trail(
                    title,
                    points,
                    note = "Sketsa manual. Garis antartitik belum divalidasi terhadap medan.",
                )
            db.save(t)
            v.draft = emptyList()
            v.replace(Screen.ROUTE, t.id)
        }
}

@Composable
fun PinEditor(d: Destination) {
    val v = hub
    val db = repo
    val pin = lib.pins.find { it.id == d.id }
    val point = pin?.at ?: d.at ?: return
    val clipboard = LocalClipboardManager.current
    val elevation = remember(point) { point.ele ?: db.terrain?.elevation(point) }
    var name by rememberSaveable { mutableStateOf(pin?.name ?: d.extra) }
    var note by rememberSaveable { mutableStateOf(pin?.note.orEmpty()) }
    var type by rememberSaveable {
        mutableStateOf(pin?.type ?: d.id.takeIf { it in pinTypes } ?: "Penanda")
    }
    var photo by rememberSaveable { mutableStateOf(pin?.photo.orEmpty()) }
    val current = lib.current
    Page(if (pin == null) "Tandai lokasi" else "Titik saya") {
        Panel {
            Item(
                coords(point),
                meters(elevation) +
                    if (point.ele == null && elevation != null) " • estimasi" else "",
                I.ContentCopy,
            ) {
                clipboard.setText(AnnotatedString(coords(point)))
                v.message = "Koordinat disalin"
            }
            Field("Nama titik", name) { name = it }
            Pick("Jenis", type, pinTypes) { type = pinTypes[it] }
            Field("Catatan", note, multi = true) { note = it }
            PhotoPicker(photo) { photo = it }
        }
        fun save(): Pin {
            val saved =
                (pin
                        ?: Pin(
                            name,
                            point.copy(
                                ele = elevation,
                                estimated = point.estimated || point.ele == null,
                            ),
                            hike = current?.id.orEmpty(),
                        ))
                    .copy(name = name.ifBlank { type }, note = note, type = type, photo = photo)
            db.save(saved)
            return saved
        }
        Action("Simpan titik", I.Place) {
            save()
            v.back()
            v.message = "Penanda tersimpan"
        }
        if (current != null)
            Action("Jadikan arah tujuan", I.Explore, alt = true) {
                val saved = save()
                db.updateHike(current.id) { it.copy(targetPin = saved.id) }
                v.root(Screen.TRACK)
            }
        if (pin != null) {
            Action("Buka di peta", I.Map, alt = true) {
                v.push(Screen.MAP, extra = pin.name, at = pin.at)
            }
            Link("Hapus titik", bad) {
                v.ask("Hapus penanda?", pin.name) {
                    db.change { l -> l.copy(pins = l.pins.filterNot { it.id == pin.id }) }
                    v.back()
                }
            }
        }
    }
}

@Composable
fun PinLibrary() {
    val v = hub
    var q by rememberSaveable { mutableStateOf("") }
    val pins =
        lib.pins
            .sortedByDescending { it.added }
            .filter { (it.name + " " + it.type).contains(q, true) }
    Page("Titik saya") {
        Field("Cari penanda", q) { q = it }
        if (pins.isEmpty())
            Note(
                "Tekan lama di peta untuk menandai pos, sumber air, area kemah atau lokasi penting lainnya."
            )
        pins.forEach { p ->
            Panel {
                Item(p.name, p.type + " • " + coords(p.at), I.Place, meters(p.at.ele)) {
                    v.push(Screen.PIN, p.id)
                }
            }
        }
    }
}
