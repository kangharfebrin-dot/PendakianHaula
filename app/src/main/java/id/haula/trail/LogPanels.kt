package id.haula.trail

import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.*
import kotlinx.coroutines.*
import kotlin.math.*

@Composable
internal fun ReportInsights(h:Hike,samples:List<Sample>,pts:List<Geo>,track:Trail?,pins:List<Pin>) {
    val tool=hub.dest.tool
    var open by rememberSaveable(h.id) { mutableStateOf(tool in setOf("B02","F06","P04","P07","B19")) }
    var tab by rememberSaveable(h.id) { mutableIntStateOf(when(tool) {
        "F06" -> 1
        "P04" -> 2
        "P07" -> 3
        "B19" -> 4
        else -> 0
    }) }
    Panel {
        SwitchRow("Analisis rekaman",open,"Mutu GPS, kunjungan pos, lintas hari dan perbandingan waktu.") { open=it }
        if (open) {
            FeatureTabs(listOf("GPS","Sinyal & daya","Pos","Per hari","Dua jejak"),tab) { tab=it }
            when (tab) {
                0 -> SampleReview(samples,pts,h.id)
                1 -> ReceptionPanel(h,samples)
                2 -> VisitReview(h,samples,pins,track)
                3 -> DailyReview(h,pts)
                else -> DoubleReplay(h,pts)
            }
        }
    }
}

@Composable
private fun SampleReview(samples:List<Sample>,points:List<Geo>,hike:String) {
    val v=hub
    var reason by rememberSaveable { mutableStateOf("") }
    var threshold by rememberSaveable { mutableIntStateOf(2) }
    val limit=listOf(10,25,48)[threshold]
    val filtered=remember(samples) { samples.filter { it.reason.isNotBlank() } }
    val reasons=remember(filtered) { listOf("")+filtered.map { it.reason }.distinct() }
    val count=remember(samples,limit) { samples.count { it.accuracy in .01..limit.toDouble() } }
    Metrics("Bacaan" to samples.size.toString(),"Disimpan" to (samples.size-filtered.size).toString(),
        "Disaring" to filtered.size.toString())
    Cap("Simulasi ambang akurasi")
    Choices(listOf("10 m","25 m","48 m"),threshold) { threshold=it }
    Sub("$count bacaan di dalam ambang. Hanya simulasi akurasi, tanpa filter gerak dan lonjakan. Rekaman tetap utuh.")
    val timing by produceState<SampleTiming?>(null,samples) {
        value=withContext(Dispatchers.Default) { observationTiming(samples) }
    }
    timing?.let { time ->
        if(time.rawGap!=null) {
            Cap("Sela terlama dalam satu segmen")
            Metrics("Bacaan HP" to shortGap(time.rawGap),
                "Titik tersimpan" to shortGap(time.savedGap),
                "Koordinat sama" to time.repeated.toString())
            if(time.repeated>0) Sub("Posisi berulang hingga "+shortGap(time.held)+
                ". Bisa terjadi ketika berhenti atau saat HP belum memperbarui posisi.")
            if(time.savedGap!=null && time.savedGap>max(25_000L,3*time.rawGap))
                Sub("HP tetap memberi bacaan di antara sebagian titik yang disimpan. Periksa daftar hasil penyaringan di bawah.")
            time.initialSpeed?.let { speed ->
                Note("Laju awal "+num(speed,1)+" km/j dihitung dari dua titik berdekatan waktunya. Bandingkan dengan grafik Laju stabil.")
            }
        }
    }
    MapComparison(points,hike)
    if (filtered.isEmpty()) return
    Pick("Alasan",reason.ifEmpty { "Semua" },reasons.map { it.ifEmpty { "Semua" } }) { reason=reasons[it] }
    val rows=remember(filtered,reason) { filtered.filter { reason=="" || it.reason==reason } }
    var page by remember(reason) { mutableIntStateOf(0) }
    val last=(rows.size-1).coerceAtLeast(0)/6
    val current=min(page,last)
    rows.subList(current*6,min(rows.size,current*6+6)).forEach { s ->
        val speed=s.speed?.let { num(it*3.6,1)+" km/j" } ?: "laju —"
        Item(s.reason, dateText(s.time,"dd MMM HH:mm:ss")+" • ±"+meters(s.accuracy)+" • "+speed,I.GpsNotFixed) {
            v.push(Screen.MAP,extra=s.reason,at=s.geo())
        }
    }
    if (last>0) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap) {
        Glyph(I.ChevronLeft,"Bacaan sebelumnya") { page=max(0,current-1) }
        Sub("${current+1} / ${last+1}")
        Glyph(I.ChevronRight,"Bacaan berikutnya") { page=min(last,current+1) }
    }
}

@Composable
private fun VisitReview(h:Hike,samples: List<Sample>,pins:List<Pin>,track:Trail?) {
    val candidates=remember(pins,track) { pins+track?.pins.orEmpty() }
    if (candidates.isEmpty()) { Sub("Belum ada penanda perjalanan atau waypoint rencana.");return }
    val visits by produceState<List<Visit>?>(null,samples,candidates) {
        value = withContext(Dispatchers.Default) { visits(samples,candidates) { ensureActive() } }
    }
    val list=visits
    if (list==null) { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    Sub("${list.size} kunjungan perkiraan • masuk ≤30 m, keluar >55 m. Tiba dan berangkat mengikuti bacaan pertama dan terakhir. Kurang dari 15 detik ditandai ragu.")
    var cap by remember { mutableIntStateOf(8) }
    var correcting by remember { mutableStateOf<Visit?>(null) }
    list.take(cap).forEach { visit ->
        val (a,b)=visit.corrected(h.visitTimes)
        Item(visit.pin.name, dateText(a,"dd MMM HH:mm:ss")+" – "+dateText(b,if (dateText(a)==dateText(b)) "HH:mm:ss" else "dd MMM HH:mm:ss"),
            I.Edit, when { visit.key in h.visitTimes -> "Dikoreksi"; visit.tentative -> "Ragu"; else -> clock(b-a) }) { correcting=visit }
    }
    if (list.size>cap) Link("Tampilkan lagi") { cap+=8 }
    correcting?.let { visit -> VisitEditor(h,visit) { correcting=null } }
}

@Composable
private fun VisitEditor(h:Hike, visit:Visit, close:()->Unit) {
    val ctx=LocalContext.current
    val db=repo
    val (start,end)=visit.corrected(h.visitTimes)
    var a by remember { mutableLongStateOf(start) }
    var b by remember { mutableLongStateOf(end) }
    val zone=ZoneId.systemDefault()
    fun edit(ms:Long,set:(Long)->Unit) {
        val current=Instant.ofEpochMilli(ms).atZone(zone)
        TimePickerDialog(ctx,{_,hour,minute ->
            set(current.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli())
        },current.hour,current.minute,true).show()
    }
    val ok=a<=b && a>=h.started-60000 && b<=h.end+60000
    AlertDialog(onDismissRequest=close,containerColor=card,title={Title(visit.pin.name)},text={
        Column(verticalArrangement=gap) {
            Item("Tiba",dateText(a,"d MMM HH:mm:ss"),I.Schedule) { edit(a) { a=it } }
            Item("Berangkat",dateText(b,"d MMM HH:mm:ss"),I.Schedule) { edit(b) { b=it } }
            if (!ok) Sub("Periksa urutan waktu dan batas rekaman.",color=warn)
            Sub("Koreksi hanya berlaku di laporan. Tanggal mengikuti kunjungan asli.")
            if (visit.key in h.visitTimes) Link("Pulihkan waktu GPS") {
                db.updateHike(h.id) { it.copy(visitTimes=it.visitTimes-visit.key) }
                close()
            }
        }
    },confirmButton={ if (ok) Link("Simpan") {
        db.updateHike(h.id) { it.copy(visitTimes=it.visitTimes+(visit.key to listOf(a,b))) }
        close()
    }},dismissButton={ Link("Batal",click=close) })
}

@Composable
private fun DailyReview(h:Hike,pts:List<Geo>) {
    val db=repo
    val history=lib.history
    val others=remember(history,h) { history.filter { it.id!=h.id && h.plan.isNotEmpty() && it.plan==h.plan } }
    var group by rememberSaveable { mutableStateOf(false) }
    if (others.isNotEmpty()) SwitchRow("Gabungkan sesi satu rencana",group,"${others.size+1} rekaman, tanpa menghubungkan antarsesi.") { group=it }
    val days by key(group,others,pts) { produceState<List<WalkDay>?>(null) {
        val zone=ZoneId.systemDefault()
        val rows = withContext(Dispatchers.Default) { dayLog(listOf(pts),zone) }.associateBy { it.day }.toMutableMap()
        if (group) for (other in others) {
            val points=db.path(other.id)
            withContext(Dispatchers.Default) { dayLog(listOf(points),zone) }.forEach { d ->
                val a=rows.getOrPut(d.day) { WalkDay(d.day) }
                a.meters+=d.meters; a.fixes+=d.fixes; a.walkingMs+=d.walkingMs; a.gaps+=d.gaps
            }
        }
        value=rows.values.sortedBy { it.day }
    } }
    val rows=days
    if (rows==null) { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    if (rows.isEmpty()) Sub("Belum ada titik dengan waktu yang dapat digunakan.")
    val longest=rows.maxOfOrNull { it.meters } ?: 0.0
    rows.take(366).forEach {
        Item(dateText(it.day.toString()),"${it.fixes} titik • "+clock(it.walkingMs),I.CalendarMonth,km(it.meters))
        Gauge(it.meters,longest)
    }
    Sub("Zona jam HP. Jarak dan waktu antartitik tidak mencakup jeda segmen atau celah >3 menit. Penyeberangan tengah malam dibagi menurut durasi.")
}

@Composable
private fun DoubleReplay(h:Hike,pts:List<Geo>) {
    val db=repo
    val options=lib.history.filter { it.id!=h.id && it.length>0 }
        .sortedByDescending { h.trail.isNotBlank() && it.trail==h.trail }
    if (options.isEmpty() || pts.size<2) { Sub("Diperlukan dua rekaman dengan titik dan waktu.");return }
    var choice by rememberSaveable { mutableStateOf("") }
    var pauses by rememberSaveable { mutableStateOf(true) }
    val other=options.find { it.id==choice }
    Pick("Bandingkan dengan",other?.name ?: "Pilih rekaman",options.map { it.name+" • "+dateText(it.started) }) { choice=options[it].id }
    if (other==null) return
    if (other.trail.isBlank() || h.trail!=other.trail) Sub("Kesamaan rute belum diketahui. Perbandingan mengikuti jarak masing-masing.")
    SwitchRow("Sertakan jeda",pauses,"Saat data terputus, jarak ditandai kosong sampai titik berikutnya.") { pauses=it }
    val pair by key(choice,pauses) { produceState<Pair<RelativeLog,RelativeLog>?>(null) {
        val second=db.path(choice)
        value=withContext(Dispatchers.Default) { RelativeLog(pts,pauses) to RelativeLog(second,pauses) }
    } }
    val logs=pair
    if (logs==null) { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    if (!logs.first.valid || !logs.second.valid) { Sub("Waktu rekaman tidak lengkap atau tidak berurutan.");return }
    key(logs) { CompareClock(h,other,logs.first,logs.second) }
}

@Composable
private fun CompareClock(a:Hike,b:Hike,first:RelativeLog,second:RelativeLog) {
    val full=max(first.duration,second.duration)
    val far=max(first.meters(full)!!,second.meters(full)!!)
    var fraction by rememberSaveable(a.id,b.id) { mutableFloatStateOf(0f) }
    var rate by rememberSaveable { mutableIntStateOf(1) }
    var play by remember { mutableStateOf(false) }
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,event -> if (event==Lifecycle.Event.ON_PAUSE) play=false }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(play,rate) {
        var last=0L
        while (play) withFrameNanos { time ->
            if (last!=0L) fraction=min(1f,fraction+(time-last).coerceIn(0,50000000)/90000000000f * (if (rate==0) .5f else if (rate==2) 2f else 1f))
            last=time
            if (fraction>=1f) play=false
        }
    }
    // Limit distance text/layout to ten updates per second. The slider can
    // still move at the display cadence and scrubbing remains exact.
    val stamp by remember { derivedStateOf {
        val time = (fraction.toDouble()*full).toLong()
        if (!play || fraction>=1f) time else (fraction*900).toInt()*full/900
    } }
    val d1=first.meters(stamp)
    val d2=second.meters(stamp)
    ReplayPairMap(first,second) { (fraction.toDouble()*full).toLong() }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap) {
        Glyph(if (play) I.Pause else I.PlayArrow,if (play) "Jeda dua jejak" else "Putar dua jejak") {
            if (fraction>=1f) fraction=0f
            play=!play
        }
        Txt(clock(stamp)+" / "+clock(full),13,ink,bold,Modifier.weight(1f))
        Link(listOf("0,5×","1×","2×")[rate]) { rate = (rate+1)%3 }
    }
    ReplaySlider({ fraction }) { play=false;fraction=it }
    listOf(a.name to d1,b.name to d2).forEachIndexed { i,(name,distance) ->
        val firstTrack = i==0
        val done = stamp >= if (firstTrack) first.duration else second.duration
        val tag = if (firstTrack) "A" else "B"
        val color = if (firstTrack) accent else if (card.luminance() < .4f) Color(0xffd5afff) else Color(0xff7434a5)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
            Tag(tag,white,if (firstTrack) Color(0xff006948) else Color(0xff7434a5))
            Txt(name,13,ink,bold,Modifier.weight(1f),lines=2)
            Txt(distance?.let { km(it)+(if (done) " • Tiba" else "") } ?: "Jeda",12,color,bold)
        }
        if (distance!=null) Gauge(distance,far,color)
    }
    if (d1!=null && d2!=null) Sub("Selisih jarak • "+trailDistance(abs(d1-d2)))
    else Sub("Tidak ada posisi yang bisa dibandingkan saat jeda.")
}

@Composable
private fun ReplayPairMap(a: RelativeLog, b: RelativeLog, time: () -> Long) {
    val both = remember(a,b) { a.path + b.path }
    var map by remember { mutableStateOf<HaulaMap?>(null) }
    val clock by rememberUpdatedState(time)
    LaunchedEffect(map,a,b) {
        val view = map ?: return@LaunchedEffect
        snapshotFlow { clock() }.collect { t -> view.comparePositions(a.at(t),b.at(t)) }
    }
    Box(Modifier.fillMaxWidth().height(236.dp).semantics { contentDescription = "Peta dua rekaman" }) {
        MapSurface(Scene(lib.profile,path=a.path,secondary=b.path,previewTools=true,dark=card.luminance()<.4f),
            Modifier.fillMaxSize(),both.first(),13,both,simple=true,ready={ map=it },hold={},tap={})
        Glyph(I.ZoomOutMap,"Tampilkan kedua jejak",card,sz=44) { map?.fit(both) }
    }
}

@Composable
private fun ReplaySlider(position: () -> Float, seek: (Float) -> Unit) {
    Slider(position(),seek)
}

@Composable
internal fun PaceCard(exclude:String,apply:(PaceHint)->Unit) {
    val history=lib.history.filter { it.id!=exclude && it.length>=300 }.take(12)
    if (history.isEmpty()) return
    val db=repo
    var open by rememberSaveable { mutableStateOf(false) }
    SwitchRow("Pelajari laju pribadi",open,"Gunakan hingga 12 pendakian terakhir di perangkat.") { open=it }
    if (!open) return
    val estimate by key(history) { produceState<Pair<PaceHint?,PaceCheck?>?>(null) {
        val study=PaceReview()
        for (h in history) {
            val points=db.path(h.id)
            withContext(Dispatchers.Default) { study.add(h,points) }
        }
        value=withContext(Dispatchers.Default) { study.result() }
    } }
    val hint=estimate?.first
    if (estimate==null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (hint==null) Sub("Belum cukup bacaan datar dengan waktu dan elevasi. Gunakan skenario manual.")
    else {
        Sub("${hint.sessions} perjalanan • ${hint.windows} ruas. Datar ${num(hint.level,1)} km/j • turun "+
            (hint.descent?.let { num(it,1)+" km/j" } ?: "—"))
        Sub("Naik per 100 m • "+(hint.climb?.let { "$it mnt" } ?: "tetap manual")+" • jeda ${hint.rests} mnt per jam aktif.")
        estimate?.second?.let { test ->
            Sub("Uji satu perjalanan terpisah dari ${test.trainedOn} perjalanan sebelumnya. Perkiraan "+
                durationText(test.predicted)+" • aktif "+durationText(test.actual)+".")
        } ?: Sub("Belum cukup perjalanan terpisah untuk menguji perkiraan.")
        Link("Terapkan nilai terdekat") { apply(hint) }
    }
}

@Composable
private fun MapComparison(points:List<Geo>,hike:String) {
    if(points.size<2) return
    val assets=LocalContext.current.assets
    val v=hub
    val scope=rememberCoroutineScope()
    var busy by remember(points) { mutableStateOf(false) }
    var result by remember(points) { mutableStateOf<TraceReview?>(null) }
    var failed by remember(points) { mutableStateOf(false) }
    val summary=result
    if(busy) {
        Sub("Memeriksa setapak di sekitar jejak…")
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if(summary==null) {
        Link("Bandingkan dengan setapak peta") {
            busy=true
            scope.launch {
                try { result=assets.compareRecorded(points) }
                catch(stop:CancellationException) { throw stop }
                catch(_:Exception) { failed=true }
                finally { busy=false }
            }
        }
        if(failed) Sub("Peta belum dapat diperiksa. Coba lagi setelah menutup tampilan lain.")
    } else {
        Cap("Selisih dengan setapak")
        if(summary.checked>0) {
            Metrics("Ada acuan" to summary.checked.toString(),
                "Median" to (num(summary.median!!,1)+" m"),">25 m" to summary.over25.toString())
            val at=summary.farthest
            if(at!=null) Link("Tinjau selisih terbesar • "+meters(summary.farthestGap)) {
                v.push(Screen.MAP,hike,"survey",at=at)
            }
        }
        val checked=summary.checked+summary.outside
        Sub("Diperiksa $checked dari ${summary.total} titik. ${summary.outside} tanpa setapak dalam 75 m. Angka selisih hanya memakai titik dengan acuan.")
        if(summary.skipped>0) Sub("${summary.skipped} sampel tidak dapat diperiksa.")
        Sub("Selisih dapat berasal dari GPS, jalur yang berbeda atau peta yang belum lengkap. Jejak asli tetap utuh.")
    }
}
