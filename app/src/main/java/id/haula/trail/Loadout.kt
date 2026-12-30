package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*

import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import java.time.LocalDate

fun care(g: Gear, history: List<Hike>, date: LocalDate = LocalDate.now()): String? {
    val start = g.checked.ifBlank { g.purchased }
    if (g.serviceEvery > 0) {
        val count = history.count { g.id in it.used && dateText(it.end,"yyyy-MM-dd") > start }
        if (count >= g.serviceEvery) return "Periksa setelah $count pemakaian"
    }
    if (g.serviceDays > 0) {
        val due = runCatching { LocalDate.parse(start).plusDays(g.serviceDays.toLong()) }.getOrNull()
            ?: return "Tambahkan tanggal pembelian atau pemeriksaan"
        if (!due.isAfter(date)) return "Jadwal periksa " + dateText(due.toString())
    }
    return null
}

@Composable
fun CareSummary(all: Boolean = false) {
    val data = lib
    val v = hub
    val list = remember(data.gear,data.hikes,today()) {
        val history = data.history
        data.gear.mapNotNull { g -> care(g,history)?.let { g to it } }
    }
    if (all) list.forEach { (g,reason) ->
        Item(g.name,reason,I.Build) { v.push(Screen.GEAR_ITEM,g.id) }
    } else if (list.isNotEmpty()) Item("Perawatan • ${list.size} barang",list.first().first.name,I.Build) { v.push(Screen.ANALYSIS) }
}

private data class Load(val grams: Double = 0.0, val liters: Double = 0.0,
                        val picks: Map<String,String> = emptyMap())

// Keep the non-dominated weight/volume combinations. Do not change what has been packed,
// is supplied by somebody else or still needs a quantity decision.
fun lighterPlan(plan: Plan, gear: List<Gear>, kit: Packing, stats: Stats?): Plan? {
    var frontier = listOf(Load())
    val date = maxOf(today(), plan.lastDate)
    for (r in kit.rows.sortedBy { it.key == "Carrier" }) {
        if (r.external || r.choice.worn) continue
        val bag = r.key == "Carrier"
        val original = r.item
        val fixed = r.packed || r.choice.packed || original == null || (!r.ready && !bag) ||
                r.choice.quantity <= 0 || original.weight <= 0
        val variants = if (fixed) listOf(original) else gear.filter { g ->
            g.kind == r.key && g.unit == r.choice.unit && g.stock >= r.choice.quantity &&
                g.state(date) == "Siap" && g.weight > 0 && g.consumable == original?.consumable &&
                (if (bag) g.capacity > 0 else g.volume > 0 || g.id == original?.id)
        }.ifEmpty { listOf(original) }
        val options = mutableListOf<Load>()
        for (load in frontier) for (g in variants) {
            if (bag && g != null &&
                ((g.capacity>0 && load.liters>g.capacity) || (g.maxLoad>0 && load.grams>g.maxLoad*1000))) continue
            val changed = g != null && g.id != original?.id
            options.add(Load(load.grams + (g?.weight ?: 0.0)*r.choice.quantity,
                load.liters + (if(bag) 0.0 else (g?.volume ?: 0.0)*r.choice.quantity),
                if (changed) load.picks + (r.key to g!!.id) else load.picks))
        }
        var lightest = Double.POSITIVE_INFINITY
        val efficient = options.sortedWith(compareBy<Load>{ it.liters }.thenBy { it.grams }).filter {
            if (it.grams < lightest) { lightest = it.grams; true } else false
        }
        frontier = if (efficient.size <= 256) efficient else List(256) { efficient[it * efficient.lastIndex / 255] }
    }
    val best = frontier.minByOrNull { it.grams } ?: return null
    val choices = kit.rows.filter { it.key in best.picks }.associate {
        it.key to it.choice.copy(gear = best.picks.getValue(it.key), packed = false, packedState = "")
    }
    if (choices.isEmpty()) return null
    val next = plan.copy(choices = plan.choices + choices)
    val candidate = packing(next, gear, stats)
    return next.takeIf { candidate.ready > kit.ready || candidate.ready == kit.ready && candidate.weight < kit.weight }
}

val bagZones = listOf("Tutup","Dekat punggung","Dasar","Saku luar")

fun PackingRow.zone() = choice.zone.takeIf { it in bagZones } ?: when(key) {
    "Matras","Kantong tidur","Baju ganti","Sandal" -> bagZones[2]
    "Peluit","Botol air","Peta","Kompas","Tabir surya","Dokumen" -> bagZones[3]
    "P3K","Jaket hangat","Jas hujan","Lampu kepala","Obat pribadi","Rain cover" -> bagZones[0]
    else -> bagZones[1]
}

fun PackingRow.need() = choice.action.ifBlank {
    when {
        external -> "Konfirmasi"
        state == "Rusak" -> "Perbaiki"
        state !in listOf("Belum punya","Habis","Kedaluwarsa") && !state.startsWith("Kurang") -> "Periksa kembali"
        item?.consumable == true || key in listOf("Makanan","Air","Baterai cadangan","Obat pribadi","Bahan bakar") -> "Beli"
        key in listOf("Tenda","Carrier","Kompor","Matras","Kantong tidur") -> "Sewa"
        else -> "Pinjam"
    }
}

@Suppress("DEPRECATION")
@Composable
fun Loadout(id: String) {
    val v = hub
    val db = repo
    val data = lib
    val p = data.plan(id) ?: return
    val gear = data.gear
    val trail = data.trail(p.trail)
    val stats = remember(trail) { trail?.points?.stats() }
    val kit = remember(p,gear,stats) { packing(p,gear,stats) }
    val alt by produceState<Plan?>(null,kit,p) {
        value = null
        value = withContext(Dispatchers.Default) { lighterPlan(p,gear,kit,stats) }
    }
    val proposed = alt?.takeIf { it.id == p.id && it.copy(choices=p.choices)==p }
    val clipboard = LocalClipboardManager.current
    val bag = kit.rows.firstOrNull { it.key == "Carrier" }?.item
    val missing = kit.rows.filterNot { it.ready }.groupBy { it.need() }
    val items = kit.rows.filter { it.item != null && !it.external && !it.choice.worn && it.key != "Carrier" }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    Page("Simulasi tas") {
        Panel(bg=Deep) {
            Cap("Carrier",Lime)
            Txt(bag?.name ?: "Belum ada carrier",21,white,bold)
            Metrics("Isi tas" to mass(items.sumOf { it.grams }), "Dengan tas" to mass(kit.weight),
                "Volume" to "${num(kit.volume,1)} L",fg=white,dim=white)
            if (kit.capacity>0) Gauge(kit.volume,kit.capacity,Lime,white.copy(.2f))
            Txt("Kapasitas " + (bag?.capacity?.takeIf { it>0 }?.let { num(it)+" L" } ?: "—") +
                    " • Batas isi " + (bag?.maxLoad?.takeIf { it>0 }?.let { num(it)+" kg" } ?: "—"),13,white)
        }
        if (kit.unknown || kit.volumeIncomplete) Note("Total sementara. Lengkapi berat, volume dan barang yang belum tersedia sebelum memilih tas.",true)
        ReplacementPanel(p,kit,stats)
        TeamPanel(p,kit)
        if (proposed != null) {
            val next = packing(proposed,gear,stats)
            Panel {
                Cap(if(next.weight < kit.weight) "Hemat " + mass(kit.weight-next.weight) else "Alternatif sesuai kapasitas")
                next.rows.filter { row -> row.item?.id != kit.rows.first { it.key==row.key }.item?.id }
                    .forEach { Txt("${it.key} → ${it.label}",14,ink,bold) }
                Sub("Hasil • ${mass(next.weight)} dan ${num(next.volume,1)} L. Periksa fungsi setiap pengganti.")
                Action("Terapkan pilihan",I.Check) {
                    if (db.data.plan(id)==p && db.data.gear==gear) db.save(proposed)
                }
            }
        } else Sub("Pencarian kombinasi menggunakan stok, kondisi, satuan dan kapasitas. Barang yang sudah dikemas tetap dipertahankan.")
        if (items.isNotEmpty()) {
            Section("Susunan barang")
            Panel {
                Sub("Ketuk bagian tas untuk mengatur isinya. Letakkan barang padat dekat punggung dan perlengkapan cepat pakai di tempat terjangkau.")
                Row(Modifier.fillMaxWidth().height(212.dp), horizontalArrangement = tight) {
                    @Composable fun Zone(i:Int,mod:Modifier) {
                        val rows = items.filter { it.zone() == bagZones[i] }
                        val on = i==selected
                        Column(mod.background(if(on) Pine else soft,RoundedCornerShape(18.dp))
                            .clickable { selected=i }.padding(8.dp),verticalArrangement=Arrangement.Center,
                            horizontalAlignment=Alignment.CenterHorizontally) {
                            Txt(bagZones[i],13,if(on) white else ink,bold)
                            Txt("${rows.size} • ${mass(rows.sumOf { it.grams })}",12,if(on) Lime else accent)
                        }
                    }
                    Column(Modifier.weight(2f), verticalArrangement=tight) {
                        listOf(0,1,2).forEach { Zone(it,Modifier.weight(if(it==1) 1.5f else 1f).fillMaxWidth()) }
                    }
                    Zone(3,Modifier.weight(1f).fillMaxHeight())
                }
                val shown = items.filter { it.zone()==bagZones[selected] }
                if (shown.isEmpty()) Sub("Bagian ini kosong.")
                shown.forEach { r ->
                    Pick(r.label + " • " + mass(r.grams),r.zone(),bagZones) { i ->
                        db.save(p.copy(choices = p.choices + (r.key to r.choice.copy(zone=bagZones[i]))))
                    }
                }
            }
        }
        SidePanel(p,kit)
        Section("Kekurangan • ${missing.values.sumOf { it.size }}")
        if (missing.isEmpty()) Sub("Semua kebutuhan tersedia. Periksa lagi saat mengemas.")
        else {
            Sub("Saran berdasarkan kondisi barang. Ketuk untuk mengubah tindakan atau memilih barang.")
            Action("Salin daftar",I.ContentCopy,alt=true) {
                clipboard.setText(AnnotatedString(missing.entries.joinToString("\n\n") { (task,rows) ->
                    task+"\n"+rows.joinToString("\n") { "• "+it.key+" — "+it.state }
                }))
                v.message = "Daftar disalin"
            }
            missing.forEach { (task,rows) ->
                Panel {
                    Cap(task)
                    rows.forEach { r -> Item(r.key,r.state,gearIcon(r.key)) { v.push(Screen.KIT,p.id,r.key) } }
                }
            }
        }
    }
}
