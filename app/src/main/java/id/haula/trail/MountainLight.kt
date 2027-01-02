package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*

@Composable
internal fun SkylinePanel(origin:Geo,peaks:List<PeakBearing>,active:PeakBearing) {
    val db=repo
    val v=hub
    var open by rememberSaveable { mutableStateOf(v.dest.tool=="S06") }
    SwitchRow("Garis pandang puncak",open,"Periksa punggungan di antara acuan dan puncak.") {open=it}
    if (!open) return
    val selection=remember(active,peaks){ (listOf(active)+peaks).distinctBy { it.peak.key }.take(12) }
    val reports by produceState<List<SightCheck>?>(null,origin,selection) {
        value=null
        delay(270)
        value=withContext(Dispatchers.Default) {
            val dem=db.terrain
            selection.map { target ->
                sightCheck(origin,target.peak.at) { ensureActive();dem?.surfaceHeight(it) }
            }
        }
    }
    val report=reports
    if (report==null) { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    val first=report.first()
    Sub("${report.size} sasaran • ${report.count { it.status==Sight.OPEN }} tanpa penghalang terdeteksi • ${report.count { it.status==Sight.RIDGE }} terhalang")
    val at=first.at
    if (at!=null) Item(first.status.text,"Titik pembatas • "+km(distance(origin,at))+" dari acuan",I.Landscape) {
        v.push(Screen.MAP,extra="Punggungan",at=at)
    } else Sub(first.status.text)
    report.drop(1).forEachIndexed { i,r->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=tight) {
            Sub(selection[i+1].peak.name,Modifier.weight(1f))
            Sub(r.status.text,Modifier.weight(1f),if (r.status==Sight.RIDGE) warn else muted)
        }
    }
    Sub("Perkiraan dari sampel medan hingga 100 km, termasuk lengkungan Bumi. Tidak menjamin puncak terlihat.")
}

@Composable
internal fun SunPanel(p:Geo,sun:SunRay,playing:Boolean) {
    val db=repo
    if (!playing) {
        val shade by produceState<SightCheck?>(null,p,sun) {
            value=null
            delay(160)
            value=withContext(Dispatchers.Default) {
                terrainSun(p,sun) { ensureActive();db.terrain?.surfaceHeight(it) }
            }
        }
        val test=shade
        if (test!=null) {
            val at=test.at
            Txt(test.status.text+(if (at==null) "" else " • "+trailDistance(distance(p,at))),13,accent,bold)
        }
    }
    Sub("Periksa saat dijeda. Titik pilihan dihitung hingga 15 km. Warna bayangan dibatasi bidang 3D, tanpa awan atau pepohonan.")
}

private data class SectionReadout(val profile:List<Geo?>,val slope:FieldSlope?)
@Composable
internal fun CrossPanel(route:RouteIndex,player:RoutePlayer) {
    val db=repo
    val initial=hub.dest.tool=="H24"
    var open by rememberSaveable { mutableStateOf(initial) }
    var span by rememberSaveable { mutableIntStateOf(1) }
    SwitchRow("Potongan melintang",open,"Bandingkan lereng kiri dan kanan di posisi indikator.") { open=it }
    if (!open) return
    if (player.playing) {
        Link("Jeda untuk melihat potongan") { player.stop() }
        return
    }
    val point=player.readout
    val bearing=route.marker(point,null,player.reverse).heading
    if (bearing==null) { Sub("Arah belum terbaca pada titik ini.");return }
    val widths=listOf(200,500,1000)
    Choices(widths.map { "$it m" },span) {span=it}
    val sample by produceState<SectionReadout?>(null,point,span,bearing) {
        value=null
        val width=widths[span]
        delay(110)
        value=withContext(Dispatchers.Default) {
            SectionReadout(crossProfile(point.at,bearing,width){ db.terrain?.surfaceHeight(it) },db.terrain?.slopeAt(point.at))
        }
    }
    val read=sample ?: return
    val raw=read.profile.map { it?.ele }
    val heights=raw.filterNotNull()
    if (heights.size<2) { Sub("Ketinggian melintang belum tersedia.");return }
    val low=heights.min()
    val extent=max(1.0,heights.max()-low)
    val line=accent
    val centerColor=warn
    var pointer by remember(point,span,player.reverse) { mutableIntStateOf(raw.lastIndex/2) }
    Canvas(Modifier.fillMaxWidth().height(110.dp).clip(small).background(soft).padding(8.dp)
        .pointerInput(raw) { detectTapGestures { pointer=(it.x/size.width*raw.lastIndex).roundToInt().coerceIn(raw.indices) } }
        .pointerInput(raw) {
            detectHorizontalDragGestures { change,_->
                pointer=(change.position.x/size.width*raw.lastIndex).roundToInt().coerceIn(raw.indices)
            }
        },contentDescription="Profil melintang kiri ke kanan") {
        val x=size.width*pointer/raw.lastIndex
        drawLine(line,Offset(x,0f),Offset(x,size.height),1.dp.toPx())
        drawLine(centerColor,Offset(center.x,0f),Offset(center.x,size.height),1.5.dp.toPx())
        var previous:Offset?=null
        raw.forEachIndexed { i,e ->
            val pt=if (e==null) null else Offset(size.width*i/raw.lastIndex,size.height*(1-((e-low)/extent).toFloat()))
            val last=previous
            if (pt!=null && last!=null) drawLine(line,last,pt,2.dp.toPx(),StrokeCap.Round)
            if(pt!=null && i==pointer) drawCircle(line,4.5.dp.toPx(),pt)
            previous=pt
        }
    }
    val offset=widths[span]*(pointer.toDouble()/raw.lastIndex-.5)
    val side=when {offset<0 -> "kiri";offset>0 -> "kanan";else->"di jalur"}
    val delta=raw[pointer]?.let { h-> raw[raw.lastIndex/2]?.let { h-it } }
    Sub("Geser grafik • "+(if(offset==0.0) side else meters(abs(offset))+" ke "+side)+
        " • "+meters(raw[pointer])+(delta?.let { " • beda tinggi "+num(it,1)+" m" } ?: ""))
    Metrics("Kiri" to meters(raw.first()),"Jalur" to meters(raw[20]),"Kanan" to meters(raw.last()))
    val face=read.slope?.degrees
    val grade=route.slope(point)
    Sub("Lereng medan "+(if (face==null) "—" else num(face,1)+"°")+
        " • Jalur "+percentGrade(grade)+(if (grade==null) "" else " ("+num(atan(grade/100)/RAD,1)+"°)"))
    Sub("Kiri dan kanan mengikuti arah tur. Skala tinggi menyesuaikan rentang sampel. Celah menandai data kosong.")
}
