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
internal fun DailyPanel(plan:Plan) {
    val db=repo
    val v=hub
    val data=lib
    var open by rememberSaveable {mutableStateOf(v.dest.tool=="H52")}
    Panel {
        SwitchRow("Bekal per hari",open,"Air, porsi makanan dan bahan bakar untuk isi tasmu.") {open=it}
        if (!open) return@Panel
        val trail=data.trail(plan.trail)
        val kit=remember(plan,data.gear,trail) {packing(plan,data.gear,trail?.points?.stats())}
        var index by rememberSaveable {mutableIntStateOf(0)}
        val day=(index+1).coerceIn(1,plan.days.coerceAtLeast(1))
        Pick("Hari ke","$day / ${plan.days}",(1..plan.days.coerceIn(1,365)).map {"Hari $it"}) {index=it}
        val meals=plan.meals.filter {it.day==day && it.slot !in listOf("Air","Bahan bakar")}
        if (meals.isNotEmpty()) Sub("Dari menu • ${num(meals.sumOf {it.portions})} porsi • "+mass(meals.sumOf {it.portions*it.grams}))
        val initial=plan.daily[day] ?: DailyNeed()
        var water by rememberSaveable(day,initial) {mutableStateOf(initial.liters.input())}
        var food by rememberSaveable(day,initial) {mutableStateOf(initial.food.input())}
        var fuel by rememberSaveable(day,initial) {mutableStateOf(initial.fuel.input())}
        Field("Air (liter)",water,number=true) {water=it}
        Field("Makanan (porsi)",food,number=true) {food=it}
        Field("Bahan bakar (gram)",fuel,number=true) {fuel=it}
        val next=DailyNeed(water.dec(),food.dec(),fuel.dec())
        val valid=listOf(water,food,fuel).all {it.isBlank() || it.dec(-1.0)>=0}
        Action("Simpan hari $day",I.Check,enabled=valid) {
            db.save(plan.copy(daily=plan.daily+(day to next)))
            v.message="Bekal hari $day tersimpan"
        }
        if (plan.days>1) Link("Gunakan juga untuk hari yang belum diisi") {
            if (valid) {
                val extra=(1..plan.days.coerceAtMost(365)).filter {it !in plan.daily || it==day}.associateWith {next}
                db.save(plan.copy(daily=plan.daily+extra))
            } else v.message="Periksa angka bekal."
        }
        val total=plan.needTotal
        Cap("Total hari tersimpan • ${plan.daily.keys.count {it in 1..plan.days}}/${plan.days}")
        Metrics("Air" to "${num(total.liters)} L","Makanan" to "${num(total.food)} porsi","Bahan bakar" to mass(total.fuel))
        if (plan.daily.any {it.key>plan.days}) Sub("Catatan di luar durasi rencana dikecualikan.",color=warn)
        for (kind in listOf("Air","Makanan","Bahan bakar")) {
            val row=kit.rows.find {it.key==kind}
            val goal=total.quantity(kind,when(kind) {"Air"->"liter"; "Makanan"->"porsi"; else->"gram"}) ?: continue
            if (goal<=0) continue
            val item=row?.item
            val want=item?.let {total.quantity(kind,it.unit)}
            val message=when {
                row==null -> "Belum ada di checklist"
                row.external -> "Dibawa ${row.choice.owner} • pastikan jumlah"
                item==null -> "Belum ada barang"
                want==null || !item.consumable -> "Cek satuan dan jenis habis pakai"
                else -> "Target ${num(want)} ${item.unit} • "+(if (row.ready) "terpilih ${num(row.choice.quantity)}" else row.state)+
                    (if (want>item.stock) " • stok kurang ${num(want-item.stock)}" else "")
            }
            Item(kind,message,gearIcon(kind)) {
                if (row!=null) v.push(Screen.KIT,plan.id,kind)
                else v.push(Screen.PACK,plan.id)
            }
        }
        val updated=plan.matchRations(kit)
        if (updated!=plan) {
            val changes=updated.choices.filter { (key,value)->plan.choices[key]!=value }
            changes.forEach { (key,value)->Sub("$key → ${num(value.quantity)} ${value.unit}") }
            Action("Sesuaikan checklist",I.Checklist,alt=true,enabled=next==initial) {
                if (db.data.plan(plan.id)==plan && db.data.gear==data.gear) db.save(updated)
            }
        }
        Sub("Masukkan kebutuhan pribadi. Hanya satuan cocok untuk barang yang belum dikemas yang bisa diterapkan. Stok inventaris tetap.")
    }
}

@Composable
internal fun SupplyLedger(h:Hike) {
    val db=repo
    val v=hub
    val items=h.packed.filter {it.consumable}
    if (items.isEmpty()) return
    var open by rememberSaveable(h.id) {mutableStateOf(v.dest.tool=="H53")}
    SwitchRow("Sisa bekal",open,"Berat tas sesuai catatan • ${mass(h.leftGrams)}") {open=it}
    if (!open) return
    if (h.knownLoad==null) Sub("Berat sebagian barang belum diketahui.",color=warn)
    for (g in items) {
        val used=h.consumed[g.id] ?: 0.0
        val left=(g.qty-used).coerceAtLeast(0.0)
        Item(g.name,"Sisa ${num(left)} / ${num(g.qty)} ${g.unit}",gearIcon(g.kind))
        if (g.qty>0) Gauge(left,g.qty)
        var entry by rememberSaveable(g.id,used) {mutableStateOf(used.input())}
        Field("Total terpakai (${g.unit})",entry,number=true) {entry=it}
        val amount=if (entry.isBlank()) 0.0 else entry.dec(-1.0)
        if (amount !in 0.0..g.qty) Sub("Jumlah harus di antara 0 dan ${num(g.qty)}.",color=warn)
        else if (amount!=used) Action("Catat pemakaian ${g.name}",I.Check,alt=true) {
            db.updateHike(h.id) {if (it.done) it else it.withConsumption(g.id,amount)}
            v.message="Catatan bekal disimpan"
        }
    }
    Sub("Angka ini memperbarui catatan perjalanan saja. Konfirmasi pengurangan stok di jurnal setelah selesai.")
}
