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
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun RuleEditor(plan: Plan) {
    val db = repo
    val v = hub
    var expand by rememberSaveable { mutableStateOf(false) }
    var rule by draftState {
        plan.localRule ?: LocalRule(place = plan.placeKey(), checked = today())
    }
    val labels = listOf("Deteksi otomatis", "Umum") + references.map { it.label }
    var manager by rememberSaveable { mutableStateOf(plan.manager) }
    Panel {
        Item(
            "Ketentuan lokal",
            plan.localRule?.let { "${it.items.size} kategori tambahan • " + dateText(it.checked) }
                ?: "Sesuaikan setelah cek ke pengelola",
            I.FactCheck,
        ) {
            expand = !expand
        }
        if (!expand) {
            plan.localRule?.let { r ->
                if (r.source != "") Sub(r.source)
                if (r.note != "") Txt(r.note)
            }
        } else {
            Pick("Pilih rujukan bawaan", manager.ifBlank { labels.first() }, labels) { i ->
                manager = if (i == 0) "" else labels[i]
            }
            Field("Sumber atau nama basecamp", rule.source) { rule = rule.copy(source = it) }
            DateField("Tanggal diperiksa", rule.checked) { rule = rule.copy(checked = it) }
            Field("Catatan ketentuan", rule.note, multi = true) { rule = rule.copy(note = it) }
            val types =
                (gearKinds + lib.gear.map { it.kind }).distinct().sorted() - rule.items.toSet()
            if (types.isNotEmpty())
                Pick("Masukkan ke checklist", "Tambah kategori", types) {
                    rule = rule.copy(items = rule.items + types[it])
                }
            rule.items.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        CheckRow(s, s in rule.group, "Centang bila bisa dibagi dengan regu") { on ->
                            rule = rule.copy(group = if (on) rule.group + s else rule.group - s)
                        }
                    }
                    Glyph(I.Close, "Hapus $s") {
                        rule = rule.copy(items = rule.items - s, group = rule.group - s)
                    }
                }
            }
            Sub(
                "Catatan tambahan akan dipakai pada rencana baru dengan gunung yang sama. Pilihan rujukan bawaan berlaku untuk rencana ini."
            )
            Action("Simpan ketentuan", I.Check) {
                val saved = rule.takeIf {
                    it.items.isNotEmpty() || it.note.isNotBlank() || it.source.isNotBlank()
                }
                db.change { lib ->
                    val local = lib.profile.localRules
                    lib.copy(
                        profile =
                            lib.profile.copy(
                                localRules =
                                    if (saved == null) local - plan.placeKey()
                                    else local + (plan.placeKey() to saved)
                            ),
                        plans =
                            lib.plans.map {
                                if (it.id == plan.id) it.copy(manager = manager, localRule = saved)
                                else it
                            },
                    )
                }
                expand = false
                v.message = "Checklist diperbarui"
            }
        }
    }
}
