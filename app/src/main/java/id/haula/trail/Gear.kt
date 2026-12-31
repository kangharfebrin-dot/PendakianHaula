package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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
import java.io.OutputStream
import kotlinx.coroutines.*

fun gearIcon(k: String) =
    when (k) {
        "Carrier" -> I.Backpack
        "Matras",
        "Kantong tidur" -> I.Bed
        "Makanan",
        "Alat makan" -> I.Restaurant
        "Air",
        "Filter air",
        "Botol air" -> I.WaterDrop
        "Powerbank",
        "Baterai cadangan" -> I.BatteryFull
        "Lampu kepala" -> I.FlashlightOn
        "Jas hujan",
        "Rain cover" -> I.Umbrella
        "Kompor",
        "Bahan bakar" -> I.LocalFireDepartment
        "Obat pribadi",
        "P3K" -> I.MedicalServices
        "Tenda" -> I.Cabin
        "Peta" -> I.Map
        "Kompas" -> I.Explore
        "Telepon" -> I.PhoneAndroid
        "Kamera" -> I.CameraAlt
        else -> I.Inventory2
    }

fun csv(value: Any): String {
    val t = value.toString()
    val safe = if (t.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$t" else t
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

fun exportGear(gear: List<Gear>, out: OutputStream) {
    val w = out.bufferedWriter()
    w.appendLine(
        "\uFEFFNama,Merek,Kategori,Gram per unit,Liter per unit,Kapasitas tas,Stok,Unit,Kondisi,Harga total,Kedaluwarsa,Diperiksa,Dibeli,Catatan"
    )
    gear.forEach { g ->
        w.appendLine(
            listOf(
                    g.name,
                    g.brand,
                    g.kind,
                    g.weight,
                    g.volume,
                    g.capacity,
                    g.stock,
                    g.unit,
                    g.condition,
                    g.price,
                    g.expires,
                    g.checked,
                    g.purchased,
                    g.note,
                )
                .joinToString(",") { csv(it) }
        )
    }
    w.flush()
}

@Composable
fun Inventory() {
    val v = hub
    val data = lib.gear
    var query by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableIntStateOf(0) }
    val date=today()
    val ready=remember(data,date) { data.count { it.state(date)=="Siap" } }
    val list = remember(data,date,type,query) {
        data
            .filter { g ->
                ("${g.name} ${g.brand} ${g.kind}").contains(query.trim(), true) &&
                    when (type) {
                        1 -> g.state(date) == "Siap"
                        2 -> g.consumable
                        3 -> g.state(date) != "Siap"
                        else -> true
                    }
            }
            .sortedBy { it.name.lowercase() }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = gap,
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title("Peralatan", Modifier.weight(1f))
                Glyph(I.Insights, "Analisis barang", card) { v.push(Screen.ANALYSIS) }
                Spacer(Modifier.width(9.dp))
                Glyph(I.Add, "Tambah barang", Clay, Deep) { v.push(Screen.GEAR_FORM) }
            }
        }
        item {
            Panel(bg = Deep, pad = 19) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                    Ic(I.Backpack, Lime)
                    Cap("Inventaris pribadi", Lime)
                }
                Metrics(
                    "Barang" to data.size.toString(),
                    "Siap" to ready.toString(),
                    "Perlu dicek" to (data.size-ready).toString(),
                    fg = white,
                    dim = white.copy(.8f),
                )
                Gauge(ready, data.size, Lime, white.copy(.2f))
            }
        }
        item {
            Item("Checklist & templat", "Susun bawaan untuk perjalanan", I.Checklist) {
                v.push(Screen.PLANS)
            }
        }
        if (data.isEmpty())
            item {
                Empty(
                    "Mulai dari satu barang",
                    "Catat barang yang kamu miliki. Haula akan mencocokkannya saat kamu membuat rencana.",
                    I.Inventory2,
                    "Tambah barang",
                ) {
                    v.push(Screen.GEAR_FORM)
                }
            }
        else {
            item {
                Column(verticalArrangement = gap) {
                    Field("Cari nama, merek, kategori", query) { query = it }
                    Choices(listOf("Semua", "Siap", "Stok", "Perlu dicek"), type) { type = it }
                }
            }
            if (list.isEmpty()) item {
                Panel {
                    Sub("Tidak ada barang yang cocok.")
                    Link("Tampilkan semua") { type=0; query="" }
                }
            } else if (type!=0 || query.isNotBlank()) item { Sub("${list.size} dari ${data.size} barang") }
            items(list, key = { it.id }) { g ->
                val status = g.state(date)
                Panel(pad = 12, click = { v.push(Screen.GEAR_ITEM, g.id) }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = gap,
                    ) {
                        if (g.photo != "") LocalPhoto(g.photo, Modifier.size(53.dp))
                        else Mark(gearIcon(g.kind))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Txt(g.name, 14, ink, bold)
                            Sub("${g.kind} • ${num(g.stock)} ${g.unit}")
                            if (status != "Siap") Sub(status, color = bad)
                        }
                        Txt(if (g.weight == 0.0) "—" else mass(g.weight), 12, accent, bold)
                        Ic(I.ChevronRight, muted, 17)
                    }
                }
            }
            item {
                Action("Ekspor inventaris CSV", I.FileDownload, alt = true) {
                    v.export("Haula-inventaris.csv") { exportGear(data, it) }
                }
            }
        }
    }
}

@Composable
fun GearEditor(d: Destination) {
    val v = hub
    val db = repo
    val old = remember { db.data.gear.find { it.id == d.id } }
    val seed = old ?: Gear("", d.extra.ifBlank { "Lainnya" })
    var name by rememberSaveable { mutableStateOf(seed.name) }
    var kind by rememberSaveable { mutableStateOf(seed.kind) }
    var custom by remember { mutableStateOf(false) }
    val categories = (gearKinds + lib.gear.map { it.kind } + kind).distinct().sorted()
    var locked by rememberSaveable { mutableStateOf(old != null || d.extra != "") }
    var brand by rememberSaveable { mutableStateOf(seed.brand) }
    var photo by rememberSaveable { mutableStateOf(seed.photo) }
    var grams by rememberSaveable { mutableStateOf(seed.weight.input()) }
    var volume by rememberSaveable { mutableStateOf(seed.volume.input()) }
    var limit by rememberSaveable { mutableStateOf(seed.maxLoad.input()) }
    var cycles by rememberSaveable { mutableStateOf(seed.serviceEvery.input()) }
    var days by rememberSaveable { mutableStateOf(seed.serviceDays.input()) }
    var cap by rememberSaveable { mutableStateOf(seed.capacity.input()) }
    var stock by rememberSaveable { mutableStateOf(num(seed.stock, 4)) }
    var unit by rememberSaveable { mutableStateOf(seed.unit) }
    var cons by rememberSaveable { mutableStateOf(seed.consumable) }
    var state by rememberSaveable { mutableStateOf(seed.condition) }
    var price by rememberSaveable { mutableStateOf(seed.price.input()) }
    var cal by rememberSaveable { mutableStateOf(seed.calories.input()) }
    var batt by rememberSaveable { mutableStateOf(seed.battery?.toString().orEmpty()) }
    var expires by rememberSaveable { mutableStateOf(seed.expires) }
    var check by rememberSaveable { mutableStateOf(seed.checked) }
    var purchased by rememberSaveable { mutableStateOf(seed.purchased) }
    var note by rememberSaveable { mutableStateOf(seed.note) }
    var more by rememberSaveable { mutableStateOf(false) }
    fun category(k: String) {
        kind = k
        cons = k in consumables
        if (old == null) {
            unit =
                when (k) {
                    "Air" -> "liter"
                    "Makanan" -> "porsi"
                    "Bahan bakar" -> "gram"
                    else -> "buah"
                }
            grams =
                when (k) {
                    "Air" -> "1000"
                    "Bahan bakar" -> "1"
                    else -> ""
                }
            volume = if (k == "Air") "1" else ""
        }
    }
    var initialCategoryApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!initialCategoryApplied && old == null && d.extra.isNotBlank()) category(d.extra)
        initialCategoryApplied = true
    }
    Page(if (old == null) "Tambah barang" else "Edit barang") {
        Panel {
            Field("Nama barang", name, hint = "Misalnya, Carrier 45L") {
                name = it
                if (!locked && old == null) inferKind(it)?.let { k -> if (kind != k) category(k) }
            }
            Pick("Kategori checklist", kind, listOf("＋ Kategori sendiri") + categories) {
                if (it == 0) custom = true
                else {
                    locked = true
                    category(categories[it - 1])
                }
            }
            if (custom)
                AskText("Kategori pribadi", close = { custom = false }) { text ->
                    val k = text.replace("|", " ").take(64).trim()
                    if (k.isNotEmpty()) {
                        locked = true
                        category(categories.firstOrNull { it.equals(k, true) } ?: k)
                    }
                }
            Field("Merek dan tipe", brand) { brand = it }
            PhotoPicker(photo) { photo = it }
        }
        Panel {
            Cap("Jumlah dan ukuran")
            SwitchRow("Habis pakai", cons, "Konfirmasi pemakaian setelah mendaki") { cons = it }
            Row(horizontalArrangement = gap) {
                Field("Stok", stock, Modifier.weight(1f), number = true) { stock = it }
                Box(Modifier.weight(1f)) {
                    Pick("Satuan", unit, if (kind == "Air") listOf("liter", "ml") else units) { i ->
                        val nextUnit = if (kind == "Air") listOf("liter", "ml")[i] else units[i]
                        if (unit != nextUnit && kind == "Air" && stock.isNotBlank())
                            convertAmount(stock.dec(), unit, nextUnit)?.let { stock = num(it, 4) }
                        unit = nextUnit
                        if (kind == "Air") {
                            grams = if (unit == "ml") "1" else "1000"
                            volume = if (unit == "ml") "0,001" else "1"
                        }
                    }
                }
            }
            Field("Berat per $unit (gram)", grams, number = true) { grams = it }
            if (kind == "Carrier") Field("Kapasitas tas (liter)", cap, number = true) { cap = it }
            else Field("Volume terkemas per $unit (liter)", volume, number = true) { volume = it }
            if (kind == "Carrier") Field("Batas berat isi tas (kg)",limit,number=true) { limit = it }
            if (cons) Field("Kalori per $unit (kkal)", cal, number = true) { cal = it }
            if (grams.dec() > 0) Sub("Berat seluruh stok  •  " + mass(grams.dec() * stock.dec()))
        }
        Panel {
            Pick("Kondisi", state, gearConditions) { state = gearConditions[it] }
            if (cons || expires != "") DateField("Kedaluwarsa", expires, true) { expires = it }
            CheckRow("Periksa detail tambahan", more, "Baterai, pembelian, catatan, perawatan") {
                more = it
            }
            if (more) {
                Field("Cek setiap berapa pemakaian",cycles,number=true) { cycles = it }
                Field("Cek setiap berapa hari",days,number=true) { days = it }
                Sub("Kosongkan untuk menonaktifkan. Hitungan sejak dicek atau dibeli.")
                Field("Baterai % (opsional)", batt, number = true) { batt = it }
                Field("Harga pembelian total (Rp)", price, number = true) { price = it }
                DateField("Dibeli", purchased, true) { purchased = it }
                DateField("Terakhir diperiksa", check, true) { check = it }
                if (!cons) DateField("Kedaluwarsa", expires, true) { expires = it }
                Field("Catatan", note, multi = true) { note = it }
            }
        }
        Action("Simpan barang", I.Check, enabled = name.isNotBlank()) {
            when {
                stock.dec(-1.0) < 0 || (!cons && stock.dec() % 1.0 != 0.0) ->
                    v.message = "Periksa jumlah stok"
                listOf(grams, volume, cap, price, cal).any {
                    it.isNotBlank() && it.dec(-1.0) < 0
                } -> v.message = "Isi angka positif tanpa pemisah ribuan"
                batt.isNotEmpty() && (batt.toIntOrNull() ?: -1) !in 0..100 ->
                    v.message = "Baterai harus 0 sampai 100"
                else -> {
                    db.save(
                        seed.copy(
                            name = name.trim(),
                            kind = kind,
                            brand = brand,
                            photo = photo,
                            weight = grams.dec(),
                            volume = volume.dec(),
                            capacity = cap.dec(),
                    maxLoad = if (kind=="Carrier") limit.dec().coerceIn(0.0, 500.0) else 0.0,
                    serviceEvery = cycles.dec().toInt().coerceIn(0,100000),
                    serviceDays = days.dec().toInt().coerceIn(0,36500),
                            stock = stock.dec(),
                            unit = unit,
                            consumable = cons,
                            condition = state,
                            expires = expires,
                            checked = check,
                            price = price.dec().toLong(),
                            note = note,
                            battery = batt.toIntOrNull(),
                            calories = cal.dec(),
                            purchased = purchased,
                        )
                    )
                    v.back()
                    v.message = "Barang disimpan"
                }
            }
        }
    }
}

@Composable
fun GearPage(id: String) {
    val v = hub
    val db = repo
    val g = lib.gear.find { it.id == id } ?: return
    var add by remember { mutableStateOf(false) }
    val h = lib.history.filter { it.packed.any { item -> item.id == g.id } }
    Page(
        "Detail barang",
        action = { Glyph(I.Edit, "Edit barang", card) { v.push(Screen.GEAR_FORM, id) } },
    ) {
        if (g.photo != "") LocalPhoto(g.photo, Modifier.fillMaxWidth().height(240.dp), 1200)
        Title(g.name)
        Sub(
            listOf(g.kind, g.brand, g.state(today())).filter { it.isNotBlank() }.joinToString(" • ")
        )
        Panel {
            Metrics(
                "Berat / unit" to mass(g.weight),
                "Stok" to "${num(g.stock)} ${g.unit}",
                if (g.kind == "Carrier") "Kapasitas" to "${num(g.capacity)} L"
                else "Volume / unit" to "${num(g.volume,3)} L",
            )
            Line()
            Metrics(
                "Dibawa" to h.size.toString(),
                "Dipakai" to h.count { id in it.used }.toString(),
                "Biaya / pakai" to
                    (if (h.none { id in it.used } || g.price == 0L) "—"
                    else money(g.price / h.count { id in it.used })),
            )
            if (g.price > 0) Sub("Harga " + money(g.price))
            if (g.battery != null) Sub("Baterai ${g.battery}%")
            if (g.calories > 0) Sub("${num(g.calories)} kkal per ${g.unit}")
            if (g.purchased != "") Sub("Dibeli " + dateText(g.purchased))
            if (g.expires != "") Sub("Kedaluwarsa " + dateText(g.expires))
            if (g.note.isNotBlank()) Txt(g.note)
        }
        GearLifecycle(g,h)
        Section("Perawatan", "Tambah catatan") { add = true }
        Panel {
            Pick("Status barang", g.condition, gearConditions) {
                db.save(g.copy(condition = gearConditions[it]))
            }
            care(g, h)?.let { Sub(it, color = warn) }
            Item("Terakhir dicek", g.checked.ifBlank { "Belum diperiksa" }, I.FactCheck)
            Action("Catat pemeriksaan hari ini", I.Check, alt = true) {
                db.save(
                    g.copy(
                        checked = today(),
                        service =
                            listOf(dateText(now()) + " • Diperiksa, " + g.condition) + g.service,
                    )
                )
            }
            g.service.forEach { Sub(it) }
        }
        if (h.isNotEmpty()) {
            Section("Riwayat penggunaan")
            h.forEach { x ->
                Item(
                    x.name,
                    dateText(x.started),
                    I.Hiking,
                    if (id in x.used) "Dipakai" else "Dibawa",
                ) {
                    v.push(Screen.REPORT, x.id)
                }
            }
        }
        Link("Hapus barang", bad) {
            v.ask(
                "Hapus barang?",
                "Riwayat perjalanan tetap tersimpan. Periksa kembali checklist setelah menghapus.",
            ) {
                db.change { it.copy(gear = it.gear.filterNot { old -> old.id == id }) }
                v.back()
            }
        }
    }
    if (add)
        AskText("Catatan perawatan", close = { add = false }) {
            db.save(g.copy(service = listOf(dateText(now()) + " • " + it) + g.service))
        }
}

@Composable
fun GearAnalytics() {
    val history = lib.history
    val all = lib.gear
    Page("Analisis peralatan") {
        Panel(bg = Deep) {
            Cap("Nilai inventaris", Lime)
            Txt(money(all.sumOf { it.price }), 26, white, bold)
            Sub("${all.size} barang • ${all.count{it.consumable}} stok habis pakai", color = white)
        }
        Note(
            "Persentase berasal dari pemakaian yang kamu tandai di jurnal. Alat keselamatan tetap perlu dibawa meski jarang digunakan."
        )
        CareSummary(true)
        Section("Frekuensi pemakaian")
        all.sortedByDescending { g -> history.count { g.id in it.used } }
            .forEach { g ->
                val trips = history.filter { it.packed.any { p -> p.id == g.id } }
                val n = trips.count { g.id in it.used }
                Panel {
                    Item(
                        g.name,
                        "Dipakai $n dari ${trips.size} perjalanan",
                        gearIcon(g.kind),
                        mass(g.weight),
                    )
                    if (trips.size >= 2 && n == 0) Sub("Belum tercatat dipakai. Tinjau fungsi dan kebutuhan cadangannya.",color=warn)
                    if (trips.isNotEmpty()) {
                        Gauge(n, trips.size)
                        Sub(
                            "${n*100/trips.size}% digunakan" +
                                if (n > 0 && g.price > 0)
                                    " • " + money(g.price / n) + " per penggunaan"
                                else ""
                        )
                        if (g.kind in economic && trips.size >= 3 && n * 2 < trips.size)
                            Sub("Tinjau kembali kebutuhan barang opsional ini.", color = warn)
                    }
                }
            }
    }
}
