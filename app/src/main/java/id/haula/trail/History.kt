package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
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
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.io.OutputStream
import kotlin.math.*
import kotlinx.coroutines.*

/** Keep the original eight columns and full precision. Signed numeric values,
 * especially latitudes south of the equator, must round-trip as numbers.
 * Text still goes through the same spreadsheet safety rules as gear export. */
internal fun writeGpsCsv(rows:List<Sample>,stream:OutputStream) {
    val w=stream.bufferedWriter()
    w.appendLine("UTC,Latitude,Longitude,Raw altitude,Accuracy,Speed,Rejected,Segment")
    for(r in rows) {
        val values=listOf(java.time.Instant.ofEpochMilli(r.time),r.lat,r.lon,r.rawAltitude ?: "",
            r.accuracy,r.speed ?: "",r.reason,r.start)
        w.appendLine(values.joinToString(",") { cell ->
            if(cell is Double && cell.isFinite()) "\"$cell\"" else csv(cell)
        })
    }
    w.flush()
}

@Composable
fun HistoryCard(h: Hike) {
    val v = hub
    Panel(click = { v.push(Screen.REPORT, h.id) }) {
        Item(
            h.name,
            dateText(h.started, "d MMM yyyy • HH:mm"),
            if (h.favorite) I.Star else I.Hiking,
            if (h.rating > 0) "★ ${h.rating}" else "",
        )
        Metrics("Jarak" to km(h.length), "Durasi" to clock(h.activeTime), "Naik" to meters(h.up))
        if (h.journal != "") Txt(h.journal, 13, muted, lines = 2)
    }
}

@Composable
fun History() {
    val v = hub
    val h = lib.history
    var q by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val results=remember(q,tab,h) {
        h.filter { (it.name+" "+it.journal).contains(q.trim(),true) && when(tab) {
            1 -> it.favorite
            2 -> it.journal.isNotBlank()
            else -> true
        } }
    }
    Column {
        Top(
            "Riwayat & jurnal",
            action = { Glyph(I.BarChart, "Statistik", card) { v.push(Screen.STATS) } },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = gap,
        ) {
            if (h.isEmpty())
                item {
                    Empty(
                        "Belum ada rekaman",
                        "Setelah mendaki, simpan perjalanan untuk menambahkan foto dan evaluasi.",
                        I.Hiking,
                        "Mulai perjalanan",
                    ) {
                        v.root(Screen.TRACK)
                    }
                }
            else {
                item { Field("Cari perjalanan atau catatan", q) { q = it } }
                item { Choices(listOf("Semua", "Favorit", "Ada jurnal"), tab) { tab = it } }
                if (results.isEmpty()) item {
                    Panel {
                        Sub(when {
                            q.isNotBlank() -> "Tidak ada perjalanan atau catatan yang cocok."
                            tab==1 -> "Belum ada perjalanan favorit."
                            else -> "Belum ada jurnal perjalanan."
                        })
                        Link("Tampilkan semua") { q=""; tab=0 }
                    }
                } else if (tab!=0 || q.isNotBlank()) item {
                    Sub("${results.size} perjalanan • "+km(results.sumOf { it.length })+" • "+clock(results.sumOf { it.activeTime }))
                }
                items(results, key = { it.id }) {
                    HistoryCard(it)
                }
            }
        }
    }
}

@Composable
fun Report(id: String) {
    val v = hub
    val db = repo
    val data = lib
    val h = data.hikes.find { it.id == id } ?: return
    val pins = data.pins.filter { it.hike == id }
    val track = data.trail(h.trail)
    val plan = data.plan(h.plan)
    var samples by remember(id) { mutableStateOf<List<Sample>?>(null) }
    LaunchedEffect(id) { samples = db.points(id, true) }
    val pts = remember(samples) { samples.orEmpty().filter { it.reason == "" }.map { it.geo() } }
    val stats = remember(pts) { pts.stats() }
    var raw by rememberSaveable { mutableStateOf(false) }
    val filtered =
        remember(samples, raw, pts) {
            if (!raw) pts else samples.orEmpty().map { it.geo().copy(ele = it.rawAltitude) }
        }
    val fit = remember(filtered, track) { filtered + track?.points.orEmpty() }
    Page(
        "Laporan",
        action = {
            Glyph(if (h.favorite) I.Star else I.StarBorder, "Favorit", card) {
                db.save(h.copy(favorite = !h.favorite))
            }
        },
    ) {
        Title(h.name)
        val insight = v.dest.tool in setOf("P04","P07","B02","B19","F06")
        if (insight) samples?.let { ReportInsights(h,it,pts,track,pins) }
        if (v.dest.tool=="B22") ShoePicker(h)
        if (v.dest.tool=="B17" && pts.size>=2) PrivateExport(pts)
        Sub(dateText(h.started, "EEEE, d MMM yyyy • HH:mm") + " – " + dateText(h.end, "HH:mm"))
        if (samples == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (fit.isNotEmpty()) {
            key(raw) {
                Box(Modifier.height(237.dp).clip(round)) {
                    MapSurface(
                        Scene(
                            data.profile,
                            reference = track?.points.orEmpty(),
                            path = filtered,
                            pins = pins,
                        ),
                        Modifier.fillMaxSize(),
                        fit.first(),
                        13,
                        fit,
                        simple = true,
                    )
                    Box(Modifier.align(Alignment.TopEnd).padding(9.dp)) {
                        Glyph(I.OpenInFull, "Peta perjalanan", card) { v.push(Screen.MAP, id) }
                    }
                }
            }
            if (track != null) Sub("Oranye • GPX rencana    Hijau • Jejak rekaman")
        } else
            Note(
                "Tidak ada titik GPS yang lolos pemeriksaan. Kamu masih bisa menyimpan jurnal.",
                true,
            )
        Panel {
            Metrics(
                "Jarak" to km(h.length),
                "Waktu aktif" to clock(h.activeTime),
                "Total" to clock(h.end - h.started),
            )
            Line()
            Metrics(
                "Bergerak" to clock(h.moving),
                "Jeda / celah" to clock(h.end - h.started - h.moving),
                "Kecepatan" to
                    (if (h.moving > 0) num(h.length * 3600 / h.moving, 1) + " km/j" else "—"),
            )
            if(h.length>0 && h.end>h.started) {
                var expanded by rememberSaveable(h.id) { mutableStateOf(false) }
                Link(if(expanded) "Tutup rincian waktu" else "Rincian waktu dan laju") { expanded=!expanded }
                if(expanded) {
                    fun average(ms:Long)=if(ms>0L) num(h.length*3600.0/ms,1)+" km/j" else "—"
                    Metrics("Saat bergerak" to average(h.moving),"Saat aktif" to average(h.activeTime),
                        "Sejak mulai" to average(h.end-h.started))
                    Sub("Jarak dibagi waktu yang dipilih. Waktu aktif mengikuti pencatat. Waktu bergerak dihitung dari pasangan titik satu segmen dengan laju di atas 0,28 m/s.")
                    Sub("Jeda / celah adalah total dikurangi waktu bergerak. Angkanya juga mencakup gerak lambat dan waktu tanpa titik, sehingga belum tentu semuanya waktu istirahat.")
                }
            }
            Metrics("Naik" to meters(h.up), "Turun" to meters(h.down), "Tertinggi" to meters(h.top))
            if (h.plannedMeters > 0)
                Sub("Rencana ${km(h.plannedMeters)} • Selisih ${km(h.length-h.plannedMeters)}")
            PlanReview(h)
            if (h.startBattery > 0 && h.endBattery >= 0)
                Sub("Baterai ${h.startBattery}% → ${h.endBattery}%")
            if (h.load > 0) Sub("Bawaan yang ditandai • " + mass(h.load))
            if (plan != null)
                Item("Biaya saya", trailing = money(plan.totalCost)) {
                    v.push(Screen.COSTS, plan.id)
                }
        }
        if (pts.isNotEmpty())
            Panel {
                ElevationChart(pts)
                ElevationChart(pts, speed = true)
                Sub(
                    "${stats.segments} segmen • ${pts.size} titik • ${samples.orEmpty().size-pts.size} bacaan disaring"
                )
                SwitchRow(
                    "Lihat titik mentah di peta",
                    raw,
                    "Termasuk bacaan yang tidak digunakan untuk statistik.",
                ) {
                    raw = it
                }
            }
        if (samples!=null) SavedCheck(h,pts)
        if (!insight) samples?.let { ReportInsights(h,it,pts,track,pins) }
        if (v.dest.tool!="B22") ShoePicker(h)
        Section("Jurnal & evaluasi", if (h.journal.isNotBlank()) "Edit" else "Tulis") {
            v.push(Screen.JOURNAL, id)
        }
        Panel {
            if (h.rating > 0) Txt("★".repeat(h.rating), 16, warn, bold)
            if (h.reached) Tag("Puncak dicapai")
            if (h.photos.isNotEmpty())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = gap) {
                    h.photos.forEach { LocalPhoto(it, Modifier.size(180.dp), 600) }
                }
            if (h.weather != "") Sub("Cuaca • " + h.weather)
            if (h.surface != "") Sub("Kondisi jalur • " + h.surface)
            if (h.journal != "") Txt(h.journal)
            if (h.forgotten.isNotEmpty()) Sub("Terlupa • "+h.forgotten.joinToString())
            if (h.feedback.isNotEmpty()) h.packed.forEach {g-> h.feedback[g.id]?.let {Sub(g.name+" • "+it)} }
            if (h.consumed.isNotEmpty()) Sub("Berat sesuai sisa tercatat • "+mass(h.leftGrams))
            if (h.next != "") Sub("Untuk selanjutnya • " + h.next)
            if (h.packed.isNotEmpty())
                Sub("${h.used.size} dari ${h.packed.size} barang ditandai dipakai")
            Action("Evaluasi barang & stok", I.Backpack, alt = true) { v.push(Screen.JOURNAL, id) }
        }
        if (pins.isNotEmpty())
            Panel {
                Cap("Titik perjalanan")
                pins.forEach { p -> Item(p.name, p.type, I.Place) { v.push(Screen.PIN, p.id) } }
            }
        if (samples != null && (pts.isNotEmpty() || pins.isNotEmpty())) {
            if (pts.size>=2) {
                Action("Jelajahi rekaman", I.ShowChart, alt = true) { v.push(Screen.EXPLORE, h.id, "rekaman") }
                Action("Putar ulang jejak", I.PlayArrow) { v.push(Screen.REPLAY,h.id) }
                OrbitLink("Jejak di Bumi",h.id,pts)
                Action("Lihat rekaman 3D",I.Terrain,alt=true) { v.push(Screen.TERRAIN,h.id,"history") }
            }
            Section("Ekspor lokal")
            Action("Simpan GPX", I.FileDownload) {
                v.export(h.name + ".gpx") { Gpx.write(Trail(h.name, pts, pins), it) }
            }
            if (v.dest.tool!="B17" && pts.size >= 2) PrivateExport(pts)
            Action("Simpan kartu perjalanan PNG", I.Image, alt = true) {
                v.export(h.name + ".png") { drawSummary(h, pts, it) }
            }
        }
        val rows=samples
        if (!rows.isNullOrEmpty()) {
            if(pts.isEmpty() && pins.isEmpty()) {
                Section("Ekspor lokal")
                Sub("Semua bacaan tersaring. CSV memuat alasan untuk tiap bacaan. Tidak ada jalur GPX yang bisa disimpan.")
            }
            Action("Ekspor data GPS mentah CSV", I.Description, alt = true) {
                v.export(h.name + "-GPS.csv") { stream -> writeGpsCsv(rows,stream) }
            }
            Sub("CSV berisi koordinat dan waktu asli, termasuk bacaan yang disaring.")
        }
        Link("Hapus rekaman", bad) {
            v.ask(
                "Hapus rekaman?",
                "Titik GPS dan jurnal ini akan dihapus dari riwayat. Inventaris dan stok tetap.",
            ) {
                db.change { it.copy(hikes = it.hikes.filterNot { old -> old.id == id }) }
                v.back()
            }
        }
    }
}

@Composable
fun Journal(id: String) {
    val v = hub
    val db = repo
    val entry = lib.hikes.find { it.id == id } ?: return
    var h by draftState { entry }
    val available = lib.gear
    val editable = h.packed.filter { it.consumable && available.any { g -> g.id == it.id } }
    Page("Jurnal pendakian") {
        Panel {
            Field("Judul", h.name) { h = h.copy(name = it) }
            Choices(listOf("Tanpa nilai", "1 ★", "2 ★", "3 ★", "4 ★", "5 ★"), h.rating) {
                h = h.copy(rating = it)
            }
            SwitchRow("Mencapai puncak", h.reached) { h = h.copy(reached = it) }
            Field("Cuaca aktual", h.weather) { h = h.copy(weather = it) }
            Field("Kondisi jalur", h.surface) { h = h.copy(surface = it) }
            Field("Cerita perjalanan", h.journal, multi = true) { h = h.copy(journal = it) }
            Field("Evaluasi untuk pendakian berikutnya", h.next, multi = true) {
                h = h.copy(next = it)
            }
            h.photos.forEach { file ->
                Box(Modifier.fillMaxWidth()) {
                    LocalPhoto(file, Modifier.fillMaxWidth().height(210.dp), 1000)
                    Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                        Glyph(I.Close, "Lepas foto") { h = h.copy(photos = h.photos - file) }
                    }
                }
            }
            Action("Tambahkan foto", I.AddPhotoAlternate, alt = true) {
                v.image { h = h.copy(photos = h.photos + it) }
            }
        }
        GearNotes(h) {h=it}
        if (h.packed.isNotEmpty())
            Panel {
                Cap("Barang yang dipakai")
                h.packed.forEach { g ->
                    CheckRow(g.name, g.id in h.used, mass(g.grams)) { on ->
                        h = h.copy(used = if (on) h.used + g.id else h.used - g.id)
                    }
                }
            }
        if (editable.isNotEmpty())
            Panel {
                Cap("Jumlah yang habis")
                if (h.stockApplied) Note("Stok sudah diperbarui untuk pendakian ini.")
                editable.forEach { g ->
                    val unit = g.unit.ifBlank { available.first { it.id == g.id }.unit }
                    if (h.stockApplied) Sub("${g.name} • ${num(h.consumed[g.id] ?: 0.0)} $unit")
                    else {
                        var qty by rememberSaveable {
                            mutableStateOf(h.consumed[g.id]?.input().orEmpty())
                        }
                        Field(
                            g.name + " • hingga " + num(g.qty) + " " + unit,
                            qty,
                            number = true,
                        ) { q ->
                            qty = q
                            h = h.copy(consumed = h.consumed + (g.id to q.dec()))
                        }
                    }
                }
                if (!h.stockApplied)
                    Action(
                        "Konfirmasi pemakaian stok",
                        I.DoneAll,
                        alt = true,
                        enabled = h.consumed.values.any { it > 0 },
                    ) {
                        if (
                            h.consumed.any { (id, qty) ->
                                qty > 0 && available.find { it.id == id }?.let { h.stockDebit(it) } == null
                            }
                        )
                            v.message = "Periksa jumlah, satuan, dan stok barang habis pakai."
                        else
                            v.ask(
                                "Perbarui stok inventaris?",
                                "Pemakaian ini hanya dapat dicatat satu kali.",
                                "Konfirmasi",
                            ) {
                                h = h.copy(used = h.used + h.consumed.filterValues { it > 0 }.keys)
                                db.applyStock(h)
                                val updated = db.data.hikes.firstOrNull { it.id == h.id }
                                if (updated?.stockApplied == true) {
                                    h = updated
                                    v.message = "Stok diperbarui"
                                } else v.message = "Belum tersimpan. Periksa kembali stok."
                            }
                    }
            }
        Action("Simpan jurnal", I.Check, enabled = h.name.isNotBlank()) {
            db.save(h)
            v.back()
        }
    }
}

private fun drawSummary(h: Hike, points: List<Geo>, output: OutputStream) {
    val bitmap = createBitmap(1080, 1350)
    val c = android.graphics.Canvas(bitmap)
    c.drawColor(0xff0d3d33.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    fun text(s: String, x: Float, y: Float, size: Float, color: Int = -1) {
        p.style = Paint.Style.FILL
        p.color = color
        p.textSize = size
        while (p.measureText(s) > 940 && p.textSize > 20) p.textSize -= 2
        c.drawText(s.take(p.breakText(s, true, 940f, null)), x, y, p)
    }
    val lime = 0xffdcf599.toInt()
    text("HAULA   /   JEJAK PENDAKIAN", 68f, 110f, 32f, lime)
    text(h.name, 68f, 235f, 76f)
    text(dateText(h.started, "EEEE, d MMMM yyyy"), 68f, 304f, 34f)
    if (points.isNotEmpty()) {
        val minLat = points.minOf { it.lat }
        val minLon = points.minOf { it.lon }
        val factor = cos(minLat * RAD)
        val dy = points.maxOf { it.lat } - minLat
        val dx = (points.maxOf { it.lon } - minLon) * factor
        val scale = min(820 / max(dx, .00001), 560 / max(dy, .00001))
        p.color = 0xff174e42.toInt()
        p.style = Paint.Style.FILL
        c.drawRoundRect(66f,350f,1014f,1020f,48f,48f,p)
        val path = android.graphics.Path()
        points.forEachIndexed { i, a ->
            val x = (540 + ((a.lon - minLon) * factor - dx * .5) * scale).toFloat()
            val y = (686 - (a.lat - minLat - dy * .5) * scale).toFloat()
            if (a.start || i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        p.color = 0xffff8c4c.toInt()
        p.strokeWidth = 10f
        p.strokeJoin = Paint.Join.ROUND
        p.style = Paint.Style.STROKE
        c.drawPath(path, p)
        listOf(points.first(),points.last()).forEachIndexed { i,a ->
            val x = (540 + ((a.lon-minLon)*factor-dx*.5)*scale).toFloat()
            val y = (686 - (a.lat-minLat-dy*.5)*scale).toFloat()
            p.style = Paint.Style.FILL
            p.color = -1
            c.drawCircle(x,y,18f,p)
            p.color = if (i==0) 0xff168766.toInt() else 0xffdf5a16.toInt()
            c.drawCircle(x,y,12f,p)
        }
    }
    listOf("JARAK" to km(h.length), "DURASI" to clock(h.activeTime), "NAIK" to meters(h.up))
        .forEachIndexed { i, (key, value) ->
            val x = 68f + i * 325f
            text(key, x, 1112f, 26f, lime)
            text(value, x, 1195f, 50f)
        }
    text("TERTINGGI   " + meters(h.top) + "      /      TURUN   " + meters(h.down) + "      /      " + dateText(h.started, "yyyy"), 68f, 1292f, 23f, lime)
    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
    bitmap.recycle()
}
