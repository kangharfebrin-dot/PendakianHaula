package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

internal data class DuplicateRoute(val incoming: Trail, val existing: Trail, val plan: String)

@Composable
internal fun DuplicateDialog(pair: DuplicateRoute) {
    val v = hub
    AlertDialog(
        onDismissRequest = { v.duplicate = null }, containerColor = card,
        title = { Title("Jalur sudah ada") },
        text = {
            Column(verticalArrangement = gap) {
                Txt("Urutan titik dan batas segmen sama dengan “${pair.existing.name}”. Waktu, tinggi, atau penanda bisa berbeda.")
                Sub("Koleksi • ${pair.existing.pins.size} penanda\nImpor • ${pair.incoming.pins.size} penanda")
                Action("Gunakan jalur lama",I.Route) { v.finishImport(pair.existing,pair.plan,true) }
                Action("Simpan salinan baru",I.Add,alt=true) { v.finishImport(pair.incoming,pair.plan) }
            }
        }, confirmButton = { Link("Batal") { v.duplicate = null } },
    )
}

@Composable
internal fun PrivateExport(points: List<Geo>) {
    val v = hub
    // Do not restore an open export dialog without its in-memory private zones.
    var open by remember { mutableStateOf(false) }
    Action("Ekspor GPX tersamar",I.VisibilityOff,alt=true) { open=true }
    if (!open || points.size < 2) return
    var zones by remember(points) { mutableStateOf(emptyList<Geo>()) }
    var preview by remember { mutableStateOf(false) }
    var pick by rememberSaveable { mutableIntStateOf(1) }
    val radius = intArrayOf(100,250,500,1000,2000)[pick]
    val result by key(radius,points,zones) {
        val selected = zones
        produceState<Pair<Trail?,Double>?>(null) {
            value = withContext(Dispatchers.Default) {
                val copy = trimmedTrail(points,radius,selected) { ensureActive() }
                copy to (copy?.points?.stats()?.distance ?: 0.0)
            }
        }
    }
    val copy = result?.first
    AlertDialog(onDismissRequest={open=false}, containerColor=card,
        title={Title("Sembunyikan ujung jalur")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=gap) {
                Sub("Radius di sekitar titik awal dan akhir")
                Choices(listOf("100 m","250 m","500 m","1 km","2 km"),pick) { pick=it }
                SwitchRow("Pratinjau & zona tambahan",preview,"Tutup area lain di tengah jalur.") { preview=it }
                if (preview) {
                    val circles = remember(points,zones) { listOf(points.first(),points.last())+zones }
                    fun add(at: Geo) {
                        if (zones.size < 4 && at.valid() && circles.none { distance(it,at)<1 })
                            zones = zones + at
                    }
                    MapSurface(Scene(lib.profile,path=copy?.points.orEmpty(),zones=circles,zoneRadius=radius,
                        previewTools=true,dark=card.luminance()<.4f),
                        Modifier.fillMaxWidth().height(192.dp).semantics { contentDescription="Peta zona privasi" },
                        points.first(),14,points,simple=true,tap=::add,hold=::add)
                    Sub("Hijau akan disalin. Ketuk peta untuk menambah lingkaran merah. Cubit untuk memperbesar.")
                }
                if (zones.isNotEmpty()) {
                    Txt("Zona tambahan • ${zones.size}/4",13,ink,bold)
                    Link("Batalkan zona terakhir") { zones = zones.dropLast(1) }
                }
                when {
                    result==null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    copy==null -> Note("Tidak ada ruas di luar zona. Coba radius lebih kecil.",true)
                    else -> {
                        Metrics("Tersisa" to km(result!!.second),"Titik dihapus" to (points.size-copy.points.size).toString())
                        Sub("${copy.points.count { it.start }} segmen tanpa nama asli, waktu, penanda atau catatan. Potongan tetap terpisah.")
                    }
                }
                Note("Jalur yang tersisa masih dapat dikenali. Periksa sebelum berbagi. GPX asli tetap utuh.")
            }
        },
        confirmButton={ if (copy != null) Link("Simpan GPX") {
            open=false
            v.export("Jalur.gpx") { Gpx.write(copy,it) }
        }},
        dismissButton={ Link("Batal") { open=false } })
}

@Composable
internal fun RouteComparison(first: Trail, second: Trail, others: List<Trail>) {
    val v = hub
    var third by rememberSaveable(second.id) { mutableStateOf("") }
    val options = remember(others,second) { others.filter { it.id != second.id } }
    if (options.isNotEmpty()) Pick("Alternatif ketiga", options.find { it.id==third }?.name ?: "Tanpa jalur ketiga",
        listOf("Tanpa jalur ketiga")+options.map { it.name }) { third=options.getOrNull(it-1)?.id.orEmpty() }
    val sources = remember(first,second,third,options) { listOfNotNull(first,second,options.find { it.id==third }) }
    val profiles by key(sources) {
        produceState<List<RouteIndex>?>(null) {
            value = withContext(Dispatchers.Default) { sources.map { RouteIndex(it.points) { ensureActive() } } }
        }
    }
    val plots = profiles
    if (plots != null) ComparisonChart(plots,sources.map { it.name })
    Link("Gabung sebagai jalur baru") {
        v.ask("Gabungkan ${sources.size} jalur?", "Urutan mengikuti daftar di atas. Setiap jalur dimulai di segmen baru dan semua penanda ikut disalin. Jalur asli tetap utuh.", "Gabung") {
            v.runTask("Menyalin jalur") {
                val trail = withContext(Dispatchers.Default) { joinTrails(sources,sources.joinToString(" + ") { it.name }.take(120)) }
                v.db.save(trail)
                v.push(Screen.ROUTE,trail.id)
            }
        }
    }
}

internal data class ProfileWindow(val start: Double,val end: Double,val gain: Double?)

internal fun RouteIndex.compareWindow(span: Double, first: Float, end: Float): ProfileWindow? {
    if (!span.isFinite() || span<=0 || !first.isFinite() || !end.isFinite()) return null
    val from = first.coerceIn(0f,1f)*span
    val to = minOf(distance,end.coerceIn(0f,1f)*span)
    if (from>=to) return null
    val gain = if (verticalKnown) (at(to).up-at(from).up).coerceAtLeast(0.0) else null
    return ProfileWindow(from,to,gain)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComparisonChart(plots: List<RouteIndex>, names: List<String>) {
    val dark = card.luminance() < .4f
    val palette = remember(dark) { if (dark) gradeNight else gradeColors }
    val line = edge
    val low = plots.mapNotNull { it.totals.low }.minOrNull()
    val high = plots.mapNotNull { it.totals.high }.maxOrNull()
    val long = plots.maxOf { it.distance }.coerceAtLeast(1.0)
    var percent by rememberSaveable(names) { mutableStateOf(false) }
    var hidden by rememberSaveable(names) { mutableIntStateOf(0) }
    var inspect by rememberSaveable(names) { mutableStateOf(false) }
    var start by rememberSaveable(names) { mutableFloatStateOf(.25f) }
    var end by rememberSaveable(names) { mutableFloatStateOf(.75f) }
    val window = rememberUpdatedState(if (inspect) start..end else null)
    // Keep the controls and the selected window alive when the horizontal
    // axis changes. Each outline uses its own [0,1] distance scale only once.
    val paths by key(plots) {
        produceState<List<Path>?>(null) {
            if (low == null || high == null) return@produceState
            value = withContext(Dispatchers.Default) {
                plots.map { index ->
                    Path().apply {
                        val span = index.distance.coerceAtLeast(.001)
                        var pen = false
                        for ((i,p) in index.points.withIndex()) {
                            if (i % 1024 == 0) ensureActive()
                            if (p.start || p.ele == null) pen=false
                            if (p.ele != null) {
                                val x = (index.course.cumulative[i]/span).toFloat()
                                val y = if (low==high) .5f else ((high-p.ele)/(high-low)).toFloat()
                                if (pen) lineTo(x,y) else moveTo(x,y)
                                pen=true
                            }
                        }
                    }
                }
            }
        }
    }
    val background = card
    val geometry = paths
    if (geometry!=null) {
        Choices(listOf("Jarak","Progres"),if (percent) 1 else 0) { percent=it==1 }
        Sub("Elevasi ${meters(low)} – ${meters(high)} • " +
            (if (percent) "0–100% tiap jalur" else "0 – ${km(long)}"))
        val cached = remember(geometry,percent,palette,line,hidden,background) {
            val fractions = plots.map { route ->
                if (percent) 1f else (route.distance.coerceAtLeast(.001) / long).toFloat()
            }
            Modifier.drawWithCache {
                val traces = geometry.mapIndexed { i, p ->
                    val xScale = size.width * fractions[i]
                    val yScale = size.height
                    val matrix = Matrix().apply { scale(xScale, yScale) }
                    Path().also { it.addPath(p); it.transform(matrix) }
                }
                val strokes = traces.indices.map { i ->
                    val effect = if (i==0) null else PathEffect.dashPathEffect(floatArrayOf(
                        if (i==1) 8.dp.toPx() else 2.dp.toPx(),4.dp.toPx()))
                    Stroke(2.dp.toPx(),pathEffect=effect)
                }
                onDrawBehind {
                    drawLine(line,androidx.compose.ui.geometry.Offset(0f,size.height),
                        androidx.compose.ui.geometry.Offset(size.width,size.height),1.dp.toPx())
                    traces.forEachIndexed { i,p ->
                        if ((hidden and (1 shl i)) == 0) drawPath(p,Color(palette[i]),style=strokes[i])
                    }
                    window.value?.let { w ->
                        val left=size.width*w.start
                        val right=size.width*w.endInclusive
                        val shade=background.copy(alpha=.76f)
                        drawRect(shade,size=androidx.compose.ui.geometry.Size(left,size.height))
                        drawRect(shade,topLeft=androidx.compose.ui.geometry.Offset(right,0f),
                            size=androidx.compose.ui.geometry.Size(size.width-right,size.height))
                        for (x in listOf(left,right)) drawLine(Color(palette[1]),
                            androidx.compose.ui.geometry.Offset(x,0f),androidx.compose.ui.geometry.Offset(x,size.height),1.5.dp.toPx())
                    }
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(94.dp).padding(vertical=5.dp).then(cached))
        if (percent) Sub("Persentase sama bisa berada di lokasi dan jarak berbeda.")
        SwitchRow("Bandingkan ruas",inspect) { inspect=it }
        if (inspect) {
            Sub(if (percent) num(start*100.0,1)+"% – "+num(end*100.0,1)+"%" else
                trailDistance(start*long)+" – "+trailDistance(end*long))
            RangeSlider(value=start..end,onValueChange={ start=it.start; end=it.endInclusive })
        }
    }
    plots.forEachIndexed { i,r ->
        val bit = 1 shl i
        val visible = hidden and bit == 0
        val name = names[i]
        val canToggle = geometry!=null && r.totals.low!=null
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
            Tag(listOf("A","B","C")[i],if (!visible) muted else if (dark) Deep else white,
                if (visible) Color(palette[i]) else soft)
            Column(Modifier.weight(1f)) {
                Txt(names[i],13,ink,bold,lines=2)
                if (inspect && geometry!=null) {
                    val part=r.compareWindow(if (percent) r.distance else long,start,end)
                    if (part==null) Sub("Tidak ada ruas pada rentang ini.")
                    else Sub(trailDistance(part.start)+" – "+trailDistance(part.end)+" • naik "+meters(part.gain))
                } else Sub(km(r.distance)+"  •  naik "+meters(r.totals.up.takeIf { r.verticalKnown })+"  •  "+r.climbs.size+" tanjakan")
            }
            if (canToggle) Glyph(if (visible) I.Check else I.Add,
                (if (visible) "Sembunyikan " else "Tampilkan ")+name) {
                val change = hidden xor bit
                // Keep a visible elevation curve even when the other routes lack heights.
                hidden = if (plots.indices.any { plots[it].totals.low!=null && change and (1 shl it)==0 })
                    change else 0
            }
        }
    }
}
