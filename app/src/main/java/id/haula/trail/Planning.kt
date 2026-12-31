package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.serialization.*

@Composable
inline fun <reified T : Any> draftState(crossinline initial: () -> T): MutableState<T> {
    val saver =
        Saver<MutableState<T>, String>(
            save = { codec.encodeToString(it.value) },
            restore = { mutableStateOf(codec.decodeFromString<T>(it)) },
        )
    return rememberSaveable(saver = saver) { mutableStateOf(initial()) }
}

@Composable
fun Plans() {
    val v = hub
    val db = repo
    val data = lib
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val plans =
        when (tab) {
            1 -> data.plans.filter { it.template }
            2 -> data.plans.filter { it.closed }
            else -> data.future.sortedBy { it.lastDate < today() }
        }
    Page(
        "Rencana",
        action = { Glyph(I.Add, "Rencana baru", Clay, Deep) { v.push(Screen.EDIT_PLAN) } },
    ) {
        Choices(listOf("Terbuka", "Templat", "Selesai"), tab) { tab = it }
        if (tab==0) OverduePlans(plans.filter { it.lastDate<today() })
        if (plans.isEmpty())
            Empty(
                when (tab) {
                    1 -> "Paket bawaan favorit"
                    2 -> "Belum ada arsip"
                    else -> "Rencanakan perjalanan"
                },
                when (tab) {
                    1 -> "Simpan rencana sebagai templat untuk memakai susunan barang yang sama."
                    2 -> "Rencana yang sudah kamu selesaikan akan muncul di sini."
                    else -> "Pilih tujuan atau tulis sendiri. GPX bisa ditambahkan nanti."
                },
                I.CalendarMonth,
                if (tab == 2) "" else "Buat rencana",
            ) {
                v.push(Screen.EDIT_PLAN)
            }
        plans.forEach { p ->
            val pack =
                remember(p, data.gear, data.trails) {
                    packing(p, data.gear, data.trail(p.trail)?.points?.stats())
                }
            Panel(click = { v.push(Screen.PLAN, p.id) }) {
                Item(
                    p.name,
                    (if (!p.template) dateText(p.date) + " • " else "") +
                        "${p.days} hari • ${p.people} orang",
                    I.Landscape,
                    mass(pack.weight),
                )
                if (!p.template) {
                    Gauge(pack.packed, pack.rows.size)
                    Sub(
                        "${pack.ready} siap • ${pack.packed} dari ${pack.rows.size} dikemas / dikonfirmasi"
                    )
                } else
                    Action("Pakai templat", I.ContentCopy, alt = true) {
                        v.push(Screen.EDIT_PLAN, extra = "copy:" + p.id)
                    }
            }
        }
        if (tab == 1) {
            Section("Pilihan cepat")
            listOf("Tektok", "Tektok saat hujan", "Kemah 2H1M", "Kemah 3H2M", "Kemah beregu")
                .forEachIndexed { i, s ->
                    Item(s, "Sesuaikan tujuan dan tanggal", if (i < 2) I.WbSunny else I.Cabin) {
                        v.push(Screen.EDIT_PLAN, extra = "preset:$i")
                    }
                }
        }
    }
}

@Composable
fun PlanEditor(d: Destination) {
    val db = repo
    val v = hub
    val data = lib
    val peaks by db.peaks.collectAsStateWithLifecycle()
    val peak = peaks.firstOrNull { "peak:" + it.key == d.extra }
    val old = data.plan(d.id)
    val trail = data.trail(d.extra.removePrefix("trail:"))
    val template = data.plan(d.extra.removePrefix("copy:"))
    val preset = d.extra.substringAfter("preset:").toIntOrNull()
    var p by draftState {
        old
            ?: d.proposal
            ?: template?.duplicate(false)
            ?: Plan(
                peak?.name ?: trail?.name ?: "",
                trail = trail?.id.orEmpty(),
                peakKey = peak?.key.orEmpty(),
                days =
                    when (preset) {
                        3 -> 3
                        2,
                        4 -> 2
                        else -> 1
                    },
                camp = (preset ?: 0) > 1,
                people = if (preset == 4) 4 else 1,
                rain = preset == 1,
            )
    }
    var days by rememberSaveable { mutableStateOf(p.days.toString()) }
    var people by rememberSaveable { mutableStateOf(p.people.toString()) }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = peaks.firstOrNull { it.key == p.peakKey }
    Page(if (old == null) "Rencana baru" else "Edit rencana") {
        Panel {
            Cap("Tujuan")
            Field("Nama pendakian", p.name, hint = "Gunung atau tujuan lain") {
                p = p.copy(name = it)
            }
            Item("Cari dari daftar gunung", selected?.name ?: "Opsional", I.Landscape) {
                search = !search
            }
            if (search) {
                Field("Cari gunung", query) { query = it }
                peaks
                    .filter { (it.name + " " + it.region).contains(query, true) }
                    .take(8)
                    .forEach { q ->
                        Item(q.name, q.region) {
                            p = p.copy(name = q.name, peakKey = q.key, access = "")
                            search = false
                        }
                    }
            }
            if (selected != null) {
                if (selected.access.isNotBlank()) Sub("Referensi • " + selected.access)
                Link("Lepas gunung") { p = p.copy(peakKey = "") }
            }
            Field("Via / basecamp", p.access) { p = p.copy(access = it) }
            val routes = data.trails.filter { it.points.size >= 2 }
            if (routes.isNotEmpty())
                Pick(
                    "Jalur GPX",
                    data.trail(p.trail)?.name ?: "Tanpa GPX",
                    listOf("Tanpa GPX") + routes.map { it.name },
                ) {
                    p = p.primary(routes.getOrNull(it - 1)?.id.orEmpty())
                }
            else Sub("Belum ada GPX. Kamu bisa mengimpor jalur di detail rencana.")
        }
        Panel {
            Cap("Perjalanan")
            if (!p.template) DateField("Berangkat", p.date) { p = p.copy(date = it) }
            Row(horizontalArrangement = gap) {
                Field("Durasi (hari)", days, Modifier.weight(1f), number = true) { days = it }
                Field("Jumlah orang", people, Modifier.weight(1f), number = true) { people = it }
            }
            Choices(listOf("Tanpa kemah", "Berkemah"), if (p.camp) 1 else 0) {
                p = p.copy(camp = it == 1)
            }
            SwitchRow("Potensi hujan", p.rain) { p = p.copy(rain = it) }
            SwitchRow("Kondisi dingin", p.cold) { p = p.copy(cold = it) }
            SwitchRow("Berjalan malam", p.night) { p = p.copy(night = it) }
            Field("Prakiraan cuaca dari pengecekanmu", p.weather) { p = p.copy(weather = it) }
            Field("Jadwal, pos dan batas waktu kembali", p.schedule, multi = true) {
                p = p.copy(schedule = it)
            }
            Field("Target waktu aktif (menit)", p.plannedMinutes.input(),number=true,hint="Opsional, termasuk istirahat aktif") {
                if (it.isBlank() || it.toLongOrNull()?.let { n->n in 0L..525600L }==true) p=p.copy(plannedMinutes=it.toLongOrNull() ?: 0)
            }
            Field("Kontak darurat", p.emergency, hint = data.profile.emergency) {
                p = p.copy(emergency = it)
            }
            Field("Catatan", p.notes, multi = true) { p = p.copy(notes = it) }
        }
        Action("Simpan rencana", I.Check, enabled = p.name.isNotBlank()) {
            val n = days.toIntOrNull() ?: 0
            val k = people.toIntOrNull() ?: 0
            if (n !in 1..365 || k !in 1..999) v.message = "Periksa jumlah hari dan peserta"
            else {
                val rule =
                    if (old != null && old.placeKey() == p.placeKey()) p.localRule
                    else data.profile.localRules[p.placeKey()]
                val detected = matchRule(selected?.name.orEmpty())
                val saved =
                    p.copy(
                        name = p.name.trim(),
                        days = n,
                        people = k,
                        localRule = rule,
                        manager =
                            if (old != null && old.peakKey == p.peakKey) p.manager
                            else detected?.label.orEmpty(),
                    )
                db.save(saved)
                if (old == null) v.replace(Screen.PLAN, p.id) else v.back()
            }
        }
    }
}

@Composable
fun PlanPage(id: String, checksFirst: Boolean = false) {
    val data = lib
    val p = data.plan(id) ?: return
    val v = hub
    val db = repo
    val trail = data.trail(p.trail)
    val stats = remember(trail) { trail?.points?.stats() }
    val kit = remember(p, data.gear, stats) { packing(p, data.gear, stats) }
    var duplicate by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(checksFirst) }
    var add by remember { mutableStateOf(false) }
    val checks: @Composable () -> Unit = {
        Section("Sebelum berangkat", if (more) "Tutup" else "Periksa") { more = !more }
        Panel {
            val tasks = (preChecks + p.reminders).distinct()
            val n = tasks.count { it in p.prep }
            Gauge(n, tasks.size)
            Sub("$n dari ${tasks.size} persiapan selesai")
            if (more) {
                tasks.forEach { t ->
                    CheckRow(t, t in p.prep) { on ->
                        db.save(p.copy(prep = if (on) p.prep + t else p.prep - t))
                    }
                }
                Link("Tambah pengingat") { add = true }
            }
        }
    }
    Page(
        if (p.template) "Templat" else "Detail rencana",
        action = { Glyph(I.Edit, "Edit rencana", card) { v.push(Screen.EDIT_PLAN, id) } },
    ) {
        Panel(bg = Deep, pad = 19) {
            Cap(if (p.template) "Templat bawaan" else dateText(p.date), Lime)
            Txt(p.name, 23, white, FontWeight.ExtraBold)
            Sub(
                listOf(
                        p.access,
                        if (p.camp) "Kemah" else "Tanpa kemah",
                        "${p.days} hari",
                        "${p.people} orang",
                    )
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                color = white,
            )
            if (!p.template && !p.closed)
                Action("Siapkan rekaman", I.Navigation, orange = true) {
                    if (db.data.current == null) v.push(Screen.PREP, id) else v.root(Screen.TRACK)
                }
            else
                Action("Buat perjalanan baru", I.ContentCopy, orange = true) {
                    v.push(Screen.EDIT_PLAN, extra = "copy:$id")
                }
        }
        if (!p.template && v.dest.tool in listOf("N03","S07")) ContactPanel(p,trail)
        if (!p.template && !p.closed && v.dest.tool=="E07") Departure(p,trail,kit)
        if (checksFirst) checks()
        Panel {
            Item(
                "Checklist otomatis",
                "${kit.packed} dari ${kit.rows.size} dikemas / dikonfirmasi",
                I.Checklist,
                mass(kit.weight),
            ) {
                v.push(Screen.PACK, id)
            }
            Gauge(kit.packed, kit.rows.size)
            if (kit.rows.size>kit.ready) {
                Item("${kit.rows.size-kit.ready} perlu perhatian","${kit.ready} siap • Buka daftar yang kurang",I.Warning) {
                    v.push(Screen.PACK,id,"missing")
                }
            } else Sub("${kit.ready} siap • 0 perlu perhatian")
        }
        Panel {
            if (trail == null)
                Item("Impor jalur GPX", "Opsional untuk rekaman bebas", I.FileUpload) {
                    v.importRoute(id)
                }
            else
                Item(
                    trail.name,
                    km(stats!!.distance) + " • " + meters(stats.up) + " naik",
                    I.Route,
                ) {
                    v.push(Screen.ROUTE, trail.id)
                }
            if(trail!=null && trail.points.size>1)
                OrbitLink("Tinjau di Bumi",trail.id,trail.points,true)
            if (data.trails.isNotEmpty()) {
                val routes = data.trails.filter { it.points.size >= 2 }
                Pick(
                    "Jalur referensi",
                    trail?.name ?: "Tanpa jalur",
                    listOf("Tanpa jalur") + routes.map { it.name },
                ) {
                    db.save(p.primary(routes.getOrNull(it - 1)?.id.orEmpty()))
                }
            }
            ExitPicker(p) {db.save(it)}
            Line()
            Item("Logistik & menu", "${p.meals.size} catatan", I.Restaurant) {
                v.push(Screen.FOOD, id)
            }
            Item(
                "Pengeluaran",
                if (p.budget > 0) "Target " + money(p.budget) else "Biaya pribadi dan regu",
                I.AccountBalanceWallet,
                money(p.totalCost),
            ) {
                v.push(Screen.COSTS, id)
            }
        }
        if (!checksFirst) checks()
        if (!p.template && !p.closed && v.dest.tool!="E07") Departure(p,trail,kit)
        if (
            p.schedule.isNotBlank() ||
                p.weather.isNotBlank() ||
                p.notes.isNotBlank() ||
                p.emergency.isNotBlank() ||
                data.profile.emergency != ""
        ) {
            Panel {
                if (p.schedule != "") {
                    Cap("Jadwal")
                    Txt(p.schedule)
                }
                if (p.weather != "") Item("Cuaca", p.weather, I.WbCloudy)
                if (p.notes != "") Txt(p.notes)
                Item(
                    "Kontak darurat",
                    p.emergency.ifBlank { data.profile.emergency },
                    I.ContactPhone,
                )
            }
        }
        if (!p.template && v.dest.tool !in listOf("N03","S07")) ContactPanel(p,trail)
        SourcePanel(p)
        RuleEditor(p)
        if (!p.template)
            Action("Simpan sebagai templat", I.CopyAll, alt = true) { duplicate = true }
        if (!p.template && data.current?.plan != p.id)
            Link(if (p.closed) "Buka lagi" else "Arsipkan rencana") {
                db.save(p.copy(closed = !p.closed))
                v.back()
            }
        if (data.current?.plan != id)
            Link("Hapus " + if (p.template) "templat" else "rencana", bad) {
                v.ask(
                    "Hapus rencana?",
                    "Termasuk checklist, menu dan biaya untuk rencana ini. Rekaman GPS tetap tersedia.",
                ) {
                    db.change { l -> l.copy(plans = l.plans.filterNot { it.id == id }) }
                    v.back()
                }
            }
    }
    if (duplicate)
        AskText("Nama templat", p.name, { duplicate = false }) {
            db.save(p.duplicate(true, it))
            v.message = "Templat disimpan"
        }
    if (add)
        AskText("Pengingat", close = { add = false }) {
            db.save(p.copy(reminders = (p.reminders + it).distinct()))
            more = true
        }
}
