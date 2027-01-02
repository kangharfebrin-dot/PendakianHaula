package id.haula.trail

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

@Composable
internal fun ReceiverPanel(test: ReceiverCheck, signal: PositionSearch) {
    val v=hub
    var now by remember(test) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(test) { while(true) { now=SystemClock.elapsedRealtime(); delay(1000) } }
    val time = now
    val avg = remember(time,test) { test.average(time) }
    var ref by remember { mutableStateOf<Geo?>(null) }
    var edit by remember { mutableStateOf(false) }
    if (!signal.enabled || test.started<0) return
    Line()
    Cap("Penerimaan GPS • " + clock((time-test.started).coerceAtLeast(0L)))
    Metrics("Android" to test.total.toString(),"Valid" to test.good.toString(),
        "Posisi pertama" to (if (test.first<0) "—" else num(test.first/1000.0,1)+" dtk"))
    Sub("Lama atau berulang ${test.late} • akurasi >48 m ${test.weak} • tak valid ${test.invalid}. Uji ini tidak merekam perjalanan.")
    SignalHistory(signal,time)
    Link("Simpan ringkasan tanpa koordinat") {
        val text = test.report(SystemClock.elapsedRealtime(),signal.sky?.total,signal.sky?.used,signal.firstFixMs)
        v.export("Uji-GPS.txt") { it.write(text.toByteArray()) }
    }
    FieldCalibration(test,time,ref) { edit=true }
    Cap("Titik rata-rata")
    if (avg==null) Sub("Diam di satu tempat. Perlu minimal 5 bacaan stabil dengan akurasi ≤25 m selama 4 detik atau lebih.")
    else {
        Txt(coords(avg.at),15,ink,bold)
        Sub("${avg.count} bacaan • terbaru ${avg.ageSeconds} dtk lalu • sebaran terjauh ${num(avg.spread,1)} m. Sebaran kecil tidak menjamin posisi benar.")
        ref?.let { Sub("Selisih dari acuan • "+trailDistance(distance(it,avg.at))) }
        Action("Tandai rata-rata GPS",I.AddLocationAlt,alt=true) {
            val current=test.average(SystemClock.elapsedRealtime())
            if (current == null) v.message="Tunggu bacaan baru."
            else v.push(Screen.PIN,extra="Rata-rata GPS",at=current.at)
        }
    }
    if (ref!=null && test.field==null) Link("Lepas acuan") { ref=null }
    if (edit) AskText("Koordinat acuan",ref?.let(::coords).orEmpty(),{edit=false}) {
        ref=parseCoordinates(it)
        if (ref==null) v.message="Koordinat atau Plus Code tidak valid."
    }
}

private fun FieldReading.summary(): String {
    val first = firstMs?.let { num(it/1000.0,1)+" dtk" } ?: "—"
    return "Posisi valid $secondsWithFix/60 dtk • ada bacaan $receivedSeconds/60 dtk\n" +
        "Posisi pertama $first • jeda terlama $longestGap dtk\n" +
        "Akurasi median ${meters(medianAccuracy)} • sebaran P90 ${meters(scatter90)}" +
        (errorMedian?.let { "\nSelisih median dari acuan ${meters(it)}" } ?: "")
}

@Composable
internal fun FieldCalibration(test: ReceiverCheck, time: Long, ref: Geo?, edit: () -> Unit) {
    val profile = lib.profile
    val db = repo
    var condition by remember(test) { mutableIntStateOf(1) }
    var trial by remember(test) { mutableStateOf<CanopyCheck?>(null) }
    val current = trial
    LaunchedEffect(time,current) {
        if (current != null) {
            if (test.field !== current) { trial=null; return@LaunchedEffect }
            val reading = current.result(time,now()) ?: return@LaunchedEffect
            test.field = null
            trial = null
            db.editProfile { it.copy(fieldChecks = it.fieldChecks + (current.condition to reading)) }
        }
    }
    Line()
    Section("Kalibrasi saat diam")
    if (current == null) {
        Choices(testSurroundings,condition) { condition=it }
        Sub("Diam selama satu menit. Hanya ringkasan terbaru tiap kondisi yang disimpan. Koordinat acuan opsional dan hanya dipakai selama uji.")
        Link(if (ref == null) "Bandingkan dengan koordinat acuan" else "Ubah acuan • "+coords(ref),click=edit)
        Action("Mulai uji 60 detik",I.GpsFixed,alt=true) {
            val check = CanopyCheck(condition,SystemClock.elapsedRealtime(),ref)
            test.field = check
            trial = check
        }
    } else {
        Txt(testSurroundings[current.condition]+" • "+clock((current.end-time).coerceIn(0,60_000)),14,accent,bold)
        Gauge((time-current.start).coerceIn(0,60_000),60_000)
        Link("Batalkan uji") { test.field=null; trial=null }
    }
    CalibrationHistory(profile)
}

@Composable
internal fun CalibrationHistory(profile: Profile) {
    val db = repo
    val v = hub
    val entries = testSurroundings.indices.mapNotNull { i -> profile.fieldChecks[i]?.let { i to it } }
    if (entries.isEmpty() && profile.cameraFloor == 0) return
    val baseline=profile.fieldChecks[0]
    for ((i,result) in entries) {
        if (i!=0 && baseline!=null) {
            val delta=result.secondsWithFix-baseline.secondsWithFix
            val diff=if (result.medianAccuracy!=null && baseline.medianAccuracy!=null)
                " • galat yang dilaporkan "+num(result.medianAccuracy-baseline.medianAccuracy,1)+" m" else ""
            Sub(testSurroundings[i]+" dibanding tempat terbuka • "+(if(delta>0) "+" else "")+delta+" dtk posisi valid"+diff)
        }
        Txt(testSurroundings[i]+" • "+dateText(result.date,"dd MMM HH:mm"),14,ink,bold)
        Sub(result.summary())
        val floor = result.cameraFloor
        if (floor != null && floor in 2..10) {
            if (floor != profile.cameraFloor) Link("Pakai peredam kamera $floor m") {
                db.editProfile { it.copy(cameraFloor=floor) }
            }
        } else Sub("Belum cukup bacaan stabil untuk menyarankan peredam kamera.")
    }
    Sub("P90 mencakup 90% posisi di sekitar pusat bacaan. Hanya acuan independen yang dapat menunjukkan selisih posisi. Peredam memengaruhi kamera saat akurasi GPS 10–48 m. Rekaman tetap sama.")
    if (profile.cameraFloor != 0) Link("Pulihkan kamera otomatis • kini ${profile.cameraFloor} m") {
        db.editProfile { it.copy(cameraFloor=0) }
    }
    if (entries.isNotEmpty()) {
        Link("Ekspor perbandingan tanpa koordinat") {
            val report = entries.joinToString("\n\n") { (i,result) -> testSurroundings[i]+"\n"+result.summary() }
            v.export("Haula-uji-lingkungan.txt") { it.write(report.toByteArray()) }
        }
        Link("Hapus ringkasan uji") {
            v.ask("Hapus hasil kalibrasi?","Kamera kembali otomatis. Rekaman perjalanan tetap tersimpan.") {
                db.editProfile { it.copy(fieldChecks=emptyMap(),cameraFloor=0) }
            }
        }
    }
}
