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
fun ExpensePage(id: String) {
    val p = lib.plan(id) ?: return
    val v = hub
    val db = repo
    val types =
        listOf(
            "Transportasi",
            "Simaksi",
            "Parkir",
            "Logistik",
            "Sewa alat",
            "Penginapan",
            "Lainnya",
        )
    var budget by rememberSaveable { mutableStateOf(p.budget.input()) }
    var title by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf(false) }
    var type by rememberSaveable { mutableIntStateOf(0) }
    Page("Pengeluaran") {
        Panel(bg = Deep) {
            Cap("Bagian saya", Lime)
            Txt(money(p.totalCost), 26, white, bold)
            if (p.budget > 0) {
                Gauge(
                    p.totalCost,
                    p.budget,
                    if (p.totalCost > p.budget) Clay else Lime,
                    white.copy(.2f),
                )
                Sub("Sisa anggaran  •  " + money(p.budget - p.totalCost), color = white)
            }
            Sub(
                "Biaya regu  •  " +
                    money(p.costs.filter { it.group }.sumOf { it.amount }) +
                    " / ${p.people} orang",
                color = white.copy(.85f),
            )
        }
        Panel {
            Field("Anggaran pribadi (Rp)", budget, number = true) { budget = it }
            if (budget.dec().toLong() != p.budget)
                Link("Perbarui anggaran") { db.save(p.copy(budget = budget.dec().toLong())) }
            Pick("Kategori", types[type], types) { type = it }
            Field("Keterangan", title) { title = it }
            Field("Nominal tanpa pemisah ribuan", amount, number = true) { amount = it }
            SwitchRow("Bagi rata ke seluruh peserta", group) { group = it }
            Action("Catat pengeluaran", I.Add, enabled = amount.dec().toLong() > 0) {
                val c =
                    Cost(title.ifBlank { types[type] }, amount.dec().toLong(), types[type], group)
                db.save(p.copy(costs = p.costs + c, budget = budget.dec().toLong()))
                title = ""
                amount = ""
                group = false
            }
        }
        if (p.costs.isNotEmpty())
            Panel {
                Cap("Rincian")
                p.costs.reversed().forEach { c ->
                    Item(
                        c.title,
                        c.type + if (c.group) " • regu" else " • pribadi",
                        I.Receipt,
                        money(c.amount),
                    ) {
                        v.ask("Hapus biaya?", c.title + " • " + money(c.amount)) {
                            db.save(p.copy(costs = p.costs - c))
                        }
                    }
                }
            }
    }
}

@Composable
fun FoodPage(id: String) {
    val p = lib.plan(id) ?: return
    val db = repo
    val v = hub
    val food =
        lib.gear.filter { it.kind == "Makanan" || it.kind == "Air" || it.kind == "Bahan bakar" }
    val slots = listOf("Pagi", "Siang", "Malam", "Camilan", "Air", "Bahan bakar")
    var slot by rememberSaveable { mutableIntStateOf(0) }
    var title by rememberSaveable { mutableStateOf("") }
    var n by rememberSaveable { mutableStateOf("1") }
    var grams by rememberSaveable { mutableStateOf("") }
    var cal by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableIntStateOf(0) }
    Page("Logistik & menu") {
        Panel {
            Cap("Rencana konsumsi")
            Metrics(
                "Seluruh porsi" to num(p.meals.sumOf { it.portions }),
                "Berat" to mass(p.meals.sumOf { it.portions * it.grams }),
                "Kalori" to num(p.meals.sumOf { it.portions * it.kcal }, 0),
            )
            Sub(
                "Menu untuk perencanaan. Masukkan jumlah bawaan di checklist agar berat tidak dihitung dua kali."
            )
        }
        DailyPanel(p)
        Panel {
            Pick("Jadwal", "Hari ${day+1}", (1..p.days).map { "Hari $it" }) { day = it }
            Choices(slots, slot) { slot = it }
            if (food.isNotEmpty())
                Pick(
                    "Ambil detail stok",
                    "Pilih dari inventaris",
                    food.map { it.name + " • " + it.unit },
                ) {
                    title = food[it].name
                    grams = food[it].weight.input()
                    cal = food[it].calories.input()
                }
            Field("Nama", title) { title = it }
            Field("Jumlah porsi / satuan", n, number = true) { n = it }
            Row(horizontalArrangement = gap) {
                Field("Gram / unit", grams, Modifier.weight(1f), number = true) { grams = it }
                Field("Kkal / unit", cal, Modifier.weight(1f), number = true) { cal = it }
            }
            Action("Tambah logistik", I.Add, enabled = title.isNotBlank() && n.dec() > 0) {
                val m = Meal(day + 1, title, n.dec(), grams.dec(), cal.dec(), slots[slot])
                db.save(p.copy(meals = p.meals + m))
                title = ""
                n = "1"
                grams = ""
                cal = ""
            }
        }
        for ((d, meals) in p.meals.groupBy { it.day }.toSortedMap()) {
            Panel {
                Cap("Hari $d • " + mass(meals.sumOf { it.grams * it.portions }))
                meals
                    .sortedBy { slots.indexOf(it.slot) }
                    .forEach { m ->
                        Item(
                            m.name,
                            m.slot +
                                " • " +
                                num(m.portions) +
                                " unit • " +
                                num(m.portions * m.kcal, 0) +
                                " kkal",
                            I.Restaurant,
                            mass(m.portions * m.grams),
                        ) {
                            v.ask("Hapus catatan?", m.name) { db.save(p.copy(meals = p.meals - m)) }
                        }
                    }
            }
        }
    }
}
