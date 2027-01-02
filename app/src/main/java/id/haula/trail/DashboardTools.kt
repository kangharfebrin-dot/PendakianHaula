package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.*
import java.time.*
import kotlin.math.*

internal val dashboardLabels = listOf("Jarak","Durasi","Elevasi","Naik","Turun","Bergerak","Akurasi","Laju","Baterai","Sisa jalur")
internal fun dashboardOrder(input: List<Int>) =
    (input.filter { it in dashboardLabels.indices } + listOf(0,1,2)).distinct().take(3)

internal fun Profile.layoutFor(mode: Int): DashboardLayout {
    val local = dashboards[mode]
    return DashboardLayout(dashboardOrder(local?.order ?: dashboard),local?.format?.takeIf { it in 0..2 } ?: 0)
}

@Composable
internal fun DashboardValues(values: List<Pair<String,String>>, format: Int, horizontal: Boolean=false) {
    if (format == 0) { Metrics(*values.toTypedArray()); return }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = !horizontal && format==2 && maxWidth<520.dp
        val large = maxWidth >= 346.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.12f
        @Composable fun value(i: Int, prominent: Boolean) {
            val (key,number) = values[i]
            Column(verticalArrangement=Arrangement.spacedBy(1.dp)) {
                val size = if (prominent && horizontal) 19 else if (prominent) 29 else if (large) 22 else if (horizontal) 16 else 18
                Txt(number,if (number.length>8) size-4 else size,
                    metricTone(key)?.text(card.luminance()<.4f) ?: ink,bold,spacing = -.4f)
                Txt(key,11,muted,bold)
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
            if (stacked) {
                Box(Modifier.weight(1.3f)) { value(0,true) }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    for (i in 1..2) {
                        Sub(values[i].first)
                        Txt(values[i].second,16,ink,bold)
                    }
                }
            } else for (i in 0..2) Box(Modifier.weight(if (horizontal && i==0) 1.32f else 1f)) { value(i,format==2 && i==0) }
        }
    }
}

@Composable
internal fun DashboardPicker(mode: Int) {
    val db=repo
    val chosen=lib.profile.layoutFor(mode)
    var edit by rememberSaveable { mutableStateOf(false) }
    Link("Atur tiga angka utama") { edit=true }
    if (edit) {
        var order by remember { mutableStateOf(chosen.order) }
        var format by remember { mutableIntStateOf(chosen.format) }
        AlertDialog(onDismissRequest={edit=false},containerColor=card,
            title={ Title("Dasbor rekaman") },
            text={ Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=gap) {
                Sub("Khusus mode "+trackingModes[mode]+". Angka pertama menjadi sorotan dalam tampilan fokus.")
                Choices(listOf("Ringkas","Besar","Fokus"),format) { format=it }
                val example=listOf("4,8 km","01:12:35","1.750 m","680 m","84 m","00:56:02","8 m","3,6 km/j","78%","2,4 km")
                DashboardValues(order.map { dashboardLabels[it] to example[it] },format)
                MetricOrder(order) { order=it }
                for (i in 0..2) Pick("Angka ${i+1}",dashboardLabels[order[i]],dashboardLabels) { label ->
                    val copy=order.toMutableList()
                    val old=copy.indexOf(label)
                    if (old>=0) copy[old]=order[i]
                    copy[i]=label
                    order=copy
                }
                Link("Kembali ke bawaan") { order=listOf(0,1,2); format=0 }
            } },
            confirmButton={ Link("Simpan") { db.editProfile { it.copy(dashboards=it.dashboards+(mode to DashboardLayout(order,format))) };edit=false } },
            dismissButton={ Link("Batal") { edit=false } })
    }
}

@Composable
internal fun TargetAlert(h: Hike,pin: Pin) {
    val db=repo
    val radii = listOf(0,50,100,200,500)
    val key = "target:"+pin.id
    Cap("Pengingat • "+pin.name.take(28))
    Choices(listOf("Mati","50 m","100 m","200 m","500 m"),radii.indexOf(h.pinRadius).coerceAtLeast(0)) { choice ->
        db.updateHike(h.id) { it.copy(pinRadius=radii[choice],alerts=it.alerts-key,pinExited=false,repeatPin=it.repeatPin && choice>0) }
    }
    if (h.pinRadius>0) {
        SwitchRow("Ingatkan saat kembali",h.repeatPin,
            "Dua posisi di luar ${exitRadius(h.pinRadius)} m lalu dua posisi di dalam. Jeda minimal 5 menit.") { on ->
            db.updateHike(h.id) { it.copy(repeatPin=on,pinExited=false) }
        }
        Sub(when {
            key !in h.alerts -> "Menunggu dua posisi akurat. Radius memakai jarak lurus ke titik."
            !h.repeatPin -> "Sudah diingatkan. Pilih radius lagi untuk mengaktifkan ulang."
            h.pinExited -> "Sudah keluar. Aktif kembali setelah jeda."
            else -> "Sudah diingatkan. Menunggu keluar dari area."
        })
    }
}

/** An estimate for walking back over one recorded segment, without joining gaps. */
internal data class ReturnWindow(val minutes: Long, val turn: Long, val sunset: Long, val measured: Boolean,
    val deadline: Long, val breaks: Long)
internal fun returnWindow(h:Hike, start: Geo, now: Long, zone: ZoneId, reserve: Int, arriveMinute: Int? = null): ReturnWindow? {
    if (!start.valid() || h.length !in 20.0..500000.0 || reserve !in 0..240 || !h.down.isFinite()) return null
    val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val light = daylight(start,date,zone) ?: return null
    val sunset = date.atTime(LocalTime.parse(light.second)).atZone(zone).toInstant().toEpochMilli()
    val measured = h.moving>=120000 && h.length>=100.0
    val speed = if (measured) (h.length*3600/h.moving).coerceIn(.5,4.0) else 3.0
    val pace = WalkPace(speed)
    val moving = pace.moving(h.length,h.down.coerceAtLeast(0.0))
    val breaks = pace.pauses(moving)
    val duration = moving + breaks
    if (arriveMinute != null && arriveMinute !in 0..1439) return null
    val deadline = if (arriveMinute==null) sunset else minOf(sunset,
        date.atStartOfDay().plusMinutes(arriveMinute.toLong()).atZone(zone).toInstant().toEpochMilli())
    return ReturnWindow(duration,deadline-(duration+reserve)*60000L,sunset,measured,deadline,breaks)
}

@Composable
internal fun BackByDaylight(h:Hike, points:List<Geo>, live:Boolean) {
    val v=hub
    val db=repo
    val ctx=LocalContext.current
    var reserve by rememberSaveable { mutableIntStateOf(1) }
    var open by rememberSaveable { mutableStateOf(false) }
    SwitchRow("Simulasi waktu kembali",open,"Durasi lewat jejak yang sama hingga titik awal.") { open=it }
    if (!open) return
    var target by rememberSaveable(h.id) { mutableIntStateOf(-1) }
    val title=if (target<0) "Sebelum terbenam" else LocalTime.of(target/60,target%60).toString()
    Item("Target tiba hari ini",title,I.Schedule) {
        val start=target.takeIf { it>=0 } ?: 16*60
        android.app.TimePickerDialog(ctx,{ _,hour,minute -> target=hour*60+minute },start/60,start%60,true).show()
    }
    if (target>=0) Link("Ikuti matahari terbenam") { target=-1 }
    val hasBreak=remember(points) { points.indices.any { it>0 && points[it].start } }
    val margin=listOf(30,60,90,120)[reserve]
    Choices(listOf("30 mnt","60 mnt","90 mnt","120 mnt"),reserve) { reserve=it }
    if (!live || points.size<2 || hasBreak || h.returnCount>0) {
        Sub("Perlu posisi baru dan satu segmen keluar yang utuh. Simulasi berhenti saat jejak balik aktif.")
        return
    }
    val window=returnWindow(h,points.first(),now(),ZoneId.systemDefault(),margin,target.takeIf { it>=0 })
    if (window==null) { Sub("Belum cukup jarak atau data cahaya."); return }
    Metrics("Kembali" to durationText(window.minutes),"Mulai balik" to dateText(window.turn,"HH:mm"),"Terbenam" to dateText(window.sunset,"HH:mm"))
    Sub(km(h.length)+" • termasuk rehat "+window.breaks+" mnt. Batas tiba "+dateText(window.deadline,"HH:mm")+
        " mengikuti waktu paling awal antara target dan terbenam.")
    Sub((if (window.measured) "Laju rekaman dibatasi 0,5–4 km/j." else "Asumsi 3 km/j.")+
        " Tambahan 10 mnt per 100 m naik dan 10 mnt per jam. Cadangan $margin mnt. Estimasi jam HP, tanpa cuaca dan penghalang cahaya.")
    if (window.turn<=now()) Note("Waktu putar balik perkiraan sudah lewat.",true)
    else Link("Jadikan pengingat tetap") {
        v.ask("Tetapkan jam balik?", "Pukul "+dateText(window.turn,"HH:mm")+" menggantikan pengingat lama. Jam tidak bergeser otomatis.","Tetapkan") {
            if (window.turn<=now()) v.message="Waktu perkiraan sudah lewat."
            else db.updateHike(h.id) {
                val next=it.copy(turnAt=window.turn,alerts=it.alerts-"turn")
                ctx.syncTurnAlarm(next)
                next
            }
        }
    }
}

@Composable
internal fun RecoveryPreview(h:Hike) {
    val v=hub
    val db=repo
    val pts by produceState<List<Geo>?>(null,h.id) { value=db.path(h.id) }
    val points=pts ?: return
    SavedCheck(h,points,true)
    if (points.isEmpty()) { Sub("Belum ada titik yang tersimpan."); return }
    val count=remember(points) { 1+points.indices.count { it>0 && points[it].start } }
    val stamp=points.last().time
    Sub("${points.size} titik tersimpan • $count segmen • " + if (h.paused) "dijeda" else "layanan berhenti")
    if (stamp>0) Sub("GPS terakhir • "+dateText(stamp,"d MMM, HH:mm")+" • "+clock(now()-stamp)+" lalu")
    Item("Lihat posisi terakhir",coords(points.last()),I.Map) { v.push(Screen.MAP,at=points.last(),extra="Posisi tersimpan") }
    if (points.size>=2) Action("Salin jejak sebelum lanjut",I.FileDownload,alt=true) {
        v.export("Jejak-tersimpan.gpx") { Gpx.write(Trail(h.name,points),it) }
    }
}
