package id.haula.trail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val radii = listOf(100, 300, 500)
private val pointTypes = listOf("Semua", "Sumber air", "Pos", "Basecamp", "Kemah", "Shelter")

@Composable
internal fun AlongRoutePanel(trail: Trail) {
    val v = hub
    val db = repo
    var open by rememberSaveable(trail.id) { mutableStateOf(false) }
    var range by rememberSaveable(trail.id) { mutableIntStateOf(1) }
    var category by rememberSaveable(trail.id) { mutableIntStateOf(0) }
    var limit by rememberSaveable(trail.id, category, range) { mutableIntStateOf(8) }
    Panel {
        Item("Lokasi dekat jalur", "Air, pos, basecamp, kemah dan shelter", I.NearMe,
            if (open) "Tutup" else "Cari") { open = !open }
        if (!open) return@Panel
        val stops by produceState<List<Milestone>?>(null, trail.points) {
            value = withContext(Dispatchers.Default) {
                nearRoute(trail.points, db.places.all, radii.last().toDouble()) { ensureActive() }
            }
        }
        Sub("Jarak maksimum dari garis jalur")
        val reveal = remember { BringIntoViewRequester() }
        LaunchedEffect(reveal) { reveal.bringIntoView() }
        Row(Modifier.fillMaxWidth().selectableGroup().bringIntoViewRequester(reveal),
            horizontalArrangement = tight) {
            radii.forEachIndexed { i, meters ->
                val selected = i == range
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(pill)
                    .background(if (selected) accent else soft)
                    .selectable(selected, role = Role.RadioButton) { range = i },
                    contentAlignment = Alignment.Center) {
                    Txt("$meters m", 13, if (selected) MaterialTheme.colorScheme.onPrimary else accent, bold)
                }
            }
        }
        val all = stops
        if (all == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Panel
        }
        val near = remember(all,range) { all.filter { it.offset < radii[range] } }
        val counts = remember(near) { near.groupingBy { it.pin.type }.eachCount() }
        Choices(pointTypes.mapIndexed { i, name ->
            "$name (${if (i == 0) near.size else counts[name] ?: 0})"
        }, category) { category = it }
        val results = near.filter { category == 0 || it.pin.type == pointTypes[category] }
        if (results.isEmpty()) {
            Sub("Tidak ada lokasi tercatat dalam pilihan ini. Coba jarak atau kategori lain.")
            return@Panel
        }
        Sub("Titik bisa berada di jalur lain. Akses dan kondisi air perlu diperiksa.", color = warn)
        Sub("Urutan mengikuti arah rute. Jarak dari awal mengabaikan celah antarsegmen. Ketuk lokasi untuk melihatnya di peta.")
        val split = remember(trail.points) { (1 until trail.points.size).any { trail.points[it].start } }
        results.take(limit).forEach { stop ->
            val pin = stop.pin
            val icon = when (pin.type) {
                "Sumber air" -> I.WaterDrop
                "Kemah" -> I.Landscape
                "Shelter" -> I.Cabin
                "Basecamp" -> I.Flag
                else -> I.Place
            }
            Line()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val section = if (split) " • Segmen ${stop.leg + 1}" else ""
                Item(pin.name, "${pin.type}$section\n${trailDistance(stop.along)} dari awal • ${meters(stop.offset)} dari garis",
                    icon, mod = Modifier.weight(1f)) {
                    v.push(Screen.MAP, trail.id, pin.name, pin.at)
                }
                Glyph(I.AddLocationAlt, "Tandai ${pin.name}", sz = 46) {
                    v.push(Screen.PIN, pin.type, pin.name, pin.at)
                }
            }
        }
        if (limit < results.size) Link("Lihat lainnya • ${results.size - limit} lokasi") { limit += 12 }
    }
}

private data class WaterReview(val sources:Int,val gaps:List<WaterSpan>,val legs:Int,val notes:List<Pin>,val omitted:Int)

@Composable
internal fun WaterPanel(trail: Trail) {
    val v=hub
    val db=repo
    val personal=lib.pins
    var open by rememberSaveable(trail.id) { mutableStateOf(v.dest.tool=="N02") }
    Panel {
        SwitchRow("Jarak antarpenanda air",open,"Cari ruas panjang tanpa penanda air pada jalur.") { open=it }
        if (!open) return@Panel
        val state by produceState<Result<WaterReview>?>(null,trail,personal) {
            value=withContext(Dispatchers.Default) {
                runCatching {
                    val route=RouteIndex(trail.points) { ensureActive() }
                    val water=waterMarks(personal+trail.pins+db.places.all)
                    val hits=nearRoute(trail.points,water.available,50.0,repeated=true) { ensureActive() }
                    val skipped=if (water.omitted.isEmpty()) emptyList() else
                        nearRoute(trail.points,water.omitted,50.0) { ensureActive() }
                    val notes=(hits+skipped).sortedBy { it.along }.map {it.pin}
                        .filter { it.visits.isNotEmpty() }.distinctBy { it.id }
                    WaterReview(hits.size,waterGaps(route,hits),route.segments,notes,skipped.size)
                }
            }
        }
        val review=state?.getOrNull()
        if (review==null) {
            if (state==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Sub("Data di sekitar jalur belum dapat dibaca.",color=warn)
            return@Panel
        }
        Sub("${review.sources} perpotongan dengan radius 50 m dari penanda air pribadi, GPX dan peta. Awal dan akhir segmen ikut menjadi batas hitung.")
        if (review.legs>1) Sub("Tiap segmen dihitung terpisah. Jarak celah tidak diketahui.",color=warn)
        Note("Penanda hanya menunjukkan lokasi di peta. Akses, ketersediaan dan mutu air belum diketahui. Periksa ke pengelola.",true)
        if (review.omitted>0) Sub("${review.omitted} titik kering atau tertutup dikeluarkan dari hitungan.",color=warn)
        var limit by rememberSaveable { mutableIntStateOf(6) }
        review.notes.take(limit).forEach { pin->
            pin.lastVisit()?.let { visit->
                Item(pin.name,"${visit.status} • ${dateText(visit.date)}",I.WaterDrop) {
                    if (personal.any {it.id==pin.id}) v.push(Screen.PIN,pin.id)
                    else v.push(Screen.MAP,trail.id,pin.name,pin.at)
                }
            }
        }
        if (review.notes.size>limit) Link("Lihat pengecekan lainnya") {limit+=10}
        Cap("Ruas terpanjang")
        review.gaps.take(5).forEach { gap ->
            Item(trailDistance(gap.meters),"Segmen ${gap.start.segment+1} • "+
                km(gap.start.along)+" – "+km(gap.end.along)+" dari awal",I.WaterDrop) {
                v.push(Screen.EXPLORE,trail.id,extra=gap.start.index.toString())
            }
        }
    }
}
