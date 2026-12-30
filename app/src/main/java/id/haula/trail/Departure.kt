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
internal fun VisitEditor(type:String,visits:List<SiteVisit>,change:(List<SiteVisit>)->Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val day=today()
    val conditions=if (type=="Sumber air") siteConditions else siteConditions.drop(2)
    val latest=visits.firstOrNull { it.validOn(day) }
    var date by rememberSaveable { mutableStateOf(day) }
    var status by rememberSaveable(type) { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    SwitchRow("Riwayat pengecekan",open,latest?.let { "${it.status} • ${dateText(it.date)}" }
        ?: "Catat kondisi yang kamu lihat di lokasi.") { open=it }
    if (!open) return
    DateField("Tanggal pengecekan",date) {date=it}
    Pick("Hasil pengamatan",status.ifBlank { "Pilih kondisi" },conditions) {status=conditions[it]}
    Field("Keterangan pengamatan",note) {note=it.take(180)}
    val added=SiteVisit(date,status,note.trim())
    if (date>day) Sub("Gunakan tanggal hari ini atau sebelumnya.",color=warn)
    Action("Tambahkan ke catatan",I.Add,alt=true,enabled=added.validOn(day) && status in conditions && added !in visits) {
        change((listOf(added)+visits).sortedByDescending { it.date })
        note=""; status=""
    }
    Sub("Tekan Simpan titik untuk menyimpan perubahan. Kondisi terdahulu bisa berubah.")
    var more by rememberSaveable { mutableIntStateOf(4) }
    visits.take(more).forEachIndexed { i,visit->
        Item(visit.status,visit.date+" "+visit.note,I.DeleteOutline,"Hapus") {
            change(visits.filterIndexed { j,_->j!=i })
        }
    }
    if (visits.size>more) Link("Riwayat lebih lama") {more+=8}
}

@Composable
internal fun Departure(plan:Plan?,trail:Trail?,kit:Packing?,turn:Long?=null) {
    val v=hub
    val data=lib
    val ctx=LocalContext.current
    var open by rememberSaveable { mutableStateOf(v.dest.tool in listOf("S01","E07")) }
    Panel {
        SwitchRow("Pemeriksaan akhir",open,"GPS, daya, perlengkapan, jalur dan kontak.") {open=it}
        if (!open) return@Panel
        var testing by remember { mutableStateOf(false) }
        val gps=watchPosition(testing && data.current==null)
        val checked=(plan?.localRule ?: plan?.let { data.profile.localRules[it.placeKey()] })?.checked.orEmpty()
        val tasks=(preChecks+plan?.reminders.orEmpty()).distinct()
        val battery=ctx.battery()
        val readyGps=ctx.precise() && ctx.gpsOn()
        val start=remember(trail) { trail?.points?.firstOrNull() }
        val here=gps.current?.let { Geo(it.latitude,it.longitude) }
        Cap("Perangkat")
        Sub(if (!readyGps) "Periksa izin lokasi presisi dan GPS." else when {
            here!=null -> "Posisi baru ±${meters(gps.current.accuracy.toDouble())}"+
                (start?.let { " • ${trailDistance(distance(here,it))} dari awal GPX, garis lurus" } ?: "")
            testing -> gps.message
            else -> "GPS aktif • posisi belum diuji"
        },color=if (here==null) warn else accent)
        if (data.current==null && readyGps) SwitchRow("Coba tangkap posisi",testing) {testing=it}
        Sub(if (battery in 0..100) "Baterai $battery% • batas pengingat ${data.profile.lowBattery}%" else "Baterai belum terbaca",
            color=if (battery<=data.profile.lowBattery) warn else muted)
        Cap("Rencana perjalanan")
        Sub(trail?.let { "${it.name} • ${it.points.size} titik" } ?: "Tanpa jalur panduan")
        if (turn!=null) Sub(if (turn>now()) "Batas putar balik • "+dateText(turn,"HH:mm, d MMM") else "Batas putar balik belum disetel atau sudah lewat")
        if (plan!=null && kit!=null) {
            val remaining=kit.rows.size-kit.packed
            TripReviewPanel(plan,kit,trail)
            Item("Isi tas",if (kit.rows.isEmpty()) "Belum ada barang" else if (remaining==0) "Semua sudah dicentang" else "$remaining belum dikemas",I.Backpack) {v.push(Screen.PACK,plan.id)}
            Sub("Persiapan • ${tasks.count {it in plan.prep}}/${tasks.size} selesai")
            Sub("Ketentuan pengelola • "+checked.ifBlank { "belum ada tanggal pengecekan" })
            Sub("Jalur keluar • "+(data.trail(plan.escapeTrail)?.name ?: "belum dipilih"))
            Sub(when {
                plan.contactAt<=0L -> "Jadwal memberi kabar belum diatur"
                plan.contactDone -> "Sudah ditandai memberi kabar"
                else -> "Waktu memberi kabar • "+dateText(plan.contactAt,"d MMM HH:mm")
            })
        } else Sub("Tanpa rencana, periksa sendiri bekal dan jadwal memberi kabar.")
        Sub("Tetap periksa izin, cuaca dan kondisi terbaru kepada pengelola.")
    }
}

@Composable
private fun TripReviewPanel(plan:Plan,kit:Packing,trail:Trail?) {
    val library=lib
    val v=hub
    val day=today()
    val notes by produceState<List<TripReviewItem>?>(null,library,plan,kit,trail,day) {
        value=null
        value=withContext(Dispatchers.Default){ library.tripReview(plan,kit,trail,day){ensureActive()} }
    }
    val issues=notes
    var all by rememberSaveable(plan.id) {mutableStateOf(false)}
    Line()
    Cap("Tinjau persiapan")
    if(issues==null)LinearProgressIndicator(Modifier.fillMaxWidth())
    else if(issues.isEmpty()) Sub("Tidak ada benturan tambahan pada data yang diisi. Periksa kembali isi tas dan kondisi jalur.")
    else {
        Sub("${issues.size} catatan dari jalur, bekal dan inventaris. Ketuk untuk meninjau.",color=warn)
        for(x in if(all)issues else issues.take(3)){
            Item(x.title,x.details,when(x.screen){
                Screen.MAP->I.Place
                Screen.FOOD->I.Restaurant
                Screen.GEAR_ITEM->I.Inventory2
                else->I.Backpack
            }){
                when(x.screen) {
                    Screen.PLAN -> if(v.dest.page!=Screen.PLAN)v.push(Screen.PLAN,plan.id) else v.message="Buka pilihan Jalur keluar di detail rencana."
                    Screen.FOOD -> v.stack.add(Destination(Screen.FOOD,x.id,tool="H52"))
                    Screen.ROUTES -> v.push(Screen.ROUTES)
                    else -> v.push(x.screen,x.id,x.key,x.spot)
                }
            }
        }
        if(issues.size>3) Link(if (all)"Ringkas" else "Lihat semua (${issues.size})"){all=!all}
    }
    Line()
}

@Composable
internal fun ExitPicker(plan:Plan,save:(Plan)->Unit) {
    val data=lib
    val v=hub
    val choices=data.trails.filter {it.id!=plan.trail && it.points.size>=2}
    val selected=data.trail(plan.escapeTrail)
    if (choices.isEmpty() && selected==null) return
    Pick("Jalur keluar cadangan", selected?.name ?: "Belum dipilih", listOf("Lepas jalur cadangan")+choices.map { it.name }) {
        save(plan.copy(escapeTrail=choices.getOrNull(it-1)?.id.orEmpty()))
    }
    if (selected!=null) {
        val main=data.trail(plan.trail)
        val start=selected.points.firstOrNull()
        val join by produceState<Double?>(null,main,start) {
            value=withContext(Dispatchers.Default) {
                if (start==null || main==null) null else Course(main.points).locate(start)?.offset
            }
        }
        Item("Tinjau jalur keluar",join?.let { "Awal GPX berjarak ${trailDistance(it)} dari jalur utama secara lurus" }
            ?: selected.name,I.Route) { v.push(Screen.MAP,selected.id,main?.id.orEmpty()) }
        Sub("Periksa arah, titik temu dan akses sendiri. Haula tidak menyambungkan dua jalur.")
    }
}

@Composable
internal fun ExitControl(h:Hike) {
    val data=lib
    val v=hub
    val ctx=LocalContext.current
    val other=h.switchTrail(!h.usingExit,data)
    if (h.usingExit) Sub("Mengikuti jalur keluar • "+(data.trail(h.navigationId)?.name ?: "GPX"))
    if (other==null || h.paused) return
    val t=data.trail(other.navigationId) ?: return
    val title=if (other.usingExit) "Ikuti jalur keluar" else "Ikuti jalur utama"
    Item(title,t.name,I.Route) {
        v.ask("$title?","${t.name} • Ganti panduan dan hentikan petunjuk ke penanda atau jejak pulang. Rekaman tetap berjalan. Periksa akses dan arah di peta.","Ganti") {
            ctx.trackAction(if (other.usingExit) "EXIT" else "MAIN")
            v.root(Screen.TRACK)
        }
    }
}
