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
internal fun RouteOverview(t: Trail, base: List<Geo>, other: Trail?) {
    val v = hub
    val profile = lib.profile
    val index by rememberRouteIndex(t.points)
    val route = index
    var cursor by rememberSaveable(t.id) { mutableDoubleStateOf(-1.0) }
    var map by remember { mutableStateOf<HaulaMap?>(null) }
    val sample = if (cursor >= 0) route?.point(cursor) else null
    LaunchedEffect(map, sample) { map?.playhead(sample) }
    val fit = remember(base, other) { if (other == null) base else base + other.points }
    Box(Modifier.fillMaxWidth().height(274.dp).clip(round)) {
        MapSurface(
            Scene(profile, reference = t.points, pins = t.pins, secondary = other?.points.orEmpty(),
                previewTools = true, guides = true, dark = card.luminance() < .45f),
            Modifier.fillMaxSize(),
            fit.firstOrNull() ?: v.mapCenter, 12, fit, simple = true,
            ready = { map = it },
            inspect = { at ->
                val hit = route?.nearest(at, map?.touchRadius(at) ?: 0.0)
                if (hit != null) cursor = hit.index
                hit != null
            },
        )
        Column(Modifier.align(Alignment.TopEnd).padding(9.dp), verticalArrangement = tight) {
            Glyph(I.OpenInFull, "Buka peta", card) { v.push(Screen.MAP, t.id, other?.id.orEmpty()) }
            Glyph(I.Add, "Perbesar pratinjau", card) { map?.zoomBy(1) }
            Glyph(I.Remove, "Perkecil pratinjau", card) { map?.zoomBy(-1) }
            Glyph(I.ZoomOutMap, "Atur ulang tampilan", card) { cursor = -1.0; map?.fit(fit) }
        }
        if (sample != null) Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
            Tag(km(sample.along) + "  •  " + meters(sample.at.ele), white, Deep)
        }
    }
    if (t.points.size < 2) return
    if (route == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val s = route.totals
    Panel {
        Metrics("Jarak" to km(s.distance), "Naik" to meters(s.up.takeIf { route.verticalKnown }), "Turun" to meters(s.down.takeIf { route.verticalKnown }))
        RouteChart(route, sample) { cursor = it.index; map?.move(it.at) }
        if (route.verticalKnown) GradeLegend()
        if (sample != null) Metrics(
            "Dari awal" to km(sample.along), "Elevasi" to meters(sample.at.ele),
            "Lereng" to percentGrade(route.slope(sample)),
        )
        Action("Jelajahi jalur", I.ShowChart) { v.push(Screen.EXPLORE, t.id, cursor.toString()) }
        Sub("${s.segments} segmen  •  ${t.points.size} titik  •  ${route.climbs.size} tanjakan")
        if (s.duration > 0) Sub("Waktu rekaman • " + clock(s.duration))
        if (s.segments > 1)
            Note("GPX terputus. Garis putus vertikal di grafik menandai batas segmen. Jarak antarsegmen tidak dihitung.", true)
        if (remember(t.points) { t.points.any { it.ele == null } })
            Note("Ada ketinggian yang tidak diketahui. Total naik dan turun dapat kurang lengkap.", true)
        else if (s.hasEstimate) Sub("Sebagian elevasi merupakan estimasi medan.")
        ItineraryPanel(t)
    }
}

@Composable
internal fun GradeLegend() {
    val colors=if (card.luminance()<.4f) gradeNight else gradeColors
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf("Turun","Landai","Naik","Terjal").forEachIndexed { i,label ->
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                val color=Color(colors[i])
                Spacer(Modifier.fillMaxWidth().height(3.dp).background(color,pill))
                Txt(label,11,color,bold)
                Txt(listOf("< −5%","−5–<5%","5–<15%","≥15%")[i],10,muted)
            }
        }
    }
}
