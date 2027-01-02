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

@Composable
internal fun ProfilePanel(
    sourceId: String, route: RouteIndex, player: RoutePlayer, stops: List<Milestone>, from: Double, part: RoutePart?,
    section: List<Geo>, play: () -> Unit, pick: (RouteSample) -> Unit,
    begin: () -> Unit, end: () -> Unit, clear: () -> Unit, save: () -> Unit,
) {
    val v = hub
    val sample = player.readout
    val p = sample.at
    val playing = player.playing
    val markers = remember(stops, part) { profileStops(stops, part) }
    val scoped by rememberRouteIndex(section)
    val zoom = scoped?.takeIf { it.points === section && it.distance > 0 && part != null }
    if (part != null && part.length > 0 && zoom == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val chart = zoom ?: route
    val plotted = if (zoom == null || part == null) sample else zoom.at(sample.along-part.start.along)
    fun select(q: RouteSample) {
        if (part == null) pick(q)
        else if (zoom == null) pick(part.start)
        else pick(when (q.index) {
            0.0 -> part.start
            chart.last -> part.end
            else -> route.at(part.start.along + q.along,part.start.segment)
        })
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (part != null) Sub("Profil ruas • ${km(part.start.along)} – ${km(part.end.along)} dari awal")
        val progress=player.position()
        Metrics((if (player.range()==null) "Sisa jalur" else "Sisa ruas") to km(progress.remaining),
            "Naik tersisa" to meters(progress.gainLeft),
            "Lereng lokal" to percentGrade(progress.slope))
        fun seeStop(stop: Milestone) = pick(route.at(stop.along, stop.leg))
        RouteChart(chart, plotted, 92, player.head, part?.start?.along ?: 0.0, markers,
            ::seeStop, player, ::select)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val separate = maxWidth < 352.dp
            Column {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (chart.distance > 0) {
                        Glyph(if (playing) I.Pause else I.PlayArrow, if (playing) "Jeda simulasi" else "Simulasikan jalur",
                            accent, MaterialTheme.colorScheme.onPrimary, sz = 48, click = play)
                        if (!separate) SpeedButton(player)
                    }
                    Glyph(I.SkipPrevious, "Awal jalur") { select(chart.point(0.0)) }
                    if (chart.highest >= 0) {
                        Glyph(I.TrendingDown, "Titik terendah") { select(chart.point(chart.lowest.toDouble())) }
                        Glyph(I.TrendingUp, "Titik tertinggi") { select(chart.point(chart.highest.toDouble())) }
                    }
                    Glyph(I.SkipNext, "Akhir jalur") { select(chart.point(chart.last)) }
                    Glyph(I.MyLocation, "Pusatkan titik terpilih") {
                        if (playing) player.follow() else pick(player.head.value)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (separate && chart.distance > 0) SpeedButton(player)
                    Sub(when {
                        chart.distance <= 0 -> "Tidak ada jarak untuk disimulasikan."
                        playing && !player.following -> "Kamera bebas • ketuk Ikuti untuk kembali."
                        playing -> "Kamera mengikuti jalur • geser untuk melihat sekitar."
                        else -> "Geser peta, cubit untuk zoom, putar dengan dua jari."
                    })
                }
            }
        }
        if (markers.isNotEmpty()) LazyRow(horizontalArrangement = tight) {
            items(markers) { stop ->
                val current = sample.segment == stop.leg && abs(stop.along - sample.along) < .5
                Row(Modifier.clip(pill).background(if (current) accent else soft)
                    .clickable { seeStop(stop) }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                    val color = if (current) MaterialTheme.colorScheme.onPrimary else accent
                    Ic(I.Place, color, 16)
                    Txt(stop.pin.name.take(28) + " · " + km(stop.along), 12, color, bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
            Action("Tandai", I.Place, Modifier.weight(1f), alt = true) {
                player.stop()
                val now = player.head.value
                v.push(Screen.PIN, extra = "Jalur • " + km(now.along), at = now.at)
            }
            if (part == null) Action(if (from >= 0) "Akhiri ruas" else "Awali ruas",
                I.ContentCut, Modifier.weight(1.25f), click = if (from >= 0) end else begin)
            else Action("Simpan ruas", I.Check, Modifier.weight(1.25f), enabled = part.length > 0, click = save)
        }
        if (from >= 0) {
            if (part == null) Sub("Mulai di ${km(route.point(from).along)}. Geser grafik ke titik kedua.")
            else {
                Sub("Ruas biru • ${km(part.start.along)} – ${km(part.end.along)}")
                Metrics("Jarak" to km(part.length), "Naik" to meters(part.gain.takeIf { chart.verticalKnown }), "Turun" to meters(part.loss.takeIf { chart.verticalKnown }))
            }
            Link("Batalkan pilihan ruas", click = clear)
        }
        Line()
        val dir = progress.direction?.let { num(it,0)+"°" } ?: "—"
        Cap("Segmen ${sample.segment+1} dari ${route.segments}")
        Txt(coords(p), 15, ink, bold)
        DensityNote(p)
        Metrics("Arah jalur" to dir, "Sudah naik" to meters(progress.climbed), "Sudah turun" to meters(progress.descended))
        if (p.time > 0) Sub("Waktu titik • " + dateText(p.time, "d MMM yyyy • HH:mm:ss") + " (jam HP)")
        Sub("Ketuk garis di peta untuk memilih posisi. Lereng dihitung hingga 30 m di tiap sisi. Angka di antara titik GPX adalah perkiraan.")
        if (route.segments > 1) Note("GPX terputus. Jarak dan waktu di celah tidak dihitung.", true)
        if (route.totals.hasEstimate) Sub("Sebagian elevasi berasal dari perkiraan medan.")
        Item("Alat di titik ini", "Puncak, arah dan cahaya", I.Explore) {
            player.stop()
            v.push(Screen.FIELD,"route",at = player.head.value.at)
        }
        Item("Medan 3D di titik ini", "Buka di koordinat terpilih", I.Terrain) {
            player.stop()
            v.push(Screen.TERRAIN, id = sourceId, extra = "Titik jalur", at = player.head.value.at,
                routeCursor = player.head.value.index)
        }
    }
}

@Composable
private fun GradientSummary(index: RouteIndex) {
    val colors = if (card.luminance() < .4f) gradeNight else gradeColors
    val labels = listOf("Turun < −5%", "−5 s.d. <5%", "Naik 5–<15%", "Naik ≥15%", "Tak diketahui")
    var more by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = tight) {
        Row(Modifier.fillMaxWidth().height(10.dp).clip(pill)) {
            index.grades.forEachIndexed { i, n ->
                if (n > 0) Spacer(Modifier.fillMaxHeight().weight(n.toFloat())
                    .background(if (i == 4) edge else Color(colors[i])))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sub("${index.climbs.size} tanjakan  •  ${meters(index.totals.up.takeIf { index.verticalKnown })} total naik", Modifier.weight(1f))
            Link(if (more) "Tutup" else "Rincian lereng") { more = !more }
        }
        if (more) {
            index.grades.forEachIndexed { i, n ->
                if (n > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                    Spacer(Modifier.size(12.dp).background(if (i == 4) edge else Color(colors[i]), pill))
                    Sub(labels[i], Modifier.weight(1f))
                    Txt(km(n) + "  •  " + num(100*n/index.distance,1) + "%", 13, ink, bold)
                }
            }
            Sub("Persentase jarak per lereng antara dua titik GPX. Jarak yang sangat pendek dan elevasi kosong masuk kelompok tak diketahui.")
        }
    }
}

@Composable
internal fun SectionsPanel(
    route: RouteIndex, stops: List<Milestone>, climbs: Boolean, selected: RoutePart?, pick: (RoutePart) -> Unit,
    save: () -> Unit, profile: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    val rows = remember(route, step) { RouteSplits(route, intArrayOf(500,1000,5000,0).getOrElse(step) { 0 }) }
    val split by key(step,route,stops) {
        produceState<List<RoutePart>?>(null) {
            if (step >= 4 && !climbs) value = withContext(Dispatchers.Default) {
                route.automaticParts(stops,step == 5) { ensureActive() }
            }
        }
    }
    val auto = step >= 4 && !climbs
    val parts = split
    val count = when {
        climbs -> route.climbs.size
        auto -> parts?.size ?: 0
        else -> rows.count
    }
    Column(verticalArrangement = tight) {
        if (!climbs) Choices(listOf("500 m", "1 km", "5 km", "Segmen", "Antarpos", "Lereng"), step) { step = it }
        if (auto && parts == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
        key(step) {
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = tight) {
                item {
                    if (climbs) Column(verticalArrangement = tight) {
                        GradientSummary(route)
                        Sub("Kenaikan bersih ≥30 m sepanjang ≥100 m. Turun ≥12 m atau data terputus memisahkan tanjakan.")
                    }
                    else if (auto) Sub("$count ruas • " + if (step == 5) "Perubahan lereng yang bertahan sekitar 80 m atau lebih."
                        else "Batas di pos dekat jalur, awal dan akhir setiap segmen.")
                    else Sub("${if (rows.limited) "≥" else ""}$count ruas  •  Ketuk untuk memperbesar di peta")
                }
                if (count == 0) item { Note("Belum ada tanjakan yang terdeteksi dengan data elevasi ini.") }
                items(count) { n ->
                    val part = if (climbs) route.climbs[n] else parts?.get(n) ?: rows.part(n)
                    val on = part == selected
                    val leg = if (route.segments > 1) "S${part.start.segment + 1}   " else ""
                    Column(Modifier.fillMaxWidth().clip(small).background(if (on) soft else card)
                        .clickable { pick(part) }.padding(9.dp), verticalArrangement = tight) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                            Tag((n+1).toString(), if (on) white else accent, if (on) Pine else soft)
                            Txt(leg + km(part.start.along) + " – " + km(part.end.along), 13, ink, bold, Modifier.weight(1f))
                            Txt(percentGrade(part.grade), 13, if (on) accent else ink, bold)
                        }
                        val vertical = if (part.start.at.ele == null && part.end.at.ele == null &&
                            part.gain + part.loss == 0.0) "Elevasi —" else "↑ ${meters(part.gain)}   ↓ ${meters(part.loss)}"
                        Sub("$vertical   •   ${km(part.length)}" +
                            (part.elapsed?.let { "   •   " + clock(it) } ?: ""))
                        if (on) {
                            Sub("Elevasi awal ${meters(part.start.at.ele)}  •  akhir ${meters(part.end.at.ele)}")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                Link("Lihat profil", click = profile)
                                if (part.length > 0) Link("Simpan ruas", click = save)
                            }
                        }
                    }
                    Line()
                }
                if (rows.limited && !climbs && !auto) item { Note("Daftar dibatasi. Pilih Segmen untuk melihat jalur lengkap.", true) }
                item { Sub("Persen menunjukkan perubahan elevasi bersih per jarak. Waktu hanya tampil jika kedua titik memiliki catatan yang berurutan.") }
            }
        }
    }
}

@Composable
internal fun StopsPanel(route: RouteIndex, stops: List<Milestone>, sample: RouteSample, recorded: Boolean,
    bend: (RouteSample) -> Unit, reverse:Boolean=false, focus: (Milestone?) -> Unit) {
    val v = hub
    val db = repo
    val personal = lib.pins
    var source by rememberSaveable { mutableIntStateOf(0) }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var ahead by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf("") }
    val types = listOf("Semua jenis","Sumber air","Pos","Basecamp","Kemah","Shelter")
    val local by produceState<List<Milestone>?>(null, route, source, personal) {
        value = null
        if (source == 1 || source == 2) value = withContext(Dispatchers.Default) {
            val pins = if (source == 1) db.places.all else personal
            nearRoute(route.points,pins,500.0) { ensureActive() }
        }
    }
    val all = if (source == 0) stops else local
    val visible = remember(all,ahead,sample,source,type,reverse) {
        all.orEmpty().filter {
            (!ahead || (it.leg==sample.segment && (if(reverse) it.along<=sample.along+.01 else it.along+.01>=sample.along))) &&
                (source != 1 || type == 0 || it.pin.type == types[type])
        }.let { if(reverse) it.asReversed() else it }
    }
    Column(verticalArrangement = tight) {
        Choices(listOf(if (recorded) "Rekaman" else "GPX", "Peta", "Pribadi", "Belokan"),source) {
            source = it
            chosen = ""
            focus(null)
        }
        if (source == 3) {
            val bends by rememberBends(route)
            val list = bends?.let { data ->
                (if (ahead) data.filter { it.point.segment == sample.segment && (if(reverse) it.point.along<=sample.along+.01 else it.point.along>=sample.along-.01) } else data).let { if(reverse) it.asReversed() else it }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    SwitchRow("Di depan dalam segmen ini",ahead) { ahead = it }
                    Sub("Perubahan arah ≥55° pada garis GPX dalam ±20 m. Periksa persimpangan dan petunjuk setempat.",color = warn)
                }
                if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else if (list.isEmpty()) item { Sub("Tidak ada belokan yang memenuhi kriteria.") }
                else items(list) { corner ->
                    val p = corner.point
                    val info = "Segmen ${p.segment+1}  •  " + meters(p.at.ele)
                    Item((if(reverse) corner.copy(angle=-corner.angle).label else corner.label) + " " + num(abs(corner.angle),0) + "°",info,
                        I.Route, trailDistance(p.along),Modifier.background(if (p.index == sample.index) soft else card,small)) {
                        bend(p)
                    }
                }
            }
            return@Column
        }
        key(source,type,ahead) {
            LazyColumn(contentPadding = PaddingValues(bottom = 14.dp)) {
                if (source == 1) item { Choices(types,type) { type = it; chosen = ""; focus(null) } }
                item {
                    SwitchRow("Di depan dalam segmen ini",ahead) { ahead = it }
                    Sub("${visible.size} titik dalam ${if (source == 0) 100 else 500} m dari jalur. Jarak dihitung dari awal.")
                    if (source == 1) Sub("Akses dan ketersediaan air belum dikonfirmasi.",color = warn)
                }
                if (all == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else if (visible.isEmpty()) item {
                    Note(if (source == 0) "Belum ada pos yang cocok. Pilih Peta untuk lokasi sekitar."
                        else "Tidak ada titik yang cocok. Tekan lama di peta untuk membuat penanda.")
                }
                items(visible) { s ->
                    val on = s.pin.id == chosen && s.leg == sample.segment && abs(sample.along-s.along) < .1
                    val delta = if (s.leg == sample.segment) {
                        val d = if(reverse) sample.along-s.along else s.along - sample.along
                        if (abs(d) < 1.0) "Di titik terpilih" else trailDistance(abs(d)) +
                            if (d < 0) " di belakang" else " di depan"
                    } else "Segmen ${s.leg+1} dari ${route.segments}"
                    Column(Modifier.background(if (on) soft else card,small).padding(horizontal = 6.dp)) {
                        Item(s.pin.name, s.pin.type + "  •  " + delta, I.Place, trailDistance(s.along)) {
                            chosen = s.pin.id
                            focus(s)
                        }
                        if (on) {
                            Sub("${meters(s.offset)} dari garis • " + coords(s.pin.at))
                            if (source == 2 || recorded && source == 0)
                                Link("Buka titik saya") { v.push(Screen.PIN, s.pin.id) }
                            else Link("Salin ke titik saya") { v.push(Screen.PIN,s.pin.type,s.pin.name,s.pin.at) }
                        }
                    }
                    Line()
                }
            }
        }
    }
}
