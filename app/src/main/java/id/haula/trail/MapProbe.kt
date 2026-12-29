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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*

@Composable
internal fun BoxScope.ProbeControl(active: Boolean, set: (Boolean) -> Unit, inspect: () -> Unit) {
    Box(Modifier.align(Alignment.CenterStart).padding(start = 10.dp)) {
        Glyph(if (active) I.Close else I.GpsFixed,
            if (active) "Batalkan pemeriksaan" else "Periksa pusat peta",card) { set(!active) }
    }
    if (active) {
        Canvas(Modifier.align(Alignment.Center).size(38.dp)
            .semantics { contentDescription = "Bidik pusat peta" }) {
            val r = size.minDimension*.28f
            for (pass in 0..1) {
                val color = if (pass == 0) white else Deep
                val stroke = if (pass == 0) 4.dp.toPx() else 1.8.dp.toPx()
                drawCircle(color,r,style = Stroke(stroke))
                drawLine(color,Offset(0f,center.y),Offset(size.width,center.y),stroke)
                drawLine(color,Offset(center.x,0f),Offset(center.x,size.height),stroke)
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp,bottom = 38.dp)) {
            Action("Baca titik",null,Modifier.wrapContentWidth(),click = inspect)
        }
    }
}

@Composable
internal fun ProbeResult(route: RouteIndex, at: Geo, close: () -> Unit, show: (RouteSample) -> Unit) {
    val db = repo
    val v = hub
    val measured by produceState<Triple<Geo,RouteSample,FieldSlope?>?>(null,route,at) {
        value = withContext(Dispatchers.Default) {
            val altitude = estimatedPoint(at) { db.terrain?.elevation(it) }
            val hit = route.nearest(at,Double.MAX_VALUE) ?: route.point(0.0)
            Triple(altitude, hit, db.terrain?.slopeAt(at))
        }
    }
    AlertDialog(
        onDismissRequest = close, containerColor = card,
        title = { Title("Pusat peta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = gap) {
                Txt(coords(at),15,ink,bold)
                Sub("Plus Code • " + plusCode(at))
                val pair = measured
                if (pair == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    val (point,sample,slope) = pair
                    val d = distance(point,sample.at)
                    val h = if (point.ele != null && sample.at.ele != null) sample.at.ele - point.ele else null
                    Metrics("Est. medan" to meters(point.ele), "Ke jalur" to trailDistance(d))
                    Metrics("Arah ke jalur" to directionText(point,sample.at),
                        "Beda tinggi" to if (h == null) "—" else (if (h > 0) "+" else "") + meters(h))
                    if (slope != null) {
                        Metrics("Lereng medan" to (num(slope.degrees,1)+"°"),
                            "Arah turun" to (slope.downhill?.let(::headingText) ?: "Landai"))
                        Sub("Perkiraan dari elevasi sekitar ±${slope.spacing.toInt()} m. Arah turun mengikuti permukaan, bukan petunjuk jalan.")
                    }
                    Sub("Titik terdekat pada segmen ${sample.segment+1}, ${trailDistance(sample.along)} dari awal. Beda tinggi dihitung dari pusat ke jalur.")
                    Note("Acuan adalah pusat peta. Jarak lurus tidak menunjukkan jalur yang bisa dilalui.")
                    Action("Lihat titik jalur",I.Route) { show(sample) }
                    Action("Tandai pusat",I.Place,alt = true) { close(); v.push(Screen.PIN,at = point) }
                }
            }
        },
        confirmButton = { Link("Tutup",click = close) },
    )
}
