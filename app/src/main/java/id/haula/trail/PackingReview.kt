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
internal fun GearNotes(h:Hike,change:(Hike)->Unit) {
    val initial=hub.dest.tool=="H56"
    var open by rememberSaveable {mutableStateOf(initial)}
    var missing by rememberSaveable {mutableStateOf("")}
    Panel {
        SwitchRow("Evaluasi isi tas",open,"${h.forgotten.size} terlupa • ${h.feedback.size} catatan alat") {open=it}
        if (!open) return@Panel
        Field("Barang yang tertinggal",missing) {missing=it.take(80)}
        Action("Catat yang terlupa",I.Add,alt=true,enabled=missing.isNotBlank() && h.forgotten.none {it.equals(missing.trim(),true)}) {
            change(h.copy(forgotten=h.forgotten+missing.trim()))
            missing=""
        }
        h.forgotten.forEach {item->
            Item(item,"Terlupa",I.Close,"Hapus") {change(h.copy(forgotten=h.forgotten-item))}
        }
        Sub("Perubahan disimpan bersama jurnal. Status inventaris tetap sampai kamu mengubahnya sendiri.")
        h.packed.forEach {g->
            Pick(g.name,h.feedback[g.id] ?: evaluations.first(),evaluations) {
                change(h.copy(feedback=if (it==0) h.feedback-g.id else h.feedback+(g.id to evaluations[it])))
            }
        }
    }
}

@Composable
internal fun KitReview(plan:Plan,kit:Packing) {
    val data=lib
    val v=hub
    val db=repo
    var open by rememberSaveable {mutableStateOf(v.dest.tool in listOf("H45","H49"))}
    val tips=remember(data.hikes) {gearLessons(data.history)}
    val other=data.plans.any { it.id!=plan.id && !it.template && !it.closed }
    if (!other && tips.isEmpty() && data.history.isEmpty()) return
    Panel {
        SwitchRow("Tinjau kebutuhan",open,"Catatan perjalanan sebelumnya dan stok antarperjalanan.") {open=it}
        if (!open) return@Panel
        val conflicts by produceState<List<Conflict>?>(null,data,kit) {
            value=withContext(Dispatchers.Default) {data.reservations(plan,kit)}
        }
        Cap("Stok yang direncanakan")
        val entries=conflicts
        if (entries==null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (entries.isEmpty()) Sub("Tidak ada benturan pada pilihan tersimpan di rencana lain.")
        else for (c in entries) {
            Item(c.gear.name,"Total ${num(c.need)} ${c.gear.unit} • tersedia ${num(c.available)} • "+c.plans.distinct().joinToString(),I.Inventory2) {
                v.push(Screen.GEAR_ITEM,c.gear.id)
            }
        }
        Sub("Alat dihitung saat tanggal bertumpuk. Barang habis pakai termasuk rencana sebelumnya yang masih aktif.")
        Cap("Pelajaran dari jurnal")
        if (tips.isEmpty()) Sub("Isi evaluasi barang di jurnal setelah mendaki.")
        for (tip in tips.take(12)) {
            val row=kit.rows.find {it.key.equals(tip.name,true)}
            val reminder="Periksa ${tip.name} • ${tip.note.lowercase()} sebelumnya"
            Item(tip.name,"${tip.note} • ${tip.times} kali",I.FactCheck,when {
                row!=null -> if (row.packed) "Dikemas" else "Cek"
                reminder in plan.reminders -> "Diingatkan"
                else -> "Ingatkan"
            }) {
                if (row!=null) v.push(Screen.KIT,plan.id,row.key)
                else if (reminder !in plan.reminders) db.save(plan.copy(reminders=plan.reminders+reminder))
            }
        }
        Sub("Tinjau kembali kebutuhan aktual. Barang keselamatan tetap masuk daftar meski jarang dipakai.")
    }
}

@Composable
internal fun ReplacementPanel(plan:Plan,kit:Packing,stats:Stats?) {
    val db=repo
    val data=lib
    val v=hub
    var open by rememberSaveable {mutableStateOf(v.dest.tool=="H47")}
    Panel {
        SwitchRow("Bandingkan pilihan alat",open,"Coba pengganti dari inventaris sebelum berkemas.") {open=it}
        if (!open) return@Panel
        val categories=kit.rows.filter {row->!row.external && !row.choice.packed && row.item!=null && data.gear.count {it.kind==row.key}>1 }
        if (categories.isEmpty()) { Sub("Perlu beberapa pilihan sejenis yang belum dikemas."); return@Panel }
        var choice by rememberSaveable {mutableStateOf("")}
        val row=categories.find {it.key==choice} ?: categories.first()
        Pick("Kategori alat",row.key,categories.map {it.key}) {choice=categories[it].key}
        Sub("Saat ini • ${row.label} • total tas ${mass(kit.weight)} • ${num(kit.volume,1)} L")
        val options by key(plan,row,data.gear) { produceState<List<Replacement>?>(null) {
            value=withContext(Dispatchers.Default) { plan.compareGear(row,kit,data.gear,stats) }
        } }
        val alternatives=options
        if (alternatives==null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (alternatives.isEmpty()) Sub("Belum ada pengganti siap dengan stok, satuan dan berat yang sesuai.")
        else {
            for (alt in alternatives.take(10)) {
                val diff=alt.grams-kit.weight
                Item(alt.item.name,"Total tas ${mass(alt.grams)} • ${num(alt.volume,1)} L • "+
                    (if (row.choice.worn) "dikenakan" else if (diff==0.0) "berat sama" else mass(abs(diff))+
                        (if (diff<0) " lebih ringan" else " lebih berat")),gearIcon(row.key),"Pilih") {
                    v.ask("Ganti ${row.label}?","${alt.item.name} • periksa fungsi, ukuran dan catatan kondisi.","Pilih") {
                        if (db.data.plan(plan.id)==plan && db.data.gear==data.gear) db.save(alt.plan)
                    }
                }
            }
            Sub("Berat dan volume yang belum diisi membuat total sementara.")
        }
    }
}

@Composable
internal fun SidePanel(plan:Plan,kit:Packing) {
    val db=repo
    val rows=kit.rows.filter { !it.external && !it.choice.worn && it.item!=null && it.key!="Carrier" }
    val initial=hub.dest.tool=="H50"
    var open by rememberSaveable {mutableStateOf(initial)}
    Panel {
        SwitchRow("Keseimbangan kiri dan kanan",open,"Atur sisi tas per barang. Tengah untuk barang yang tidak dibagi.") {open=it}
        if (!open) return@Panel
        val left=rows.filter {it.choice.side==1}.sumOf {it.grams}
        val right=rows.filter {it.choice.side==2}.sumOf {it.grams}
        Metrics("Kiri" to mass(left),"Selisih" to mass(abs(left-right)),"Kanan" to mass(right))
        if (left+right>0) Gauge(left,left+right,accent,Color(0xffb97121))
        if (kit.unknown) Sub("Sebagian berat belum diketahui.",color=warn)
        val suggestion=plan.balance(kit)
        if (suggestion!=plan) Action("Bagi barang saku luar",I.SwapHoriz,alt=true) {db.save(suggestion)}
        Sub("Pembagian otomatis hanya memindah barang saku luar yang masih di tengah dan belum dikemas.")
        var all by rememberSaveable {mutableStateOf(false)}
        SwitchRow("Tampilkan semua zona",all) {all=it}
        rows.filter {all || it.zone()=="Saku luar" || it.choice.side!=0}.forEach {row->
            Pick(row.label+" • "+mass(row.grams),sideNames.getOrElse(row.choice.side) {sideNames[0]},sideNames) {
                db.save(plan.copy(choices=plan.choices+(row.key to row.choice.copy(side=it))))
            }
        }
    }
}

@Composable
internal fun TeamPanel(plan:Plan,kit:Packing) {
    if (plan.people<=1 && plan.team.isEmpty()) return
    val db=repo
    val v=hub
    var open by rememberSaveable {mutableStateOf(v.dest.tool=="H51")}
    var name by rememberSaveable {mutableStateOf("")}
    var free by rememberSaveable {mutableStateOf("")}
    Panel {
        SwitchRow("Bagi beban regu",open,"${plan.team.size} rekan • hanya barang yang boleh dibagi.") {open=it}
        if (!open) return@Panel
        Sub("Masukkan sisa kemampuan membawa barang regu sesuai kesepakatan, sebelum pembagian ini.")
        Field("Nama panggilan",name) {name=it.take(40)}
        Field("Sisa kapasitas (kg)",free,number=true) {free=it.take(6)}
        val exists=plan.team.any {it.name.equals(name.trim(),true)}
        Action(if (exists) "Ubah kapasitas" else "Tambah rekan",I.Group,alt=true,
            enabled=name.isNotBlank() && free.dec()>0 && (exists || plan.team.size<plan.people-1)) {
            val next=PartnerLoad(name.trim(),free.dec()*1000)
            db.save(plan.copy(team=if (!exists) plan.team+next else plan.team.map { if (it.name.equals(next.name,true)) next else it }))
            name="";free=""
        }
        for (person in plan.team) {
            val assigned=kit.rows.filter {it.choice.owner.equals(person.name,true)}
            val total=assigned.sumOf {it.choice.externalGrams}
            Item(person.name,mass(total)+" / "+mass(person.freeGrams)+" • ${assigned.count {it.choice.confirmed}}/${assigned.size} disetujui",I.Person,"Edit") {
                name=person.name;free=(person.freeGrams/1000).input()
            }
            if (assigned.any {it.choice.externalGrams<=0}) Sub("Lengkapi berat barang regu sebelum menambah beban.",color=warn)
            if (total>person.freeGrams) Sub("Melebihi kapasitas yang dicatat.",color=warn)
            if (assigned.isEmpty()) Link("Lepas ${person.name}") {db.save(plan.copy(team=plan.team-person))}
        }
        for (row in kit.rows.filter {it.external}) {
            Item(row.key,row.choice.owner+" • "+(if (row.choice.confirmed) "disetujui" else "perlu konfirmasi"),I.Group) {
                v.push(Screen.KIT,plan.id,row.key)
            }
        }
        val moves=plan.allocate(kit)
        if (moves.isEmpty()) Sub("Belum ada barang siap dengan berat yang cocok untuk dibagi.")
        else {
            Cap("Usulan pembagian")
            for (move in moves) Sub("${move.key} • ${mass(move.grams)} → ${move.person}")
            Action("Terapkan sebagai usulan",I.Check) {
                v.ask("Simpan pembagian?","Barang yang dialihkan perlu dikonfirmasi lagi di checklist. Tidak ada pesan yang dikirim.","Simpan") {
                    if (db.data.plan(plan.id)==plan) db.save(plan.suggestTeam(kit))
                }
            }
        }
    }
}

@Composable
internal fun GearLifecycle(g:Gear,history:List<Hike>) {
    val summary=remember(g,history) {g.wear(history)}
    Panel {
        Cap("Siklus penggunaan")
        Sub("${summary.uses} kali dipakai • ${num(summary.km,1)} km perjalanan terkait")
        if (summary.km>0 && g.price>0) Sub("Biaya per km perjalanan • "+money((g.price/summary.km).roundToLong()))
        summary.due?.let { Sub("Pemeriksaan pada "+dateText(it)) }
        summary.remaining?.let { Sub("$it pemakaian lagi sebelum pemeriksaan") }
        summary.issues.forEach { Sub(it) }
        if (g.kind=="Sepatu") Sub("Untuk pergantian sepatu di tengah perjalanan, lihat jarak di pencatat sepatu.")
    }
}
