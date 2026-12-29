package id.haula.trail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Commit only the affected choice on the latest plan. Never replace an edited plan with an old copy. */
internal fun Store.applyPack(change: PackChange, undo: Boolean = false) {
    val latest = data.plan(change.planId) ?: return
    val updated = if (undo) change.undo(latest) else change.apply(latest)
    if (updated != latest) save(updated)
}

@Composable
internal fun PackSteps(plan: Plan, kit: Packing, close: () -> Unit) {
    val db = repo
    val v = hub
    var skipped by rememberSaveable(plan.id) { mutableStateOf(emptyList<String>()) }
    var previous by remember(plan.id) { mutableStateOf<PackChange?>(null) }
    val queue = remember(kit, skipped) { kit.queue(skipped) }
    val row = queue.firstOrNull()
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = gap) {
            Glyph(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali ke checklist", card, click = close)
            Txt("Mode kemas", 18, ink, bold, Modifier.weight(1f))
            Link("Daftar", click = close)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = gap) {
            Panel(bg = Deep) {
                Cap("Perlengkapan pribadi", Lime)
                Txt(plan.name, 18, white, bold)
                Gauge(kit.packed,kit.rows.size,Lime,white.copy(.22f))
                Sub("${kit.packed} dari ${kit.rows.size} selesai • ${queue.size} siap dicek", color = white)
            }
            if (row != null) {
                Panel {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = gap) {
                        Mark(gearIcon(row.key), soft, accent, 54)
                        Column(Modifier.weight(1f),verticalArrangement = tight) {
                            Cap(row.key)
                            Txt(row.label, 21, ink, bold)
                        }
                    }
                    Line()
                    Metrics(
                        "Jumlah" to (num(row.choice.quantity,4) + " " + row.item?.unit.orEmpty()),
                        "Berat" to (if (row.grams > 0) mass(row.grams) else "—"),
                        "Letak" to row.location(),
                    )
                    Link("Ubah pilihan atau jumlah") { v.push(Screen.KIT,plan.id,row.key) }
                    Action(if (row.choice.worn) "Sudah dikenakan" else "Sudah dikemas", I.Check, orange = true) {
                        // The queue includes only personal items that are currently ready.
                        if (row.packable) plan.packChange(row, true)?.let { change ->
                            db.applyPack(change)
                            previous = change
                            skipped = skipped - row.key
                        }
                    }
                    if (queue.size > 1) Action("Periksa nanti", I.Schedule, alt = true) {
                        skipped = skipped - row.key + row.key
                    }
                }
            } else {
                Panel {
                    Item(if (kit.packed == kit.rows.size) "Semua baris selesai" else "Tidak ada barang siap dikemas",
                        if (kit.packed == kit.rows.size) "Periksa kembali isi tas sebelum berangkat."
                        else "Masih ada ${kit.rows.size - kit.ready} baris yang perlu diperiksa di daftar.",
                        if (kit.packed == kit.rows.size) I.DoneAll else I.Backpack)
                    Action("Buka checklist", I.Checklist, click = close)
                }
            }
            previous?.takeIf { it.canUndo(plan) }?.let { last ->
                Item("Batalkan centang", last.key, Icons.AutoMirrored.Outlined.Undo) {
                    db.applyPack(last, undo = true)
                    previous = null
                }
            }
            if (kit.ready < kit.rows.size) {
                Sub("Barang yang kurang dan konfirmasi anggota regu tetap di checklist utama.")
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
internal fun PreparationCard(plan: Plan, kit: Packing) {
    val v = hub
    val unresolved = kit.rows.filterNot { it.ready }
    val check = kit.rows.count { it.packable }
    val remaining = (preChecks + plan.reminders).distinct().count { it !in plan.prep }
    Panel {
        if (unresolved.isNotEmpty()) {
            val preview = unresolved.take(2).joinToString(", ") { it.key }
            val others = if (unresolved.size <= 2) "" else " dan ${unresolved.size - 2} lainnya"
            Item("${unresolved.size} perlu diperiksa", preview + others, I.Inventory2) {
                v.push(Screen.PACK, plan.id, "missing")
            }
            Line()
        }
        if (check > 0) {
            Item("$check siap dikemas", "Periksa satu per satu sesuai letak barang", I.Backpack, "Mulai") {
                v.push(Screen.PACK, plan.id, "guide")
            }
        } else if (unresolved.isEmpty()) {
            Item("Checklist selesai", "${kit.packed} dikemas atau dikonfirmasi", I.DoneAll) {
                v.push(Screen.PACK, plan.id)
            }
        }
        if (remaining > 0) {
            Item("Sebelum berangkat", "$remaining pengingat belum dicentang", I.Checklist) {
                v.push(Screen.PLAN, plan.id, "checks")
            }
        }
    }
}
