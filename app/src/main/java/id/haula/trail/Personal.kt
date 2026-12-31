package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.*

@Composable
fun Personal() {
    val v = hub
    val p = lib.profile
    val history = lib.history
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title("Saya", Modifier.weight(1f))
            Glyph(I.Search,"Cari fitur",soft) { v.push(Screen.FINDER) }
            Spacer(Modifier.width(6.dp))
            Glyph(I.Settings, "Pengaturan", card) { v.push(Screen.SETTINGS) }
        }
        Panel(bg = Deep, pad = 19, click = { v.push(Screen.SETTINGS) }) {
            Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).background(Lime, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(p.name.take(1).uppercase(), 24, Deep, bold)
                }
                Column(Modifier.weight(1f)) {
                    Txt(p.name, 21, white, FontWeight.ExtraBold)
                    Sub("Profil lokal • tanpa akun", color = white.copy(.8f))
                }
                Ic(I.Edit, white)
            }
            Metrics(
                "Pendakian" to history.size.toString(),
                "Tertinggi" to meters(history.mapNotNull { it.top }.maxOrNull()),
                "Jarak" to km(history.sumOf { it.length }),
                fg = white,
                dim = white.copy(.85f),
            )
        }
        Panel {
            Item("Mode lapangan","Navigasi, kontrol, warna dan daya",I.Tune) { v.push(Screen.FIELD_OPTIONS) }
            Item("Riwayat & jurnal", "Rekaman dan evaluasi", I.AutoStories) {
                v.push(Screen.HISTORY)
            }
            Item("Statistik pribadi", "Pencapaian dan kalender", I.BarChart) {
                v.push(Screen.STATS)
            }
            Item("Rencana & templat", "Checklist, menu dan pengeluaran", I.EventNote) {
                v.push(Screen.PLANS)
            }
            Item("Koleksi GPX", "${lib.trails.size} jalur", I.Route) { v.push(Screen.ROUTES) }
            Item("Penanda pribadi", "${lib.pins.size} lokasi", I.Place) { v.push(Screen.PINS) }
        }
        Panel {
            Item("Darurat & identitas", "Posisi, senter dan catatan medis", I.HealthAndSafety) { v.push(Screen.SAFETY) }
            Item("Pengingat perjalanan", "Pengingat suara dan GPS adaptif", I.Notifications) { v.push(Screen.ALERTS) }
            Item("Cadangan lokal", "Simpan dan pulihkan", I.Save) { v.push(Screen.BACKUP) }
            Item("Alat lapangan", "Arah, puncak sekitar, cahaya dan sensor", I.Explore) { v.push(Screen.FIELD, at = v.mapCenter) }
            Item("Diagnostik perangkat", "GPS, kelancaran peta dan sensor", I.Sensors) {
                v.push(Screen.DEVICE)
            }
            Item("Tentang Haula", "Versi, data peta dan lisensi", I.Info) { v.push(Screen.ABOUT) }
        }
    }
}

@Composable
fun Settings() {
    val v = hub
    val db = repo
    val p = lib.profile
    var name by rememberSaveable { mutableStateOf(p.name) }
    var weight by rememberSaveable { mutableStateOf(p.weight.input()) }
    var load by rememberSaveable { mutableStateOf(p.packLimit.input()) }
    var contact by rememberSaveable { mutableStateOf(p.emergency) }
    var offset by rememberSaveable { mutableStateOf(p.offRoute.input()) }
    var power by rememberSaveable { mutableStateOf(p.lowBattery.toString()) }
    Page("Pengaturan") {
        GraphicsLink()
        Panel {
            Cap("Tampilan")
            Choices(listOf("Sistem", "Terang", "Gelap", "AMOLED"), p.theme) { i ->
                db.editProfile { it.copy(theme = i) }
            }
        }
        Panel {
            Cap("Profil pribadi")
            Field("Nama", name) { name = it }
            Field("Berat badan (kg)", weight, number = true) { weight = it }
            Field("Target berat tas (kg)", load, number = true) { load = it }
            Field("Kontak darurat", contact, multi = true) { contact = it }
        }
        Panel {
            Cap("Perekaman berikutnya")
            Choices(trackingModes, p.mode) { n -> db.editProfile { it.copy(mode = n) } }
            Sub("Target interval GPS ${intervals[p.mode]} detik.")
            DashboardPicker(p.mode)
            SwitchRow("Jeda otomatis", p.autoPause) { on ->
                db.editProfile { it.copy(autoPause = on) }
            }
            SwitchRow("Getar saat peringatan", p.vibration) { on ->
                db.editProfile { it.copy(vibration = on) }
            }
            Field("Batas keluar jalur (10–500 m)", offset, number = true) { offset = it }
            Field("Peringatan baterai (5–80%)", power, number = true) { power = it }
            Pick(
                "Tampilan awal",
                listOf("Peta", "Statistik", "Kompas", "Elevasi", "Minimal")[p.trackingScreen],
                listOf("Peta", "Statistik", "Kompas", "Elevasi", "Minimal"),
            ) { i ->
                db.editProfile { it.copy(trackingScreen = i) }
            }
        }
        Action("Simpan pengaturan", I.Check) {
            if (
                name.isBlank() ||
                    offset.dec() !in 10.0..500.0 ||
                    (power.toIntOrNull() ?: 0) !in 5..80
            )
                v.message = when {
                    name.isBlank() -> "Isi nama untuk profil pribadi"
                    offset.dec() !in 10.0..500.0 -> "Batas keluar jalur harus 10–500 meter"
                    else -> "Peringatan baterai harus 5–80%"
                }
            else {
                db.editProfile {
                    it.copy(
                        name = name.trim(),
                        weight = weight.dec(),
                        packLimit = load.dec(),
                        emergency = contact,
                        offRoute = offset.dec(),
                        lowBattery = power.toInt(),
                    )
                }
                v.back()
                v.message = "Pengaturan tersimpan"
            }
        }
        Item("Cadangan data", "ZIP lokal", I.Save) { v.push(Screen.BACKUP) }
        Item("Periksa perangkat", "Sensor dan izin GPS", I.Sensors) { v.push(Screen.DEVICE) }
    }
}

@Composable
fun About() {
    val ctx = LocalContext.current
    val files = remember { ctx.assets.list("licenses")?.toList().orEmpty() }
    var file by remember { mutableStateOf("") }
    Page("Tentang Haula") {
        Brand()
        Sub("Versi 4.2.0")
        Panel {
            Cap("Peta Indonesia")
            Sub("Peta pendakian nasional tersedia tanpa internet. Jalur jalan kaki, trek dan titik lokasi memakai data asli. Jalan umum, bangunan dan unsur latar disederhanakan. Beberapa jalan lokal dapat tidak terlihat.")
            Txt("© OpenStreetMap contributors • ODbL 1.0", 14, ink, bold)
            Sub(
                "openstreetmap.org/copyright • download.mapsforge.org/maps/v5/asia/indonesia.map • 29 Sep 2026"
            )
            Sub(
                "Puncak dan elevasi OSM mengikuti kelengkapan peta. Peta ikhtisar dan perkiraan wilayah memakai Natural Earth (domain publik)."
            )
            Sub(
                "Terrain Tiles • Mapzen / Tilezen melalui AWS Open Data. Koridor terpilih memakai kisi Skadi satu detik busur. SRTM data courtesy of the U.S. Geological Survey. Sampel elevasi asli dipertahankan di sekitar jalur terpetakan, puncak dan titik kegiatan. Di luar area itu sebagian sampel diinterpolasi. SRTM dan GMTED2010 dari USGS, ETOPO1 dari NOAA."
            )
            Sub(
                "Peta lokal tidak menerima pembaruan cuaca, izin, penutupan jalur, atau pemberitahuan darurat. Tidak ada pengiriman SOS."
            )
        }
        Panel {
            Cap("Citra Bumi")
            Txt("NASA Earth Observatory • Blue Marble, Agustus 2004",14,ink,bold)
            Sub("Komposit MODIS oleh Reto Stöckli dan tim NASA. Tampilan global dan regional diperkecil, dilengkapi warna kedalaman laut.")
            Txt("Contains modified Copernicus Sentinel data 2023–2025",14,ink,bold)
            Sub("53 area gunung, masing-masing 11,52 km × 11,52 km. Sentinel-2 L2A melalui Earth Search / AWS. Gabungan beberapa tanggal, sampel 20 m per piksel. Awan, bayangan dan perbedaan musim masih bisa terlihat.")
            Sub("Citra dan elevasi berasal dari sumber berbeda. Tidak ada pembaruan langsung. Batas jalur serta akses harus diperiksa di lapangan.")
        }
        Panel {
            Cap("Data pribadi")
            Txt("Penyimpanan lokal tanpa izin internet", 15, ink, bold)
            Sub(
                "Rekaman menggunakan GPS perangkat. Data dapat hilang saat aplikasi dihapus atau perangkat rusak. Simpan cadangan berkala di tempat terpisah."
            )
            Sub(
                "GPX, CSV, foto yang diekspor, serta cadangan dapat mengandung lokasi pribadi. Periksa tujuan penyimpanan di pemilih berkas Android."
            )
        }
        Panel {
            Cap("Rujukan")
            (listOf(generalRule) + references).forEach { r ->
                Txt(r.label, 14, ink, bold)
                Sub(r.url)
            }
        }
        Panel {
            Cap("Komponen dan lisensi")
            Sub(
                "Kotlin • Jetpack Compose • Room • Mapsforge 0.25.0 • AndroidSVG • Zip4j • Plus Jakarta Sans"
            )
            files.forEach { f ->
                Item(f.substringBeforeLast('.'), icon = I.Description) { file = f }
            }
        }
        if (file != "") {
            val lines =
                remember(file) {
                    ctx.assets
                        .open("licenses/$file")
                        .bufferedReader()
                        .use { it.readText() }
                        .chunked(3500)
                }
            AlertDialog(
                onDismissRequest = { file = "" },
                title = { Txt(file, 16, ink, bold) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        lines.forEach { Sub(it) }
                    }
                },
                confirmButton = { Link("Tutup") { file = "" } },
            )
        }
    }
}

@Composable
fun Statistics() {
    val v = hub
    val db = repo
    val h = lib.history
    val costs = lib.plans.filterNot { it.template }.sumOf { it.totalCost }
    val peaks =
        h.filter { it.reached }.map { it.peakKey.ifBlank { it.name.trim().lowercase() } }.distinct()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val ym = YearMonth.parse(month)
    val entries = h.groupBy {
        Instant.ofEpochMilli(it.started).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    Page("Statistik") {
        if (h.isEmpty()) Item("Belum ada rekaman","Mulai pendakian untuk mengisi statistik",I.Navigation) { v.root(Screen.TRACK) }
        Panel(bg = Deep) {
            Cap("Total perjalanan", Lime)
            Txt(km(h.sumOf { it.length }), 28, white, FontWeight.ExtraBold)
            Metrics(
                "Perjalanan" to h.size.toString(),
                "Puncak" to peaks.size.toString(),
                "Naik" to meters(h.sumOf { it.up }),
                fg = white,
                dim = white,
            )
        }
        PeriodSummary(h)
        Panel {
            Metrics(
                "Terekam" to clock(h.sumOf { it.activeTime }),
                "Terpanjang" to km(h.maxOfOrNull { it.length } ?: 0.0),
                "Tertinggi" to meters(h.mapNotNull { it.top }.maxOrNull()),
            )
            Line()
            Metrics(
                "Terlama" to clock(h.maxOfOrNull { it.activeTime } ?: 0L),
                "Rerata tas" to
                    if (h.none { it.load > 0 }) "—"
                    else mass(h.filter { it.load > 0 }.map { it.load }.average()),
            )
            Item("Rekor kenaikan", trailing = meters(h.maxOfOrNull { it.up }))
            Item("Biaya seluruh rencana", trailing = money(costs))
            val annual = h.filter { dateText(it.started, "yyyy") == ym.year.toString() }
                .map { it.plan }.distinct().sumOf { lib.plan(it)?.totalCost ?: 0L }
            Item("Biaya perjalanan ${ym.year}", trailing = money(annual))
            Sub("Porsi pribadi dari rencana yang memiliki rekaman selesai. Setiap rencana dihitung sekali per tahun.")
        }
        Panel {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Glyph(I.ChevronLeft, "Bulan sebelumnya") { month = ym.minusMonths(1).toString() }
                Txt(
                    ym.month.getDisplayName(
                        java.time.format.TextStyle.FULL,
                        java.util.Locale.forLanguageTag("id-ID"),
                    ) + " " + ym.year,
                    15,
                    ink,
                    bold,
                )
                Glyph(I.ChevronRight, "Bulan berikut") { month = ym.plusMonths(1).toString() }
            }
            Row {
                listOf("Sn", "Sl", "Rb", "Km", "Jm", "Sb", "Mg").forEach {
                    Txt(it, 11, muted, bold, Modifier.weight(1f), align = TextAlign.Center)
                }
            }
            val gap = ym.atDay(1).dayOfWeek.value - 1
            for (row in 0..(ym.lengthOfMonth() + gap - 1) / 7) {
                Row {
                    for (i in 1..7) {
                        val day = row * 7 + i - gap
                        val date = if (day in 1..ym.lengthOfMonth()) ym.atDay(day) else null
                        val trips = entries[date].orEmpty()
                        val marked = trips.isNotEmpty()
                        Box(
                            Modifier.weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    if (marked) accent
                                    else if (date == LocalDate.now()) soft else Color.Transparent
                                )
                                .clickable(enabled = marked) {
                                    v.push(Screen.REPORT, trips.first().id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Txt(
                                date?.dayOfMonth?.toString().orEmpty(),
                                12,
                                if (marked) MaterialTheme.colorScheme.onPrimary else ink,
                            )
                        }
                    }
                }
            }
        }
        TrailTrends()
        HeatPanel()
        Action("Peta puncak yang dicapai", I.Flag) { v.push(Screen.VISITED) }
        Action("Lihat seluruh jejak", I.Map, alt = true) {
            db.editProfile { it.copy(showHistory = true) }
            v.root(Screen.MAP)
        }
        Section("Bandingkan pendakian")
        val repeats =
            h.groupBy { it.peakKey.ifBlank { it.trail.ifBlank { it.name.lowercase() } } }
                .values
                .filter { it.size >= 2 }
        if (repeats.isEmpty())
            Sub("Perbandingan muncul setelah dua pendakian dengan puncak atau jalur yang sama.")
        repeats.forEach { group ->
            Panel {
                group.forEach { x ->
                    Item(
                        dateText(x.started),
                        x.name + " • " + mass(x.load),
                        trailing = clock(x.activeTime),
                    ) {
                        v.push(Screen.REPORT, x.id)
                    }
                }
            }
        }
    }
}
