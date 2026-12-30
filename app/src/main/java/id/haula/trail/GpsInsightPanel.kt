package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
internal fun InsightPanel(h:Hike,live:Live,fresh:Boolean) {
    val v=hub
    val db=repo
    val status=live.insight
    var open by rememberSaveable(h.id){ mutableStateOf(v.dest.tool in listOf("H11","H12","H14","H15","H16","H17","H18")) }
    SwitchRow("Pantau kualitas GPS",open,status.label(fresh)) { open=it }
    if (!open) return
    val color=if (fresh) accent else muted
    val weakBar=if(fresh)warn else muted
    val stats=remember(status.readings){ status.readings.summary() }
    val empty=muted
    val at=live.acceptedAt
    val age by produceState(0L,at) {
        if (at!=null) while (isActive) {
            value=(android.os.SystemClock.elapsedRealtime()-at).coerceAtLeast(0L)/1000
            delay(1000)
        }
    }
    Metrics("Usia" to if (at==null) "—" else "$age dtk","Konsisten" to status.consistent.toString(),
        "Satelit" to if (!fresh || status.visible==null || status.satellites==null) "—" else "${status.satellites}/${status.visible}")
    if(stats!=null) {
        Cap("${status.readings.size} bacaan terakhir")
        Metrics("Median ±" to meters(stats.median),"Panduan" to "${stats.used}/${status.readings.size}",
            "Jeda panjang" to stats.gaps.toString())
        Canvas(Modifier.fillMaxWidth().height(48.dp)) {
            val w=size.width/24
            status.readings.forEachIndexed { i,reading ->
                val hgt=(1-reading.error.coerceIn(0.0,50.0).toFloat()/50f)*size.height
                val x=(i+.5f)*w
                if(reading.gap)drawLine(weakBar,Offset(x-w*.48f,0f),Offset(x-w*.48f,size.height),1.dp.toPx())
                val shade=when { !reading.used -> empty.copy(alpha=.6f);reading.error<=12 -> color;else -> weakBar }
                drawLine(shade,Offset(x,size.height),Offset(x,size.height-max(3f,hgt)),w*.66f)
            }
        }
        if(fresh && stats.trend.isNotEmpty())Txt(stats.trend+" • 6 bacaan terakhir",13,ink,bold)
        Sub("Batang tinggi berarti galat lebih kecil. Batang redup dilewati untuk panduan. Garis pemisah menandai jeda panjang.")
        if(status.motion.isNotBlank()) Sub(status.motion)
    }
    Sub("Stabil memerlukan dua bacaan konsisten, ketelitian terakhir hingga 12 m dan, bila tersedia, empat satelit terpakai. Ini perkiraan penerimaan.")
    if (live.progress?.alternative!=null) Note("Ada dua kemungkinan posisi di GPX. Periksa arah dan jarak lintasan.",true)
    for ((label,p) in listOf("Posisi andal terakhir" to h.reliable,"Terakhir sesuai jalur" to h.onCourse))
        if (p!=null && p.valid()) Item(label,coords(p)+" • "+dateText(p.time,"d MMM HH:mm:ss"),I.Place) {
            v.push(Screen.MAP,h.id,"survey",p)
        }
    Link("Pengaturan lapangan") { v.push(Screen.FIELD_OPTIONS) }
    val archive=lib.history
    val history=remember(archive,h.navigationId){ archive.signalHistoryFor(h) }
    if (history.size>=2) {
        val zones by produceState<List<WeakZone>?>(null,h.id,h.navigationId,history) {
            value=null
            value=withContext(Dispatchers.Default) {
                val grid=SignalAtlas()
                history.forEach { ensureActive();grid.add(db.points(it.id,true)) }
                grid.result()
            }
        }
        val weak=zones
        if (weak==null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            val fix=live.fix?.takeIf {fresh}
            val ordered=remember(weak,fix){ if (fix==null) weak else weak.sortedBy { distance(fix,it.at) } }
            Cap("Zona penerimaan lemah")
            Sub(if(h.navigationId.isEmpty())"Riwayat seluruh jalur" else "Perjalanan dengan jalur akhir yang sama")
            Sub("Petak sekitar 110 m • ${weak.size} zona dari ${history.size} perjalanan. Sedikitnya dua kunjungan dengan separuh bacaan di atas 25 m. Area tanpa posisi tidak terpetakan.")
            ordered.take(4).forEach { zone->
                Item(coords(zone.at),"${zone.bad} dari ${zone.visits} kunjungan • pusat petak",I.Map) {
                    v.push(Screen.MAP,h.id,"survey",zone.at)
                }
            }
        }
    } else Sub("Zona penerimaan lemah memerlukan dua rekaman sebelumnya di jalur ini.")
}
