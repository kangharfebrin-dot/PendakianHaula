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
    Link("Simpan ringkasan tanpa koordinat") {
        val text = test.report(SystemClock.elapsedRealtime(),signal.sky?.total,signal.sky?.used,signal.firstFixMs)
        v.export("Uji-GPS.txt") { it.write(text.toByteArray()) }
    }
    Cap("Titik rata-rata")
    if (avg==null) Sub("Diam di satu tempat. Perlu minimal 5 bacaan stabil dengan akurasi ≤25 m selama 4 detik atau lebih.")
    else {
        Txt(coords(avg.at),15,ink,bold)
        Sub("${avg.count} bacaan • sebaran terjauh ${num(avg.spread,1)} m. Sebaran kecil tidak menjamin posisi benar.")
        ref?.let { Sub("Selisih dari acuan • "+trailDistance(distance(it,avg.at))) }
        Link("Bandingkan dengan koordinat acuan") { edit=true }
        Action("Tandai rata-rata GPS",I.AddLocationAlt,alt=true) {
            val current=test.average(SystemClock.elapsedRealtime())
            if (current == null) v.message="Tunggu bacaan baru."
            else v.push(Screen.PIN,extra="Rata-rata GPS",at=current.at)
        }
    }
    if (edit) AskText("Koordinat acuan",ref?.let(::coords).orEmpty(),{edit=false}) {
        ref=parseCoordinates(it)
        if (ref==null) v.message="Koordinat atau Plus Code tidak valid."
    }
}
