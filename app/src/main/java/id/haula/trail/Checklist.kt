package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun PackPage(id: String, initial: String = "") {
    val db = repo
    val v = hub
    val data = lib
    val p = data.plan(id) ?: return
    val route = data.trail(p.trail)
    val stats = remember(route) { route?.points?.stats() }
    val kit = remember(p, data.gear, stats) { packing(p, data.gear, stats) }
    var filter by rememberSaveable(id) { mutableIntStateOf(if (initial == "missing") 1 else 0) }
    var guided by rememberSaveable(id) { mutableStateOf(initial == "guide") }
    var order by rememberSaveable(id) { mutableIntStateOf(0) }
    var sortMenu by remember { mutableStateOf(false) }
    if (guided) {
        PackSteps(p, kit) { guided = false }
        return
    }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var detail by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown =
        kit.rows.filter { r ->
            r.matches(query) &&
                when (filter) {
                    1 -> !r.ready
                    2 -> !r.packed
                    3 -> r.group || r.external
                    4 -> r.packed
                    else -> true
                }
        }.sortedFor(PackOrder.entries[order])
    val extra =
        (gearKinds + data.gear.map { it.kind }).distinct().sorted().filterNot { k ->
            kit.rows.any { it.key == k }
        }
    Column(Modifier.fillMaxSize()) {
        Top("Checklist") { Glyph(I.Backpack, "Analisis beban", card) { detail = !detail } }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            item {
                Panel(bg = Deep, pad = 18) {
                    Txt(p.name, 18, white, bold)
                    Metrics(
                        "Siap" to "${kit.ready}/${kit.rows.size}",
                        "Dikemas¹" to "${kit.packed}/${kit.rows.size}",
                        "Berat tas" to mass(kit.weight),
                        fg = white,
                        dim = white.copy(.85f),
                    )
                    Gauge(kit.packed, kit.rows.size, Lime, white.copy(.18f))
                    Sub("Berat dikemas " + mass(kit.packedWeight) +
                        if (kit.unknown) " • sebagian berat belum diketahui" else "", color = white)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min=48.dp).clickable { detail = !detail },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Sub(
                            if (detail) "Sembunyikan rincian" else "Analisis beban dan kapasitas",
                            Modifier.weight(1f),
                            white,
                        )
                        Ic(if (detail) I.KeyboardArrowUp else I.KeyboardArrowDown, Lime)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Action("Mode kemas", I.Checklist, Modifier.weight(1f)) { guided = true }
                    Action("Simulasi tas", I.Backpack, Modifier.weight(1f), alt = true) { v.push(Screen.LOADOUT,p.id) }
                }
            }
            item { KitReview(p,kit) }
            if (detail)
                item {
                    val profile = data.profile
                    Panel {
                        Metrics(
                            "Barang dasar" to mass(kit.base),
                            "Habis pakai" to mass(kit.weight - kit.base),
                            "Dikenakan" to mass(kit.worn),
                        )
                        if (kit.unknown)
                            Sub(
                                "Berat sementara. Sebagian barang belum dipilih atau ditimbang.",
                                color = warn,
                            )
                        if (profile.packLimit > 0) {
                            Sub(
                                "Target pribadi • " +
                                    mass(kit.weight) +
                                    " / " +
                                    num(profile.packLimit) +
                                    " kg"
                            )
                            Gauge(
                                kit.weight,
                                profile.packLimit * 1000,
                                if (kit.weight > profile.packLimit * 1000) bad else accent,
                            )
                        }
                        if (profile.weight > 0)
                            Sub(num(kit.weight / profile.weight / 10, 1) + "% dari berat badan")
                        Sub(
                            "Estimasi volume • " +
                                num(kit.volume, 1) +
                                " L / " +
                                if (kit.capacity > 0) num(kit.capacity) + " L"
                                else "kapasitas belum diisi"
                        )
                        Gauge(
                            kit.volume,
                            kit.capacity,
                            if (kit.capacity > 0 && kit.volume > kit.capacity) bad else accent,
                        )
                        if (kit.volumeIncomplete)
                            Sub("Beberapa volume barang belum diketahui.", color = warn)
                        kit.rows
                            .filter { it.item != null && !it.external && !it.choice.worn }
                            .sortedByDescending { it.grams }
                            .take(5)
                            .forEach { r ->
                                val light =
                                    data.gear
                                        .filter {
                                            it.kind == r.key &&
                                                it.state(p.lastDate) == "Siap" &&
                                                it.stock >= r.choice.quantity &&
                                                it.unit == r.item?.unit &&
                                                it.weight > 0 &&
                                                (r.key != "Carrier" || it.capacity >= kit.volume)
                                        }
                                        .minByOrNull { it.weight }
                                val save =
                                    r.grams -
                                        (light?.weight ?: Double.MAX_VALUE) * r.choice.quantity
                                Item(
                                    r.label,
                                    if (light != null && save > 0)
                                        "Alternatif ${light.name} • hemat " + mass(save)
                                    else r.key,
                                    gearIcon(r.key),
                                    mass(r.grams),
                                ) {
                                    v.push(Screen.KIT, id, r.key)
                                }
                            }
                    }
                }
            item {
                Column(verticalArrangement = gap) {
                    Sub(
                        "¹ Termasuk barang yang dikenakan dan titipan terkonfirmasi. Ketuk baris untuk mengatur jumlah dan penanggung jawab."
                    )
                    Choices(
                        listOf(
                            "Semua",
                            "Kurang (${kit.rows.size-kit.ready})",
                            "Belum dikemas",
                            "Regu",
                            "Selesai",
                        ),
                        filter,
                    ) {
                        filter = it
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                        Sub("${shown.size} dari ${kit.rows.size} barang", Modifier.weight(1f))
                        Box {
                            TextButton({ sortMenu = true }) {
                                Ic(Icons.AutoMirrored.Outlined.Sort, accent, 18)
                                Spacer(Modifier.width(5.dp))
                                Txt(PackOrder.entries[order].label, 12, accent, bold)
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                PackOrder.entries.forEachIndexed { i, choice ->
                                    DropdownMenuItem(
                                        text = { Txt(choice.label,14,if (i == order) accent else ink) },
                                        trailingIcon = { if (order == i) Ic(I.Check, accent) },
                                        onClick = { order = i; sortMenu = false }
                                    )
                                }
                            }
                        }
                    }
                    Field("Cari barang", query, hint = "Nama, merek, lokasi tas atau pemilik") { query = it }
                    if (kit.packed < kit.rows.size)
                        Link("Salin daftar yang belum dikemas") {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(kit.outstanding(p.name)))
                            v.message = "Daftar disalin"
                        }
                }
            }
            if (shown.isEmpty()) item {
                Panel {
                    Sub(if (filter == 1 && kit.ready == kit.rows.size) "Semua barang sudah siap."
                        else "Tidak ada barang yang cocok.")
                    Link("Tampilkan semua") { filter = 0; query = "" }
                }
            }
            items(shown, key = { it.key }) { r ->
                val c = r.choice
                Row(
                    Modifier.fillMaxWidth()
                        .clip(round)
                        .background(card)
                        .clickable { v.push(Screen.KIT, id, r.key) }
                        .padding(start = 13.dp, end = 5.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Mark(
                        if (r.packed) I.DoneAll else gearIcon(r.key),
                        if (r.packed) Lime else soft,
                        if (r.packed) Deep else accent,
                        39,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(r.key, 14, ink, bold)
                        if (order == PackOrder.ZONE.ordinal) Sub(r.location(), color = accent)
                        if (order == PackOrder.WEIGHT.ordinal && r.grams > 0) Sub(mass(r.grams), color = accent)
                        Sub(
                            if (r.external) "Dibawa " + c.owner
                            else if (r.item != null)
                                "${r.label} • ${num(c.quantity)} ${r.item.unit}"
                            else c.action.ifBlank { r.label }
                        )
                        Txt(
                            (if (r.ready && c.worn) "Dikenakan" else r.state) + " • " + r.priority,
                            12,
                            if (r.ready) accent else warn,
                            bold,
                        )
                    }
                    if (r.ready || r.external)
                        Checkbox(
                            r.packed,
                            { on ->
                                p.packChange(r,on)?.let { db.applyPack(it) }
                            },
                            modifier=Modifier.size(if (data.profile.field.gloves) 58.dp else 48.dp)
                                .semantics { contentDescription="Dikemas • "+r.key },
                        )
                    else Box(Modifier.padding(10.dp)) { Ic(I.ChevronRight, muted, 20) }
                }
            }
            item {
                Panel {
                    if (extra.isNotEmpty())
                        Pick("Kategori tambahan", "Tambah ke daftar", extra) {
                            db.save(p.copy(extra = p.extra + extra[it]))
                            filter = 0
                            query = ""
                        }
                    Action("Simpan sebagai templat", I.LibraryAdd, alt = true) {
                        db.save(p.duplicate(true, p.name + " • templat"))
                        v.message = "Templat disimpan"
                    }
                    if (kit.packed > 0)
                        Link("Kosongkan centang kemas", bad) {
                            v.ask(
                                "Ulangi pengepakan?",
                                "Pilihan barang tetap disimpan.",
                                "Kosongkan",
                            ) {
                                db.save(
                                    p.copy(
                                        choices =
                                            p.choices.mapValues {
                                                it.value.copy(packed = false, confirmed = false)
                                            }
                                    )
                                )
                            }
                        }
                }
            }
        }
    }
}

@Composable
fun KitRowEditor(id: String, key: String) {
    val data = lib
    val db = repo
    val v = hub
    val p = data.plan(id) ?: return
    val route = data.trail(p.trail)
    val stats = remember(route) { route?.points?.stats() }
    val r =
        remember(data.gear, p, stats) { packing(p, data.gear, stats).rows.find { it.key == key } }
            ?: return
    var c by draftState { r.choice }
    val all = data.gear.filter { it.kind == key }
    var qty by rememberSaveable { mutableStateOf(num(c.quantity, 4)) }
    val automatic = remember(data.gear, p, key, stats) {
        if (r.choice.gear.isBlank()) r.item
        else packing(p.copy(choices = p.choices + (key to r.choice.copy(gear = ""))),
            data.gear, stats).rows.first { it.key == key }.item
    }
    val item = if (c.gear == "") automatic else all.firstOrNull { it.id == c.gear }
    val actions = listOf("Belum dipilih", "Beli", "Pinjam", "Sewa", "Perbaiki", "Periksa kembali")
    Page(key) {
        Tag(r.priority)
        Panel {
            if (all.isEmpty()) Note("Inventaris belum berisi $key.")
            else {
                Pick(
                    "Gunakan barang",
                    if (c.gear == "") "Otomatis" else item?.name ?: "Pilih ulang",
                    listOf("Otomatis") +
                        all.map {
                            "${it.name} • ${mass(it.weight)} / ${it.unit} • ${it.state(p.lastDate)}"
                        },
                ) {
                    val next = all.getOrNull(it - 1) ?: automatic
                    if (item != null && next != null && item.unit != next.unit) {
                        qty = convertAmount(qty.dec(), item.unit, next.unit)?.let { n -> num(n, 4) }.orEmpty()
                    }
                    c =
                        c.copy(
                            gear = all.getOrNull(it - 1)?.id.orEmpty(),
                            owner = "",
                            confirmed = false,
                        )
                }
                if (item != null) {
                    Item(
                        item.name,
                        "Stok ${num(item.stock)} ${item.unit} • ${item.state(maxOf(today(),p.lastDate))}",
                        gearIcon(key),
                        mass(item.weight * qty.dec()),
                    ) {
                        v.push(Screen.GEAR_ITEM, item.id)
                    }
                    Field("Kebutuhan (${item.unit})", qty, number = true) { qty = it }
                    if (r.minimum > 0) Note("Periksa jumlah minimum di rujukan pengelola.")
                    if (key != "Carrier")
                        SwitchRow("Dikenakan di badan", c.worn, "Dikeluarkan dari berat tas") {
                            c = c.copy(worn = it)
                        }
                }
            }
            Action("Tambah $key ke inventaris", I.Add, alt = true) {
                v.push(Screen.GEAR_FORM, extra = key)
            }
            Pick("Jika belum tersedia", c.action.ifBlank { actions.first() }, actions) {
                c = c.copy(action = actions[it].takeUnless { it == actions.first() }.orEmpty())
            }
        }
        if (r.group || c.owner != "")
            Panel {
                Cap("Pembagian barang regu")
                Field("Dibawa oleh (kosong jika sendiri)", c.owner) {
                    c = c.copy(owner = it, confirmed = false)
                }
                if (c.owner.isNotBlank()) {
                    var external by rememberSaveable {mutableStateOf(c.externalGrams.input())}
                    Field("Berat untuk rekan (gram)",external,number=true) { external=it; c=c.copy(externalGrams=it.dec(),confirmed=false) }
                }
                if (c.owner != "")
                    CheckRow("Sudah dikonfirmasi oleh teman", c.confirmed) {
                        c = c.copy(confirmed = it)
                    }
            }
        Action("Simpan pilihan", I.Check) {
            if (qty.dec() <= 0 || (item != null && !item.consumable && qty.dec() % 1.0 != 0.0))
                v.message = "Periksa jumlah kebutuhan"
            else {
                val next =
                    c.copy(
                        quantity = qty.dec(),
                        unit = item?.unit.orEmpty(),
                        owner = c.owner.trim(),
                        packed = false,
                        packedState = "",
                    )
                db.save(p.copy(choices = p.choices + (key to next)))
                v.back()
            }
        }
        if (key in p.extra)
            Link("Hapus tambahan", bad) {
                db.save(p.copy(extra = p.extra - key, choices = p.choices - key))
                v.back()
            }
        if (key in p.choices)
            Link("Kembalikan pilihan otomatis") {
                db.save(p.copy(choices = p.choices - key))
                v.back()
            }
    }
}
