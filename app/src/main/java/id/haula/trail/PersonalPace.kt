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
private fun studyTrips():TrailHabits? {
    val db=repo
    val hikes=lib.history.take(24)
    val result by key(hikes) { produceState<TrailHabits?>(null) {
        value=withContext(Dispatchers.Default) {
            val work=TrailHabits()
            for (h in hikes) {
                ensureActive()
                work.add(h,db.path(h.id)) { ensureActive() }
            }
            work
        }
    } }
    if (result==null) LinearProgressIndicator(Modifier.fillMaxWidth())
    return result
}

@Composable
internal fun TrailTrends() {
    val v=hub
    var open by rememberSaveable {mutableStateOf(v.dest.tool in listOf("H39","H40","H41","H43","H44"))}
    Panel {
        SwitchRow("Laju dan istirahat",open,"Bandingkan medan, berat tas dan perubahan ritme.") {open=it}
        if (!open) return@Panel
        val study=studyTrips() ?: return@Panel
        if (study.trips.isEmpty()) {
            Sub("Perlu rekaman dengan waktu, elevasi dan sedikitnya 100 m berjalan berurutan.")
            return@Panel
        }
        var band by rememberSaveable { mutableIntStateOf(1) }
        Pick("Jenis medan",gradeLabels[band],gradeLabels) {band=it}
        val trips=study.trips.filter {band in it.values}
        val pace=study.pace(band)
        if (pace!=null) {
            Metrics("Menit/km" to num(pace.typical,1),"Kisaran" to "${num(pace.fast,1)}–${num(pace.slow,1)}",
                "Perjalanan" to pace.trips.toString())
        } else Sub("Perlu dua rekaman yang berbeda di medan ini untuk membentuk kisaran.")
        if (trips.size>=4) {
            val n=(trips.size/2).coerceAtMost(5)
            val new=trips.take(n).map { it.values.getValue(band) }.mid()
            val old=trips.drop(n).take(n).map { it.values.getValue(band) }.mid()
            val d=(new/old-1)*100
            Sub("$n terakhir dibanding $n sebelumnya • "+
                if (abs(d)<1) "hampir sama" else "waktu per km ${num(abs(d),1)}% "+(if (d<0) "lebih singkat" else "lebih lama"))
        }
        Cap("Berat tas saat berangkat")
        for (group in 0..2) {
            val rates=trips.mapNotNull { t->
                val g=t.hike.knownLoad ?: return@mapNotNull null
                val b=when { g<5000 -> 0; g<10000 -> 1; else -> 2 }
                t.values[band].takeIf { b==group }
            }
            if (rates.isNotEmpty()) Sub(listOf("Di bawah 5 kg","5 hingga <10 kg","10 kg ke atas")[group]+
                " • ${num(rates.mid(),1)} mnt/km • ${rates.size} perjalanan")
        }
        Sub("Tas dengan berat tidak lengkap dilewati. Kondisi perjalanan lain juga memengaruhi laju.")
        study.rest()?.let {Sub("Jeda aktif per jam bergerak • ${num(it,1)} mnt. Termasuk waktu diam saat rekaman aktif.")}
        trips.take(4).forEach { trip->
            Item(trip.hike.name,dateText(trip.hike.started,"d MMM yyyy")+" • "+(trip.hike.knownLoad?.let(::mass) ?: "berat belum lengkap"),
                I.Timeline,num(trip.values.getValue(band),1)+" mnt/km") {v.push(Screen.REPORT,trip.hike.id)}
        }
        Cap("Lokasi sering melambat")
        val slower=remember(study) {study.slower()}
        if (slower.isEmpty()) Sub("Belum ada perlambatan berulang di tempat yang sama.")
        else {
            Sub("Sekurangnya dua perjalanan dengan waktu per km 25% lebih lama dari kebiasaan di medan serupa pada perjalanan itu.")
            slower.take(6).forEach { point->
                Item("${point.count} perjalanan • ${num(point.pace,1)} mnt/km",coords(point.at),I.Place) {
                    v.push(Screen.MAP,extra="Sering melambat",at=point.at)
                }
            }
        }
        Sub("Dari maksimal 24 rekaman terakhir. Bandingkan juga cuaca, jeda dan kondisi jalur.")
    }
}

@Composable
internal fun HeatPanel() {
    val v=hub
    var open by rememberSaveable { mutableStateOf(v.dest.tool=="S05") }
    val profile=lib.profile
    Panel {
        SwitchRow("Peta frekuensi perjalanan",open,"Lokasi yang dilewati berulang kali di 24 rekaman terakhir.") {open=it}
        if (!open) return@Panel
        val study=studyTrips() ?: return@Panel
        val all=remember(study) { study.heat() }
        if (all.isEmpty()) {
            Sub("Selesaikan satu rekaman untuk melihat peta ini.")
            return@Panel
        }
        var threshold by rememberSaveable {mutableIntStateOf(0)}
        InlineChoices(listOf("Semua","2+","3+"),threshold) {threshold=it}
        val points=remember(all,threshold) { all.filter {it.count>threshold} }
        if (points.isEmpty()) Sub("Belum ada lokasi dengan frekuensi tersebut.")
        else {
            val fit=remember(points) {points.map { it.at }}
            key(threshold) {
                MapSurface(Scene(profile,visits=points,dark=card.luminance()<.4f),Modifier.fillMaxWidth().height(335.dp),
                    fit.last(),14,fit=fit,fitInitially=fit.size>1,simple=true,tap={})
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                Tag("1 kali",white,Color(0xff006bbd))
                Tag("2 kali",white,Color(0xffa14e00))
                Tag("3+ kali",white,Color(0xffba1764))
            }
            Sub("${study.sessions} rekaman • sekali per perjalanan per kotak sekitar 55 m. Titik rapat tidak menambah jumlah.")
            if (study.truncated) Sub("Batas 16.000 kotak tercapai. Tampilan sebagian.",color=warn)
        }
    }
}

@Composable
internal fun SegmentForecast(trail:Trail) {
    val v=hub
    var open by rememberSaveable(trail.id) { mutableStateOf(v.dest.tool=="S04") }
    Panel {
        SwitchRow("Waktu pribadi per ruas",open,"Kisaran waktu berjalan tiap 500 m dari riwayatmu.") {open=it}
        if (!open) return@Panel
        val study=studyTrips() ?: return@Panel
        if (study.trips.size<2) {
            Sub("Perlu dua rekaman dengan waktu dan elevasi. Simulasi manual tetap tersedia di Jelajahi jalur.")
            return@Panel
        }
        val route by produceState<RouteIndex?>(null,trail) {
            value=withContext(Dispatchers.Default) {RouteIndex(trail.points) {ensureActive()}}
        }
        val r=route ?: return@Panel
        val splits=remember(r) {RouteSplits(r,500)}
        var page by rememberSaveable(trail.id) { mutableIntStateOf(0) }
        var kg by rememberSaveable {mutableStateOf("")}
        Field("Berat tas (kg), opsional",kg,number=true) {kg=it.take(6)}
        val load=kg.replace(',','.').toDoubleOrNull()?.takeIf {it.isFinite() && it>0}?.times(1000)
        val times=remember(study,splits,page,load) {
            (page until min(page+6,splits.count)).map {n->
                val part=splits.part(n)
                SegmentTime(part,study.timing(r,part,load))
            }
        }
        Sub("Durasi bergerak, tanpa jeda. Beban serupa berarti selisih hingga 2,5 kg di sedikitnya dua rekaman.")
        for ((part,range) in times) {
            val detail=range?.let {
                "${num(it.typical,1)} mnt • ${num(it.fast,1)}–${num(it.slow,1)} mnt • ≥${it.trips} perjalanan"+
                    if (it.matched) " • beban serupa" else " • semua beban"
            } ?: "Data kemiringan atau riwayat belum cukup"
            Item("${part.start.segment+1}  •  ${km(part.start.along)} – ${km(part.end.along)}",detail,I.Schedule) {
                v.push(Screen.EXPLORE,trail.id,extra=part.start.index.toString())
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            if (page>0) Link("Sebelumnya") {page=(page-6).coerceAtLeast(0)}
            if (page+6<splits.count) Link("Selanjutnya") {page+=6}
        }
        Sub("Ruas terpisah dihitung sendiri. Kisaran menggambarkan pengalaman sebelumnya, tanpa jaminan waktu tiba.")
    }
}

@Composable
internal fun partnerMark(id:String,live:Live,h:Hike):Pair<CompanionMark?,String> {
    val db=repo
    val prior by key(id) { produceState<RelativeLog?>(null) {
        if (id.isNotBlank()) value=withContext(Dispatchers.Default) { RelativeLog(db.path(id),true) }
    } }
    val log=prior ?: return null to "Menyiapkan rekaman…"
    val start=live.points.firstOrNull()?.time ?: return null to "Menunggu titik awal."
    val elapsed=(live.points.lastOrNull()?.time ?: start)-start
    val mark=log.companion(elapsed,h.length)
    val detail=when {
        !log.valid -> "Waktu rekaman pembanding tidak lengkap."
        elapsed>log.duration -> "Pembanding sudah selesai."
        mark==null -> "Jeda atau celah pada rekaman pembanding."
        abs(mark.difference)<5 -> "Jarak hampir sama"
        else -> trailDistance(abs(mark.difference))+(if (mark.difference>0) " lebih jauh" else " lebih pendek")
    }
    return mark to detail
}

@Composable
internal fun PlanReview(h:Hike) {
    val delta=h.observedPlanDelta ?: return
    Sub("Target aktif ${durationText(h.plannedMinutes)} • aktual ${durationText((h.activeTime/60000.0).roundToLong())}")
    Sub(when {
        delta==0L -> "Sesuai waktu rencana"
        delta>0 -> durationText(delta)+" lebih lama"
        else -> durationText(-delta)+" lebih singkat"
    }+" • jeda manual tidak dihitung.")
}
