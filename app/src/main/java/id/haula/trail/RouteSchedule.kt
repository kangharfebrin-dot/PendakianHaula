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
import android.app.TimePickerDialog
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate

@Composable
internal fun TimingPanel(
    route: RouteIndex, trail: Trail, stops: List<Milestone>, recorded: Boolean,
    sample: RouteSample, pick: (RouteSample) -> Unit,
) {
    val v = hub
    val ctx = LocalContext.current
    var date by rememberSaveable { mutableStateOf(today()) }
    var departure by rememberSaveable { mutableIntStateOf(360) }
    var zoneId by rememberSaveable { mutableIntStateOf(0) }
    var speed by rememberSaveable { mutableIntStateOf(2) }
    var climb by rememberSaveable { mutableIntStateOf(2) }
    var rest by rememberSaveable { mutableIntStateOf(2) }
    val zone = timeZoneAt(zoneId)
    val day = LocalDate.parse(date)
    val model = WalkPace(speed + 1.0, climb*5, rest*5)
    var nights by rememberSaveable(trail.id) { mutableStateOf(doubleArrayOf()) }
    val days = remember(route, nights, departure, model) { WalkDays(route,nights,departure,model) }
    val moving = days.moving
    val pause = days.pauses
    val total = moving + pause
    val arrival = days.finish
    val margin = daylightMargin(route.points.last(), day, arrival, zone)
    val finishDate = day.plusDays(arrival / 1440L)
    val sunset = daylight(route.points.last(), finishDate, zone)?.second
    val missing = remember(route) { route.points.any { it.ele == null } }
    val zoneText = if (zoneId == 0) zone.id else timeZones[zoneId]
    fun eta(point: RouteSample) = timeText(days.eta(point))
    val currentNight = nights.indexOfFirst { abs(it-sample.index)<.000001 }
    fun stageName(s: WalkStage) = stops.firstOrNull {
        it.leg==s.to.segment && abs(it.along-s.to.along)<30
    }?.pin?.name?.take(76) ?: km(s.to.along)
    fun detail(s: WalkStage) = km(s.distance)+" • "+durationText(s.moving+s.rest) +
        if (route.verticalKnown) " • ↑ "+meters(s.ascent)+"  ↓ "+meters(s.descent) else ""
    fun pos(p: Milestone) = route.at(p.along, p.leg)
    val note = when {
        route.segments > 1 -> "Jalur terputus. Perhitungan hanya mencakup bagian yang terekam."
        missing -> "Sebagian elevasi tidak tersedia. Waktu mendaki bisa kurang lengkap."
        else -> ""
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().clip(round).background(soft).padding(13.dp), verticalArrangement = tight) {
                Metrics("Durasi" to durationText(total), "Tiba" to timeText(arrival), "Terbenam" to (sunset ?: "—"))
                Sub("Jalan ${durationText(moving)}  •  Jeda ${durationText(pause)}")
                if (nights.isNotEmpty()) Sub("${days.days} hari • durasi di atas tanpa bermalam")
                if (margin != null)
                    Sub("Tiba ${durationText(abs(margin))} " + if (margin >= 0) "sebelum terbenam" else "setelah terbenam",
                        color = if (margin < 0) warn else ink)
                else Sub("Selisih cahaya belum tersedia untuk jam tiba ini.")
            }
        }
        if (note.isNotEmpty()) item { Note(note, true) }
        item {
            Column(verticalArrangement=tight) {
                Section("Bagi perjalanan per hari")
                RouteChart(route,sample,78,pick=pick)
                Sub("Pilih titik di profil, lalu tandai akhir hari di sini. Setiap tahap berangkat pada jam yang sama. Tempat bermalam perlu dicek sendiri.")
                if (currentNight>=0) Link("Hapus batas di "+km(sample.along)) {
                    nights=nights.filterIndexed { i,_ -> i!=currentNight }.toDoubleArray()
                } else Action("Akhiri hari di "+km(sample.along),I.Schedule,alt=true,
                    enabled=nights.size<14 && sample.along>=1 && route.distance-sample.along>=1 &&
                        nights.none { abs(route.point(it).along-sample.along)<1 }) {
                    nights=(nights+sample.index).sortedArray()
                }
                if (nights.isNotEmpty()) Link("Hapus semua batas hari") { nights=doubleArrayOf() }
            }
        }
        if (nights.isNotEmpty()) itemsIndexed(days.stages) { n,s ->
            Column(Modifier.fillMaxWidth().clip(round).background(soft).padding(12.dp),verticalArrangement=tight) {
                val light=daylightMargin(s.to.at,day,s.end,zone)
                val on=day.plusDays(s.departure/1440)
                Item("Tahap ${n+1} • "+stageName(s),on.toString()+" • "+
                    timeText(s.departure%1440)+" – "+timeText(s.end-s.departure/1440*1440),I.Route) { pick(s.to) }
                Sub(detail(s))
                if (s.gap) Sub("Ada jeda GPX. Jarak dan waktu celah tidak dihitung.",color=warn)
                if (light!=null) Sub(durationText(abs(light)) + if (light>=0) " sebelum terbenam" else " setelah terbenam",
                    color=if (light>=0) ink else warn)
                if (n < days.stages.lastIndex) Link("Hapus batas tahap ${n+1}") {
                    nights=nights.filter { it!=s.to.index }.toDoubleArray()
                }
            }
        }
        item { DateField("Tanggal berangkat", date) { date = it } }
        item { Item("Jam berangkat", zoneText, I.Schedule, timeText(departure.toLong())) {
            TimePickerDialog(ctx, { _, h, m -> departure = h*60 + m }, departure/60, departure%60, true).show()
        } }
        item { Choices(timeZones, zoneId) { zoneId = it } }
        item {
            Column(verticalArrangement=tight) {
                PaceCard(if (recorded) trail.id else "") { pace ->
                    speed = (pace.level.roundToInt()-1).coerceIn(0,5)
                    pace.climb?.let { climb=(it/5.0).roundToInt().coerceIn(0,5) }
                    rest=(pace.rests/5.0).roundToInt().coerceIn(0,5)
                }
            }
        }
        item { Cap("Kecepatan datar • km/jam") }
        item { Choices(listOf("1", "2", "3", "4", "5", "6"), speed) { speed = it } }
        val choices = listOf("0", "5", "10", "15", "20", "25")
        item { Cap("Tambahan menit per 100 m naik") }
        item { Choices(choices, climb) { climb = it } }
        item { Cap("Jeda tiap jam berjalan • menit") }
        item { Choices(choices, rest) { rest = it } }
        item { Sub("Simulasi dengan laju tetap. Cuaca, akses dan jeda tambahan belum dihitung. Terbenam diperkirakan di tujuan pada hari tiba.") }
        item {
            Action("Buat draf rencana", I.EventNote, enabled = arrival/1440 < 365 && route.distance > 0) {
                val schedule = buildString {
                    appendLine("Simulasi • $zoneText • ${speed + 1} km/jam, +${model.climb} mnt/100 m naik, jeda ${model.rest} mnt/jam")
                    appendLine(timeText(departure.toLong()) + "  Berangkat")
                    if (nights.isNotEmpty()) {
                        days.stages.forEachIndexed { i,s ->
                            appendLine("Tahap ${i+1} • "+timeText(s.departure)+" – "+timeText(s.end)+" • "+stageName(s))
                            appendLine(detail(s))
                        }
                    }
                    for (stop in stops.take(60)) appendLine(eta(pos(stop)) + "  " + stop.pin.name.take(80) + " • " + km(stop.along))
                    if (stops.size > 60) appendLine("Daftar dibatasi 60 pos pertama.")
                    appendLine(timeText(arrival) + "  Tiba • " + km(route.distance))
                    if (sunset != null) appendLine("Terbenam di tujuan sekitar $sunset")
                    if (note.isNotEmpty()) appendLine(note)
                    append(if (nights.isEmpty()) "Belum mencakup bermalam atau jeda tambahan." else "Cek tempat bermalam dan waktu istirahat tiap tahap.")
                }
                val draft = Plan(trail.name, date = date, days = days.days.toInt(),
                    trail = if (recorded) "" else trail.id, schedule = schedule, plannedMinutes=total)
                v.stack.add(Destination(Screen.EDIT_PLAN, proposal = draft))
            }
        }
        if (recorded) item { Sub("Simulasi dari rekaman. Pilih jalur acuan sendiri di editor rencana.") }
        item { Cap("Perkiraan tiba • $zoneText") }
        item { Item("Titik terpilih", km(sample.along), I.Place, eta(sample)) { pick(sample) } }
        if (route.highest >= 0) item {
            val top = route.point(route.highest.toDouble())
            Item("Titik tertinggi", km(top.along), I.Terrain, eta(top)) { pick(top) }
        }
        items(stops) { p ->
            Item(p.pin.name, km(p.along), I.Flag, eta(pos(p))) { pick(pos(p)) }
        }
    }
}
