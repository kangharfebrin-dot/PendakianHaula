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
import android.os.BatteryManager

@Composable
internal fun SavedCheck(h:Hike,pts:List<Geo>,urgent:Boolean=false) {
    val v=hub
    val db=repo
    var open by rememberSaveable(h.id) { mutableStateOf(urgent || v.dest.tool in listOf("H30","H37")) }
    Panel {
        SwitchRow("Periksa rekaman",open,"Cocokkan titik tersimpan, waktu dan jarak.") {open=it}
        if (open) {
            val report by produceState<TrackCheck?>(null,h.id,pts) {
                value=withContext(Dispatchers.Default) { h.inspectSaved(pts) }
            }
            val r=report
            if (r==null) LinearProgressIndicator(Modifier.fillMaxWidth()) else {
                val assessed=when {
                    r.count==0 -> "Belum ada titik tersimpan"
                    !r.matching -> "Periksa perbedaan data sebelum lanjut"
                    h.acceptedCount==null -> "Jarak sesuai • jumlah acuan lama tidak tersedia"
                    else -> "Jumlah titik dan jarak sesuai"
                }
                Txt(assessed,14,if (r.matching) accent else warn,bold)
                Metrics("Di arsip" to r.count.toString(),"Dihitung" to trailDistance(r.length),"Selisih" to meters(r.difference))
                Sub("${r.breaks} batas segmen • ${r.longGaps} jeda >3 menit dalam segmen • ${r.clockErrors} urutan waktu bermasalah")
                if (r.longGaps>0) Sub("Jeda dapat terjadi saat berhenti. Periksa kembali garis pada peta.")
            }
            val tail by produceState<TailCopy?>(null,h.id) {
                value=withContext(Dispatchers.IO) { db.flush();db.tail.read()?.takeIf { it.belongsTo(h) } }
            }
            val copy=tail
            if (copy!=null) {
                Cap("Salinan jejak terakhir")
                Sub("${copy.points.size} titik • "+dateText(copy.points.last().time,"d MMM HH:mm:ss"))
                val more=copy.points.last().time>(pts.lastOrNull()?.time ?: 0L)
                if (more) Note("Salinan lebih baru dari arsip. Simpan terpisah sebelum melanjutkan.",true)
                if (copy.points.size>1 && copy.route().drop(1).any { !it.start }) {
                    Action("Simpan salinan sebagai jalur",I.Save,alt=true) {
                        val saved=Trail(h.name+" • pemulihan",copy.route(),note="Cuplikan terakhir, tidak mewakili seluruh perjalanan.")
                        db.save(saved)
                        v.push(Screen.ROUTE,saved.id)
                    }
                } else Link("Lihat titik salinan") { v.push(Screen.MAP,at=copy.points.last(),extra="Jejak terakhir") }
                Sub("Salinan terpisah hingga 256 titik diganti saat rekaman baru dimulai. Rekaman asli tidak ditimpa.")
            }
        }
    }
}

@Composable
internal fun LiveCheck(h:Hike,live:Live) {
    val db=repo
    val failure by db.tailProblem.collectAsStateWithLifecycle()
    var message by remember(h.id) { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    if (failure) Note("Salinan jejak gagal ditulis. Periksa penyimpanan HP.",true)
    Link("Verifikasi titik di penyimpanan") {
        message="Membaca arsip…"
        val current=live.points
        scope.launch {
            val persisted=db.path(h.id)
            val same=withContext(Dispatchers.Default) { persisted.size>=current.size &&
                current.indices.all { i->persisted[i]==current[i] } }
            message=when {
                current.isEmpty() -> "Belum ada titik untuk diperiksa"
                same -> "${current.size} titik saat diperiksa cocok dengan arsip"
                else -> "Ada perbedaan. Periksa ruang kosong dan salinan jejak."
            }
        }
    }
    if (message.isNotBlank()) Sub(message)
}

@Composable
internal fun PowerDestination(h:Hike,live:Live,track:List<Geo>,match:Match?) {
    if (match==null || match.alternative!=null || live.offRoute || h.paused) return
    val ctx=LocalContext.current
    val charging=remember(live.battery,h.powerReset) {
        runCatching { ctx.getSystemService(BatteryManager::class.java).isCharging }.getOrDefault(true)
    }
    val end=remember(track,match.index) { (match.index+1..track.lastIndex).firstOrNull { track[it].start } }
    val along=remember(end,track) { end?.let{ Course(track).cumulative[it-1] } }
    val forecast=predictPower(h,live.battery,(along ?: match.total)-match.covered,charging)
    Cap(if (end==null) "Daya sampai tujuan GPX" else "Daya sampai batas segmen")
    if (forecast!=null) {
        Metrics("Sisa waktu" to durationText(forecast.eta.toLong()),"Daya" to durationText(forecast.minutes.toLong()),
            "Saat tiba" to if (forecast.reserve<=0) "Habis" else "${forecast.reserve}%")
        if (forecast.limited) Note("Cadangan daya diperkirakan tipis. Periksa kebutuhan daya perjalanan.",true)
        Sub("Proyeksi dari laju dan daya seluruh HP selama rekaman, tanpa tambahan waktu istirahat.")
    } else Sub(if (charging || h.powerReset) "Estimasi ditahan karena ada pengisian daya."
        else "Menunggu 250 m, 10 menit aktif dan penurunan dua poin baterai.")
}

@Composable
internal fun OrientationPage() {
    val v=hub
    val db=repo
    val data=lib
    val h=data.current
    val live by db.live.collectAsStateWithLifecycle()
    val recording by db.recording.collectAsStateWithLifecycle()
    val fresh=recording && currentRecordedPosition(live) && h?.paused==false
    val points by produceState<List<Geo>>(emptyList(),h?.id,recording) {
        value=if (!recording && h!=null) db.path(h.id) else emptyList()
    }
    val actual=if (recording) live.points else points
    val latest=live.fix ?: actual.lastOrNull()
    val known=listOfNotNull(h?.reliable?.let { "GPS andal terakhir" to it },
        h?.onCourse?.let { "Terakhir sesuai jalur" to it },actual.firstOrNull()?.let { "Awal jejak" to it })
    val back by db.backtrack.collectAsStateWithLifecycle()
    val route=back.ifEmpty { data.trail(h?.navigationId.orEmpty())?.points.orEmpty() }
    val fallback=data.trail(h?.escapeTrail.orEmpty().ifBlank { data.plan(h?.plan.orEmpty())?.escapeTrail.orEmpty() })
    val ctx=LocalContext.current
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val anchor=known.getOrNull(chosen)
    Page("Mode tersesat") {
        Panel(bg=Deep) {
            Cap(if (fresh) "GPS saat ini" else "GPS terakhir",Lime)
            Txt(latest?.let(::coords) ?: "Belum ada posisi",22,white,bold)
            if (latest!=null) Sub(dateText(latest.time,"d MMM HH:mm:ss")+" • "+live.insight.label(fresh),color=white)
            if (!fresh) Sub("Arah dari posisi lama dinonaktifkan.",color=Lime)
        }
        if (latest!=null) {
            if (known.isNotEmpty()) Choices(known.map { it.first },chosen) {chosen=it}
            MapSurface(Scene(data.profile,reference=route,path=actual,position=latest,lastKnown=!fresh,
                target=anchor?.second,dark=card.luminance()<.4f),Modifier.fillMaxWidth().height(295.dp),
                latest,16,fit=listOfNotNull(latest,anchor?.second),fitInitially=anchor!=null && distance(latest,anchor.second)>80)
            if (anchor!=null) Sub(anchor.first+" • "+coords(anchor.second)+" • "+dateText(anchor.second.time,"HH:mm:ss"))
        }
        Panel {
            CompassPanel(latest.takeIf { fresh },anchor?.second)
            Sub("Arah ke acuan berupa garis lurus. Lihat jejak dan batas segmen untuk memeriksa lintasan.")
        }
        if (recording && h!=null && !h.paused && actual.size>1) {
            if (h.returnCount==0) Action("Kembali lewat jejak",I.Undo) {
                v.ask("Ikuti jejak pulang?","Gunakan jejak yang tersimpan sampai titik ini.","Ikuti") {
                    ctx.trackAction("RETURN")
                    v.root(Screen.TRACK)
                }
            } else Action("Buka jejak pulang",I.Map) { v.root(Screen.TRACK) }
        } else if (h!=null && !recording) SavedCheck(h,actual,true)
        if (recording && h!=null) ExitControl(h)
        if (fallback!=null) Item("Jalur keluar cadangan",fallback.name,I.Route) {v.push(Screen.ROUTE,fallback.id)}
        Action("Buka informasi darurat",I.HealthAndSafety,orange=true) {
            if (v.stack.getOrNull(v.stack.lastIndex-1)?.page==Screen.SAFETY) v.back() else v.push(Screen.SAFETY)
        }
    }
}

@Composable
internal fun TrainingPage() {
    val profile=lib.profile
    var event by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable(event) { mutableIntStateOf(-1) }
    var cursor by rememberSaveable(event) { mutableFloatStateOf(.65f) }
    val trail=remember { List(65) { i->Geo(-7.46+i*.00008,110.44+sin(i/15.0)*.0008) } }
    val i=(cursor*64).roundToInt()
    val last=if (event==0) min(22,i) else i
    val mock=remember(last,event) { trail.take(last+1).mapIndexed { j,g->
        if (event==1 && j>21) g.copy(lon=g.lon+.000044*(j-21)) else g } }
    val point=mock.last()
    val choices=when(event) {
        0 -> listOf("Menganggap indikator masih bergerak","Periksa usia posisi dan acuan terakhir")
        1 -> listOf("Periksa titik terakhir sesuai GPX","Anggap garis lurus pasti bisa dilalui")
        else -> listOf("Membuka simulasi 3D","Tinjau daya dan gunakan tampilan hemat")
    }
    val correct=if (event==1) 0 else 1
    Page("Latihan kondisi darurat") {
        Tag("SIMULASI • tidak disimpan",Deep,Lime)
        InlineChoices(listOf("GPS hilang","Melenceng","Daya rendah"),event){ event=it }
        MapSurface(Scene(profile,reference=trail,path=mock,position=point,lastKnown=event==0 && i>22,
            off=event==1 && i>32,previewTools=true),Modifier.fillMaxWidth().height(246.dp),
            point,15,trail,simple=true,hold={},tap={})
        Slider(cursor,{cursor=it})
        val offset=Course(trail).locate(point)?.offset
        Txt(when(event) {
            0->if (i>22) "Posisi terakhir • ${(i-22)*6} detik lalu" else "GPS tersedia"
            1->"Selisih dengan GPX • "+meters(offset)
            else->"Baterai simulasi • ${max(1,29-i/2)}%"
        },16,ink,bold)
        Sub("Geser waktu hingga akhir. Tindakan apa yang akan kamu pilih dalam skenario ini?")
        choices.forEachIndexed { n,label->Action(label,alt=answer!=n) { answer=n } }
        if (answer>=0) Note(if (answer==correct) "Pilihan sesuai. "+choices[correct]+"."
            else "Periksa kembali. "+choices[correct]+".",answer!=correct)
        Sub("Data buatan. Tidak mengirim peringatan, membaca GPS, atau mengubah rekaman.")
    }
}
