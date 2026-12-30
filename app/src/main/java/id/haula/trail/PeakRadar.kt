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
import android.hardware.GeomagneticField
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun PeakRadar(at: Geo) {
    val v = hub
    val peaks by repo.peaks.collectAsStateWithLifecycle()
    val sizes = listOf(5,15,30,60)
    var radiusIndex by rememberSaveable { mutableIntStateOf(1) }
    var q by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf("") }
    var limit by rememberSaveable { mutableIntStateOf(12) }
    val radius = sizes[radiusIndex] * 1000.0
    val nearby by produceState<List<PeakBearing>?>(null, peaks, at, radius) {
        value = null
        val data = peaks
        value = withContext(Dispatchers.Default) { surroundingPeaks(at,data,radius) }
    }
    val matches = remember(nearby,q) { nearby.orEmpty().filter { it.peak.matches(q.trim()) } }
    val active = matches.firstOrNull { it.peak.key == selected } ?: matches.firstOrNull()
    Panel {
        Choices(sizes.map { "$it km" },radiusIndex) { radiusIndex = it; limit = 12 }
        if (nearby == null || peaks.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (matches.isEmpty()) Sub("Tidak ada puncak yang cocok. Coba perbesar radius atau ubah pencarian.")
        else if (active != null) {
            CompassPlot(at, matches, active, radius) { selected = it.peak.key }
            Cap("Puncak pilihan")
            Item(active.peak.name, headingText(active.bearing) + "  •  " + meters(active.peak.at.ele),
                I.Terrain, km(active.range)) { v.push(Screen.PEAK, active.peak.key) }
            SkylinePanel(at,matches.take(12),active)
            Action("Tampilkan di peta", I.Map,alt = true) {
                v.push(Screen.MAP, extra = active.peak.name, at = active.peak.at)
            }
        }
        Sub("Utara di atas. Garis menunjukkan arah HP bila tersedia. Titik dipilih berdasarkan koordinat. Analisis punggungan tidak menilai akses, vegetasi atau cuaca.")
    }
    Panel {
        Field("Cari puncak sekitar",q) { q = it; limit = 12 }
        Cap("${matches.size} puncak • terdekat dahulu")
        matches.take(limit).forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap,
                modifier = Modifier.fillMaxWidth().clip(small).background(if (p == active) soft else card)
                    .clickable { selected = p.peak.key }.padding(start = 8.dp)) {
                Tag((i+1).toString(), if (p == active) white else accent, if (p == active) Pine else soft)
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Txt(p.peak.name, 14, ink, bold, lines = 2)
                    Sub(headingText(p.bearing) + "  •  " + km(p.range) + "  •  " + meters(p.peak.at.ele))
                }
                Glyph(I.ChevronRight, "Detail " + p.peak.name) { v.push(Screen.PEAK,p.peak.key) }
            }
        }
        if (matches.size > limit) Link("Lihat lagi") { limit += 20 }
    }
}

@Composable
private fun CompassPlot(at: Geo, points: List<PeakBearing>, active: PeakBearing, radius: Double,
    pick: (PeakBearing) -> Unit) {
    val correction = remember(at) { GeomagneticField(at.lat.toFloat(),at.lon.toFloat(),0f,now()).declination }
    val reading = compassReading()?.let { azimuth((it+correction).toDouble()).roundToInt() % 360 }
    val color = accent
    val label = muted
    val bg = soft
    val on = MaterialTheme.colorScheme.onPrimary
    val marker = Clay
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    } }
    val selectedIndex = points.indexOf(active)
    val order = remember(points,selectedIndex) {
        buildList { add(selectedIndex); for (i in points.indices.take(24)) if (i != selectedIndex) add(i) }
    }
    val latestPick by rememberUpdatedState(pick)
    val positions = remember(order, points, radius) { mutableListOf<Pair<Int,Offset>>() }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(244.dp).semantics { contentDescription = "Arah puncak dari titik acuan" }
            .pointerInput(points, order, radius) {
                detectTapGestures { tap ->
                    positions.minByOrNull { (_,xy) -> (xy-tap).getDistance() }
                        ?.takeIf { (_,xy) -> (xy-tap).getDistance() <= 20.dp.toPx() }
                        ?.let { latestPick(points[it.first]) }
                }
            }) {
            val circle = size.minDimension * .41f
            val edge = 10.dp.toPx()
            fun xy(deg: Double, r: Float): Offset {
                val theta = deg * RAD
                return center + Offset((sin(theta)*r).toFloat(),(-cos(theta)*r).toFloat())
            }
            drawCircle(bg, circle)
            for (n in 1..3)
                drawCircle(color.copy(.22f),circle*n/3f,style = Stroke(1.dp.toPx()))
            for (n in 0..7) drawLine(color.copy(.2f),center,xy(n*45.0,circle),1.dp.toPx())
            if (reading != null) drawArc(color.copy(.2f),reading-105f,30f,true,
                center-Offset(circle,circle),Size(circle*2,circle*2))
            if (reading != null) drawLine(color,center,xy(reading.toDouble(),circle),2.dp.toPx())
            paint.textSize = 11.dp.toPx()
            fun number(p: Offset, text: String, fg: Color) {
                paint.color = fg.toArgb()
                drawContext.canvas.nativeCanvas.drawText(text,p.x,p.y-(paint.ascent()+paint.descent())/2,paint)
            }
            listOf("U","T","S","B").forEachIndexed { n,t -> number(xy(n*90.0,circle+edge*1.45f),t,label) }
            positions.clear()
            for (i in order) {
                val peak = points[i]
                val pin = xy(peak.bearing,(circle*peak.range/radius).toFloat())
                if (positions.any { (_,p) -> (p-pin).getDistance() < edge*2.1f }) {
                    drawCircle(color.copy(.6f), 1.6.dp.toPx(),pin)
                    continue
                }
                positions.add(i to pin)
            }
            drawCircle(color,3.dp.toPx())
            for ((i,p) in positions.asReversed()) {
                val selected = i == selectedIndex
                drawCircle(if (selected) marker else color,edge,p)
                number(p, if (i > 98) "+" else (i+1).toString(), if (selected) Deep else on)
            }
        }
    }
    Sub(if (reading == null) "Kompas belum aktif. Arah puncak tetap dihitung dari acuan."
        else "Arah HP • " + headingText(reading.toDouble()) + "  •  perkiraan geografis")
}
