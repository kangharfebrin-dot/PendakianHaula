package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*

@Composable
fun Home() {
    val v = hub
    val data = lib
    val db = repo
    val current = data.current
    val next = data.nextPlan(today())
    val h = data.history
    val recorder by db.recording.collectAsStateWithLifecycle()
    val pack =
        remember(data.gear, next, data.trails) {
            next?.let { packing(it, data.gear, data.trail(it.trail)?.points?.stats()) }
        }
    Page {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand()
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(pill).background(soft).clickable { v.push(Screen.FINDER) }
                .heightIn(min=44.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Ic(I.Search,accent,18)
                Txt("Cari fitur",12,accent,bold,lines=1)
            }
            Spacer(Modifier.width(7.dp))
            Glyph(I.Settings, "Pengaturan", card) { v.push(Screen.SETTINGS) }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 247.dp).clip(jumbo).background(Deep)) {
            Landscape(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(19.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                    Ic(I.CalendarToday, Deep, 14)
                    Txt(dateText(now(), "EEEE, d MMMM"), 12, Deep, bold)
                }
                Spacer(Modifier.height(89.dp))
                Cap(
                    if (current != null && !recorder) "Rekaman tersimpan"
                    else if (current?.paused == true) "Rekaman dijeda"
                    else if (current != null) "Rekaman berjalan"
                    else if (next != null) "Pendakian berikutnya" else "Halo, " + data.profile.name,
                    Lime,
                )
                Txt(
                    current?.name ?: next?.name ?: "Mau mendaki ke mana?",
                    22,
                    white,
                    FontWeight.ExtraBold,
                    lines = 2,
                    spacing = -.55f,
                )
                Spacer(Modifier.height(12.dp))
                when {
                    current != null ->
                        Action(
                            if (recorder) "Buka rekaman" else "Pulihkan rekaman",
                            I.MyLocation,
                            Modifier.wrapContentWidth(),
                            orange = true,
                        ) {
                            v.root(Screen.TRACK)
                        }
                    next != null && pack != null -> {
                        Row(
                            Modifier.fillMaxWidth().clickable { v.push(Screen.PLAN, next.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = tight) {
                                Sub(
                                    dateText(next.date) +
                                        "   •   ${pack.packed}/${pack.rows.size} dikemas",
                                    color = white,
                                )
                                Gauge(pack.packed, pack.rows.size, Lime, white.copy(.2f))
                            }
                            Spacer(Modifier.width(18.dp))
                            Glyph(I.ArrowForward, "Detail rencana", Clay, Deep) {
                                v.push(Screen.PLAN, next.id)
                            }
                        }
                    }
                    else ->
                        Action("Buat rencana", I.Add, Modifier.wrapContentWidth(), orange = true) {
                            v.push(Screen.EDIT_PLAN)
                        }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
            listOf(
                    Triple("Gunung", I.Landscape, Screen.PEAKS),
                    Triple("Rencana", I.EventNote, Screen.PLANS),
                    Triple("Impor GPX", I.FileUpload, Screen.ROUTES),
                    Triple("Jurnal", I.AutoStories, Screen.HISTORY),
                )
                .forEach { (label, icon, s) ->
                    Column(
                        Modifier.weight(1f)
                            .clip(round)
                            .clickable {
                                if (s == Screen.ROUTES) v.importRoute() else v.push(s)
                            }
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Mark(icon, sz=49)
                        Txt(label, 12, ink, bold, align = TextAlign.Center)
                    }
                }
        }
        HomeShortcuts()
        Panel {
            Item("Darurat", "Koordinat, identitas dan senter SOS", I.HealthAndSafety) { v.push(Screen.SAFETY) }
            Item("Alat lapangan", "Kompas, puncak, matahari dan sensor", I.Explore) { v.push(Screen.FIELD, at = v.mapCenter) }
            if ("E01" !in data.profile.shortcuts) Item("Jelajahi Bumi","Globe, citra gunung dan jalur GPX",I.Public) {v.push(Screen.EARTH_VIEW)}
            CareSummary()
        }
        val pending=data.plans.filter { !it.template && it.contactAt>0L && !it.contactDone }.sortedBy { it.contactAt }
        if (pending.isNotEmpty()) {
            Section("Memberi kabar")
            pending.take(3).forEach { plan->
                Panel {
                    Item(plan.name,"Buka kartu untuk kontak",I.ContactPhone) { v.push(Screen.PLAN,plan.id) }
                    ContactStatus(plan)
                }
            }
        }
        if (current!=null) {
            val live by db.live.collectAsStateWithLifecycle()
            Panel {
                Item(if (recorder) "Perjalanan sekarang" else "Periksa sebelum melanjutkan",
                    if (recorder) live.status+" • "+km(current.length)+" • "+clock(current.activeTime)
                    else "Lihat titik tersimpan dan salinan jejak",I.Navigation) { v.root(Screen.TRACK) }
                if (recorder && (live.offRoute || live.insight.recovering))
                    Item("Periksa arah","Posisi terakhir dan GPX",I.Explore) { v.push(Screen.ORIENT) }
            }
        } else h.maxByOrNull { it.end }?.takeIf { now()-it.end in 0..172800000L && (it.journal.isBlank() || it.rating==0) }?.let { last->
            Panel {
                Item("Setelah pendakian",last.name+" • lengkapi jurnal dan periksa stok",I.AutoStories) {
                    v.push(Screen.JOURNAL,last.id)
                }
            }
        }
        if (current == null && next != null && pack != null) {
            Section("Persiapan terdekat", "Checklist") { v.push(Screen.PACK, next.id) }
            PreparationCard(next, pack)
        }
        Section("Jejak saya", "Statistik") { v.push(Screen.STATS) }
        Panel(click = { v.push(Screen.STATS) }) {
            Metrics(
                "Pendakian" to h.size.toString(),
                "Jarak" to km(h.sumOf { it.length }),
                "Total naik" to meters(h.sumOf { it.up }),
            )
        }
        if (current != null || data.future.isNotEmpty()) {
            Item("Semua rencana", "${data.future.size} rencana terbuka", I.CalendarMonth) {
                v.push(Screen.PLANS)
            }
        }
        if (h.isEmpty()) {
            Section(if (next == null) "Persiapan" else "Peralatan dan jalur")
            Panel {
                val n = data.gear.count { it.state(today()) == "Siap" }
                Item(
                    if (data.gear.isEmpty()) "Isi inventaris pribadi" else "Peralatan saya",
                    if (data.gear.isEmpty()) "Cocokkan barang dengan checklist otomatis"
                    else "$n dari ${data.gear.size} barang siap",
                    I.Backpack,
                ) {
                    v.root(Screen.GEAR)
                }
                Line()
                Item("Koleksi jalur", "${data.trails.size} berkas GPX tersimpan", I.Route) {
                    v.push(Screen.ROUTES)
                }
            }
        } else {
            Section("Terakhir didaki", "Semua") { v.push(Screen.HISTORY) }
            h.take(2).forEach { HistoryCard(it) }
            if (data.profile.backup == 0L || now() - data.profile.backup > 30L * 86400000)
                Item("Cadangkan data", "Salin riwayat ke penyimpanan lain", I.Save) {
                    v.push(Screen.BACKUP)
                }
        }
    }
}

@Composable
fun PeaksPage() {
    val v = hub
    val all by repo.peaks.collectAsStateWithLifecycle()
    val data = lib
    var text by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableIntStateOf(if (v.dest.tool=="B05") 2 else 0) }
    val visited =
        remember(data.hikes) { data.history.filter { it.reached }.map { it.peakKey }.toSet() }
    val query=text.trim()
    val saved=data.profile.saved
    val choice=filter
    var pending by remember { mutableStateOf(false) }
    // A long regional search must not run on the UI thread for every key.
    val peaks by produceState<List<Peak>>(emptyList(), all, query, choice, saved, visited, mode) {
        if (mode!=0) return@produceState
        pending=true
        try {
            value=if (choice==0 && query.isBlank()) all else withContext(Dispatchers.Default) {
                all.filter { p ->
                    p.matches(query) && when (choice) {
                        1 -> p.key in saved
                        2 -> p.key in visited
                        else -> true
                    }
                }
            }
        } finally { pending=false }
    }
    Column(Modifier.fillMaxSize()) {
        Top("Jelajah Indonesia")
        Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = gap) {
            Choices(listOf("Gunung", "Pos & lokasi", "Koordinat"), mode) { mode = it }
            if (mode == 1) {
                FindPlaces()
                return@Column
            }
            if (mode == 2) {
                Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState())
                    .padding(bottom=20.dp),verticalArrangement=gap) { FindCoordinates() }
                return@Column
            }
            Field("Cari gunung, wilayah atau jalur", text) { text = it }
            Choices(listOf("Semua (${all.size})", "Ingin didaki", "Pernah dicapai"), filter) {
                filter = it
            }
            if (pending || all.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Sub(if (query.isNotBlank() || filter!=0) "${peaks.size} hasil • Cek kondisi sebelum berangkat."
                else "Cek izin dan kondisi terkini sebelum berangkat.")
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (peaks.isEmpty() && !pending && all.isNotEmpty())
                    item {
                        Note(
                            "Belum ada hasil. Kamu tetap bisa membuat rencana dengan nama tujuan sendiri."
                        )
                    }
                items(peaks, key={it.key}) { p ->
                    Panel(pad = 10) {
                        Item(
                            p.name,
                            p.region + if (p.access != "") " • " + p.access else "",
                            if (p.key in data.profile.saved) I.Bookmark else I.Landscape,
                            meters(p.referenceHeight ?: p.at.ele),
                        ) {
                            v.push(Screen.PEAK, p.key)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PeakPage(key: String) {
    val v = hub
    val db = repo
    val all by db.peaks.collectAsStateWithLifecycle()
    val p = all.firstOrNull { it.key == key } ?: return
    val saved = key in lib.profile.saved
    val height by produceState(p.at.ele, key) {
        if (p.at.ele == null) value = withContext(Dispatchers.IO) { db.terrain?.elevation(p.at) }
    }
    Page(
        "Tujuan",
        action = {
            Glyph(if (saved) I.Bookmark else I.BookmarkBorder, "Simpan gunung", card) {
                db.editProfile { it.copy(saved = if (saved) it.saved - key else it.saved + key) }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(206.dp).clip(round)) {
            Landscape(Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Cap(p.region, Lime)
                Txt(p.name, 23, white, FontWeight.ExtraBold)
            }
        }
        Panel {
            if(p.referenceHeight!=null) {
                Metrics("Rujukan puncak" to meters(p.referenceHeight),"Est. medan" to meters(height))
                Sub("Koordinat peta • "+coords(p.at))
                Sub("Ketinggian rujukan berlaku di puncak. Estimasi medan merata-ratakan area sekitar dan bisa berbeda dari GPS.")
            } else Metrics((if (p.at.ele == null) "Est. medan" else "Elevasi peta") to meters(height), "Koordinat" to coords(p.at))
            if (p.access != "") Item("Referensi jalur", p.access, I.Route)
            if (p.notes != "") Sub(p.notes)
        }
        Action("Rencanakan pendakian", I.Add) { v.push(Screen.EDIT_PLAN, extra = "peak:" + p.key) }
        Action("Lihat di peta", I.Map, alt = true) { v.push(Screen.MAP, extra = p.name, at = p.at) }
        Action("Lihat di Bumi",I.Public,alt=true) {v.push(Screen.EARTH_VIEW,extra="dekat",at=p.at)}
        Action("Tinjau medan 3D", I.Terrain, alt = true) {
            v.push(Screen.TERRAIN, extra = p.name, at = p.at)
        }
        MountainGuide(p)
        SunPanel(p.at)
        NearbyList(p)
        SourcePanel(Plan(p.name))
        Note(
            "Titik ini menandai lokasi pada peta. Akses, izin dan jalur aman harus dikonfirmasi ke pengelola.",
            true,
        )
        lib.history.filter { it.peakKey == key }.forEach { HistoryCard(it) }
    }
}

@Composable
fun SourcePanel(plan: Plan) {
    val ref = plan.reference() ?: generalRule
    Panel {
        Cap("Rujukan checklist")
        Txt(ref.label, 15, ink, bold)
        Sub(ref.notice)
        Sub("Diperiksa 23 Des 2026 • Ketentuan dapat berubah.")
        androidx.compose.foundation.text.selection.SelectionContainer { Sub(ref.url) }
    }
}
