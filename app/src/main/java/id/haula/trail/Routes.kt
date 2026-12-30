package id.haula.trail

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
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val routes = remember(data.trails, q, favorite, sort) {
        val term = q.trim()
        val matches = data.trails.filter { t ->
            (!favorite || t.starred) && (t.name.contains(term, true) || t.note.contains(term, true) ||
                t.pins.any { it.name.contains(term, true) })
        }
        when (sort) {
            1 -> matches.sortedBy { it.name.lowercase() }
            2 -> matches.sortedByDescending { it.pins.size }
            else -> matches.sortedByDescending { it.imported }
        }
    }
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                Choices(listOf("Semua", "Favorit"), if (favorite) 1 else 0) { favorite = it == 1 }
                            }
                            val labels = listOf("Terbaru", "Nama", "Banyak pos")
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                Link(labels[sort]) { menu = true }
                                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                    labels.forEachIndexed { i, name ->
                                        DropdownMenuItem(text = { Txt(name) }, onClick = { sort = i; menu = false })
                                    }
                                }
                            }
                        }
                        if (routes.isEmpty()) Sub("Jalur, catatan, atau nama pos tidak ditemukan.")
                    }
                }
            items(routes, key = { it.id }) { t ->
                val index by rememberRouteIndex(t.points)
                val stats = index?.totals
                Panel(click = { v.push(Screen.ROUTE, t.id) }) {
                    Item(
                        t.name,
                        dateText(t.imported) + " • ${t.pins.size} titik",
                        if (t.starred) I.Star else I.Route,
                        stats?.let { km(it.distance) }.orEmpty(),
                    )
                    if (t.points.size > 1 && stats != null) {
                        index?.let { RouteSparkline(it) }
                        Metrics(
                            "Naik" to meters(stats.up.takeIf { index?.verticalKnown == true }),
                            "Turun" to meters(stats.down.takeIf { index?.verticalKnown == true }),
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
        if (valid && v.dest.tool=="B17") PrivateExport(t.points)
        RouteOverview(t, fit, other)
        if (valid) {
            Action("Ikuti jalur", I.Navigation, orange = true) {
                if (data.current != null) v.root(Screen.TRACK) else v.push(Screen.PREP, extra = id)
            }
            if (v.dest.tool=="N02") WaterPanel(t)
            AlongRoutePanel(t)
            RouteReview(t)
            SurveyPanel(t)
            SegmentForecast(t)
            if (v.dest.tool!="N02") WaterPanel(t)
            Action("Buat rencana dari jalur", I.EventNote, alt = true) {
                v.push(Screen.EDIT_PLAN, extra = "trail:$id")
            }
            OrbitLink("Jalur di Bumi",t.id,t.points)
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
                        val otherIndex by rememberRouteIndex(other.points)
                        val otherStats = otherIndex?.totals
                        if (otherStats != null) {
                            Metrics(
                                "Jarak" to km(otherStats.distance),
                                "Naik" to meters(otherStats.up),
                                "Turun" to meters(otherStats.down),
                            )
                        }
                        RouteComparison(t,other,others)
                        Action("Bandingkan di peta", I.Layers, alt = true) {
                            v.push(Screen.MAP, t.id, compare)
                        }
                    }
                }
        }
        if (t.pins.isNotEmpty()) {
            Section("Waypoint")
            Panel {
                var search by rememberSaveable { mutableStateOf("") }
                var cap by rememberSaveable { mutableIntStateOf(30) }
                if (t.pins.size > 8) Field("Cari nama atau jenis pos", search) { search = it; cap = 30 }
                val matches = remember(t.pins, search) {
                    t.pins.filter { it.name.contains(search, true) || it.type.contains(search, true) }
                }
                if (matches.isEmpty()) Sub("Tidak ada pos yang cocok.")
                matches.take(cap).forEach { p ->
                    Item(p.name, p.type + " • " + coords(p.at), I.Place, meters(p.at.ele)) {
                        v.push(Screen.MAP, id = t.id, extra = p.name, at = p.at)
                    }
                }
                if (matches.size > cap) Link("Lihat pos lainnya • ${matches.size - cap} tersisa") { cap += 30 }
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
            if (valid && v.dest.tool!="B17") PrivateExport(t.points)
            Item("Ekspor GPX", "Termasuk waypoint", I.FileDownload) {
                v.export(t.name + ".gpx") { Gpx.write(t, it) }
            }
        }
        if (data.current?.trail != id && data.current?.escapeTrail != id)
            Link("Hapus jalur", bad) {
                v.ask(
                    "Hapus jalur?",
                    "Referensi jalur ini akan dilepas dari rencana dan laporan pendakian. Jejak aktual tetap tersedia.",
                ) {
                    db.change { l ->
                        l.copy(
                            trails = l.trails.filterNot { it.id == id },
                            plans = l.plans.map { it.copy(trail=it.trail.takeUnless { key-> key==id }.orEmpty(),escapeTrail=it.escapeTrail.takeUnless { key-> key==id }.orEmpty()) },
                            hikes = l.hikes.map { it.copy(trail=it.trail.takeUnless { key-> key==id }.orEmpty(),escapeTrail=it.escapeTrail.takeUnless { key-> key==id }.orEmpty(),usingExit=it.usingExit && it.escapeTrail!=id) },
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
    var group by rememberSaveable { mutableStateOf(pin?.group.orEmpty()) }
    var visits by draftState { pin?.visits.orEmpty() }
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
            Item("Plus Code • " + plusCode(point),"Salin kode lokasi",I.ContentCopy) {
                clipboard.setText(AnnotatedString(plusCode(point)))
                v.message = "Plus Code disalin"
            }
            Field("Gunung atau kelompok",group,hint="Misalnya Lawu") { group=it.take(60) }
            if (type=="Sinyal seluler") {
                val stamp=point.time.takeIf { it>0 } ?: pin?.added
                if (stamp!=null) Sub("Dicatat • "+dateText(stamp,"d MMM yyyy HH:mm z"))
                Sub("Tandai hanya jika kamu memeriksa sendiri. Cakupan bisa berubah.")
            }
            Field("Catatan", note, multi = true) { note = it }
            VisitEditor(type,visits) { visits=it }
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
                    .copy(name = name.ifBlank { type }, note = note, type = type, photo = photo,group=group.trim(),visits=visits)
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
                db.updateHike(current.id) { it.copy(targetPin = saved.id,pinRadius=0,repeatPin=false,pinExited=false,alerts=it.alerts-("target:"+saved.id)) }
                v.root(Screen.TRACK)
            }
        if (pin != null) {
            Action("Buka di peta", I.Map, alt = true) {
                v.push(Screen.MAP, extra = pin.name, at = pin.at)
            }
            Link("Hapus titik", bad) {
                v.ask("Hapus penanda?", pin.name) {
                    db.change { l -> l.copy(pins = l.pins.filterNot { it.id == pin.id },hikes=l.hikes.map { if (it.targetPin==pin.id) it.copy(targetPin="",pinRadius=0,repeatPin=false,pinExited=false) else it }) }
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
    val source=lib.pins
    var group by rememberSaveable { mutableStateOf("") }
    val groups=remember(source) { listOf("")+source.map { it.group }.filter { it.isNotBlank() }.distinct().sorted() }
    val chosen=group.takeIf { it in groups }.orEmpty()
    val pins = remember(source,chosen,q) {
        source.sortedByDescending { it.added }.filter {
            (chosen.isEmpty() || it.group==chosen) && (it.name+" "+it.type+" "+it.group+" "+it.note).contains(q,true)
        }
    }
    Page("Titik saya") {
        Field("Cari penanda", q) { q = it }
        if (groups.size>1) Choices(groups.map { it.ifBlank { "Semua" } },groups.indexOf(chosen)) { group=groups[it] }
        if (pins.isEmpty() && source.isNotEmpty()) Sub("Tidak ada penanda yang cocok.")
        else if (pins.isEmpty())
            Note(
                "Tekan lama di peta untuk menandai pos, sumber air, area kemah atau lokasi penting lainnya."
            )
        pins.forEach { p ->
            Panel {
                val observed=if (p.type=="Sinyal seluler") dateText(p.at.time.takeIf { it>0 } ?: p.added,"d MMM yyyy HH:mm z") else ""
                Item(p.name, listOf(p.group,p.type,observed,coords(p.at)).filter { it.isNotBlank() }.joinToString(" • "), I.Place, meters(p.at.ele)) {
                    v.push(Screen.PIN, p.id)
                }
            }
        }
    }
}
