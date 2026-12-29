package id.haula.trail

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import java.time.*
import kotlin.math.*

internal fun Library.mileage(shoe:String) = if (shoe.isBlank()) 0.0 else
    hikes.filter { it.done && it.shoeId==shoe }.sumOf { it.length }

@Composable
internal fun ShoePicker(h:Hike) {
    val db=repo
    val data=lib
    val options=remember(h.packed,data.gear) {
        (h.packed.filter { it.kind=="Sepatu" }.map { it.id to it.name } +
            data.gear.filter { it.kind=="Sepatu" }.map { it.id to it.name }).distinctBy { it.first }
    }
    if (options.isEmpty() && h.shoeId=="") return
    Panel {
        Cap("Pemakaian sepatu")
        Pick("Sepatu dipakai",h.shoeName.ifBlank { "Belum dipilih" },
            listOf("Tidak dicatat")+options.map { it.second }) { i ->
            val s=options.getOrNull(i-1)
            db.updateHike(h.id) { it.copy(shoeId=s?.first.orEmpty(),shoeName=s?.second.orEmpty()) }
        }
        Sub("Pilih satu pasang yang benar-benar dipakai. Mengganti pilihan memindahkan jarak rekaman ini.")
        if (h.shoeId!="") ShoeTotal(h.shoeId,h.shoeName)
    }
}

@Composable
private fun ShoeTotal(id:String,name:String) {
    val data=lib
    val db=repo
    val total=data.mileage(id)
    val target=data.profile.shoeChecks[id] ?: 0
    var edit by rememberSaveable(id) { mutableStateOf(false) }
    Item(name,"Total dari rekaman terkonfirmasi",I.Hiking,km(total))
    if (target>0) {
        Gauge(total,target*1000.0)
        if (total>=target*1000.0) Note("Jadwal periksa $target km tercapai. Periksa kondisi dan tetapkan target berikutnya.",true)
    }
    Link(if (target>0) "Ubah target • $target km" else "Pengingat periksa sepatu") { edit=true }
    if (edit) AskText("Target total km • 0 untuk mati",target.toString(),{edit=false}, validate = {
        if ((it.toIntOrNull() ?: -1) in 0..100000) null else "Masukkan bilangan bulat dari 0 hingga 100.000 km."
    }) { value ->
        val n=value.toInt()
        db.editProfile { it.copy(shoeChecks=if (n==0) it.shoeChecks-id else it.shoeChecks+(id to n)) }
    }
}

internal fun periodStart(today:LocalDate,period:Int):LocalDate=when(period) {
    0 -> today.minusDays(today.dayOfWeek.value-1L)
    1 -> today.withDayOfMonth(1)
    else -> today.withDayOfYear(1)
}
internal fun periodShift(day:LocalDate,period:Int,delta:Long):LocalDate=when(period) {
    0 -> day.plusWeeks(delta)
    1 -> day.plusMonths(delta)
    else -> day.plusYears(delta)
}
internal fun periodHikes(hikes:List<Hike>,start:LocalDate,period:Int,zone:ZoneId):List<Hike> {
    val from=start.atStartOfDay(zone).toInstant().toEpochMilli()
    val until=periodShift(start,period,1).atStartOfDay(zone).toInstant().toEpochMilli()
    return hikes.filter { it.done && it.started in from until until }
}

@Composable
internal fun PeriodSummary(hikes:List<Hike>) {
    var period by rememberSaveable { mutableIntStateOf(1) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    val zone=ZoneId.systemDefault()
    val start=periodShift(periodStart(LocalDate.now(zone),period),period,step.toLong())
    val current=remember(hikes,start,period,zone) { periodHikes(hikes,start,period,zone) }
    val past=remember(hikes,start,period,zone) { periodHikes(hikes,periodShift(start,period,-1),period,zone) }
    val meters=current.sumOf { it.length }
    val last=past.sumOf { it.length }
    Panel {
        Cap("Ringkasan berkala")
        Choices(listOf("Minggu","Bulan","Tahun"),period) { period=it;step=0 }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight) {
            Glyph(I.ChevronLeft,"Periode sebelumnya") { step=max(-1000,step-1) }
            Txt(dateText(start.toString())+" – "+dateText(periodShift(start,period,1).minusDays(1).toString()),
                12,ink,bold,Modifier.weight(1f))
            Glyph(I.ChevronRight,"Periode berikutnya") { step=min(0,step+1) }
        }
        Metrics("Selesai" to current.size.toString(),"Jarak" to km(meters),"Naik" to meters(current.sumOf { it.up }))
        Gauge(meters,max(meters,last))
        Gauge(last,max(meters,last),muted)
        Sub("Waktu aktif "+clock(current.sumOf { it.activeTime })+" • periode sebelumnya "+km(last)+". Dihitung menurut tanggal mulai di zona HP.")
    }
    val shoes=hikes.filter { it.shoeId!="" }.distinctBy { it.shoeId }
    if (shoes.isNotEmpty()) Panel {
        Cap("Jarak per pasang")
        shoes.forEach { ShoeTotal(it.shoeId,it.shoeName) }
    }
}

// The plan identifier is the only link. A name or a date is never sufficient.
internal fun Library.linkFreeRecording(planId:String,hikeId:String): Library {
    if (plans.none { it.id==planId && !it.closed && !it.template }) return this
    val h = hikes.find { it.id==hikeId && it.done && it.plan.isBlank() } ?: return this
    return copy(hikes=hikes.map { if (it.id==h.id) h.copy(plan=planId) else it })
}

@Composable
internal fun OverduePlans(expired:List<Plan>) {
    if (expired.isEmpty()) return
    val v=hub
    val db=repo
    val data=lib
    val free=remember(data.hikes) { data.history.filter { it.plan.isBlank() } }
    var open by rememberSaveable { mutableStateOf(false) }
    Panel {
        SwitchRow("Rencana lewat tanggal • ${expired.size}",open,"Tinjau rekaman, ubah tanggal atau arsipkan.") { open=it }
        if (open) expired.forEach { plan ->
            val matches=data.history.filter { it.plan==plan.id }
            Item(plan.name,dateText(plan.date)+" • ${matches.size} rekaman",I.EventNote) { v.push(Screen.PLAN,plan.id) }
            if (free.isNotEmpty()) key(plan.id) {
                Pick("Tautkan rekaman bebas","Pilih rekaman yang selesai",
                    free.map { it.name+" • "+dateText(it.started,"d MMM yyyy HH:mm")+" • "+km(it.length) }) { i ->
                    val h=free[i]
                    v.ask("Tautkan rekaman?",h.name+" akan ditautkan ke "+plan.name+
                        ". Tanggal, stok, checklist dan jejak tetap utuh.","Tautkan") {
                        db.change { it.linkFreeRecording(plan.id,h.id) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Link("Jadwal ulang") { v.push(Screen.EDIT_PLAN,plan.id) }
                if (matches.isNotEmpty()) Link("Laporan") { v.push(Screen.REPORT,matches.first().id) }
                Link("Arsipkan") {
                    v.ask("Arsipkan rencana?",plan.name+" dapat dibuka lagi dari Selesai.","Arsipkan") {
                        db.data.plan(plan.id)?.let { db.save(it.copy(closed=true)) }
                    }
                }
            }
        }
    }
}
