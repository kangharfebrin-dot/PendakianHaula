package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

@Composable
internal fun SurveyPanel(t:Trail) {
    val ctx=LocalContext.current
    val v=hub
    var open by rememberSaveable(t.id) { mutableStateOf(v.dest.tool in setOf("B11","B12","B13","B25")) }
    var paper by rememberSaveable(t.id) { mutableStateOf(v.dest.tool=="B21") }
    Panel {
        Item("Salin peta ke kertas","Utara di atas, skala dan kunci gerakan",I.Map) { paper=true }
        SwitchRow("Periksa jalur",open,"Jenis jalan, akses dan perpotongan dengan aliran air.") { open=it }
        if (open) {
            val result by produceState<Result<SurveyResult>?>(null,t.id) {
                value=withContext(Dispatchers.IO) {
                    runCatching {
                        val src=AssetSlice(ctx.assets,"indonesia.map")
                        try {
                            val map=NationalMap(src)
                            try { survey(t.points,{ tile -> map.readMapData(tile) }) { ensureActive() } }
                            finally { map.close() }
                        } finally { src.close() }
                    }
                }
            }
            val data=result?.getOrNull()
            if (data!=null) SurveySummary(t.id,data)
            else if (result==null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Sub("Membaca peta di dekat jalur…")
            } else Note("Peta untuk pemeriksaan ini tidak terbaca.",true)
        }
    }
    if (paper) PaperMap(t) { paper=false }
}

@Composable
private fun SurveySummary(id:String,data:SurveyResult) {
    val v=hub
    val sum=data.lengths.sum()
    if (sum<=0) { Sub("Tidak ada ruas tersambung.");return }
    val shades=listOf(accent,Color(0xff936e41),Color(0xffbc671d),Color(0xff1574ab),muted,bad,edge)
    Row(Modifier.fillMaxWidth().height(9.dp)) {
        data.lengths.forEachIndexed { i,d -> if (d>.001)
            Spacer(Modifier.fillMaxHeight().weight(d.toFloat()).background(shades[i])) }
    }
    Ground.entries.forEach { type ->
        val d=data.lengths[type.ordinal]
        if (d>.001) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
            Spacer(Modifier.size(11.dp).background(shades[type.ordinal],pill))
            Sub(type.label,Modifier.weight(1f))
            Txt(trailDistance(d)+" • "+num(100*d/sum,0)+"%",12,ink,bold)
        }
    }
    Sub("Perkiraan dari garis terdekat hingga 12 m. Dua jalan berdekatan bisa tertukar.")
    if (data.partial) Note("Pemeriksaan sebagian. Beberapa ruas, ubin atau tanda belum terbaca.",true)
    Cap("Tanda di sekitar jalur • "+data.flags.size)
    var cap by remember { mutableIntStateOf(8) }
    data.flags.take(cap).forEach { f ->
        Item(f.label,"Segmen ${f.segment+1} • ${trailDistance(f.along)} dari awal",I.Place) {
            v.push(Screen.MAP,id=id,extra="survey",at=f.at)
        }
    }
    if (data.flags.size>cap) Link("Tampilkan lagi") { cap+=8 }
    if (data.flags.isEmpty()) Sub("Tidak ada tanda yang cocok dalam data ini.")
    Sub("Tanda akses hingga 15 m dan jembatan di dekat lintasan belum tentu berlaku untuk GPX. Periksa izin dan kondisi sebenarnya.")
}

@Composable
private fun PaperMap(t:Trail,close:()->Unit) {
    var locked by rememberSaveable { mutableStateOf(false) }
    var pins by rememberSaveable { mutableStateOf(true) }
    var contours by rememberSaveable { mutableStateOf(true) }
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.fillMaxSize().background(card)) {
            Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=tight,verticalAlignment=Alignment.CenterVertically) {
                Glyph(I.Close,"Tutup peta kertas",card,click=close)
                Txt(if (locked) "Utara di atas" else "Salin peta",16,ink,bold,Modifier.weight(1f))
                if (locked) Ic(I.North,accent,23,"Utara")
                Glyph(if (locked) I.LockOpen else I.Lock,if (locked) "Buka kunci peta" else "Kunci dan hadapkan utara",
                    if (locked) Lime else soft,if (locked) Deep else accent) {
                    locked=!locked
                }
            }
            val profile = lib.profile.copy(showRelief=false,gradient=false,nightMap=false,
                highlightPaths=false,showPins=pins,showPeaks=false,showContours=contours)
            MapSurface(Scene(profile,reference=t.points,pins=if (pins) t.pins else emptyList(),
                paper=true,frozen=locked),Modifier.weight(1f).fillMaxWidth(),t.points.first(),13,t.points,
                zoomButtons=!locked,hold={},tap={})
            if (!locked) {
                Row(Modifier.padding(horizontal=12.dp),horizontalArrangement=gap) {
                    Link(if (pins) "Sembunyikan pos" else "Tampilkan pos") { pins=!pins }
                    Link(if (contours) "Tanpa kontur" else "Dengan kontur") { contours=!contours }
                }
                Sub("Atur area lalu ketuk gembok. Peta kembali menghadap utara.",Modifier.padding(12.dp))
            } else Sub("Peta terkunci • ketuk gembok untuk menggeser",Modifier.padding(12.dp))
        }
    }
}
