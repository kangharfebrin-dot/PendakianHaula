package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.haula.trail.Screen.*

internal val featureGroups = listOf("Persiapan","Peta","Rekam","Riwayat")
internal data class TrailFeature(
    val id: String, val group: Int, val page: Screen, val title: String,
    val hint: String, val terms: String,
) {
    private val search = "$id $title $hint $terms".lowercase()
    fun matches(words: List<String>) = words.all { word ->
        word in search || featureAliases[word]?.any { it in search }==true
    }
    fun destination(key: String="",center: Geo?=null,asReport: Boolean=false): Destination =
        Destination(if (asReport) REPORT else page,key,tool=id,
            extra=when(id){"P02"->"rekaman"; "E05","E06"->"jalur";else->""},at=center.takeIf { page==FIELD })
}

internal val trailFeatures by lazy {
    (listOf(
        TrailFeature("P01",2,DEVICE,"Cek penerimaan GPS","Diagnostik • Baca posisi sekarang dan lihat satelit yang dipakai.","motorola akurasi gnss sinyal"),
        TrailFeature("P02",3,EXPLORE,"Peta kualitas GPS","Pilih rekaman untuk melihat mutu sinyal sepanjang jejak.","warna titik akurasi"),
        TrailFeature("P03",2,TRACK,"Jalur naik dan turun bertumpuk","Saat merekam, ketuk Jalur bertumpuk untuk berpindah lintasan.","pergi pulang gpx arah"),
        TrailFeature("P04",3,REPORT,"Waktu kunjungan pos","Analisis rekaman • Tinjau dan koreksi waktu tiba dan berangkat.","checkpoint"),
        TrailFeature("P05",0,EXPLORE,"Waktu tempuh pribadi","Waktu • Pakai riwayat untuk memperkirakan durasi perjalanan.","estimasi eta laju kecepatan"),
        TrailFeature("P06",1,TERRAIN,"Medan 3D dan lereng","Putar jalur mengikuti indikator. Pilih Kemiringan untuk melihat sudut medan.","kamera tanah elevasi kontur hd gpx play"),
        TrailFeature("P07",3,REPORT,"Rekaman beberapa hari","Analisis per hari • Gabungkan sesi dari satu rencana.","ekspedisi lintas hari"),
        TrailFeature("P08",2,TRACK,"Batas putar balik","Statistik • Bandingkan target tiba dengan waktu matahari terbenam.","kembali pulang senja"),
        TrailFeature("P09",2,TRACK,"Pemulihan rekaman","Rekam • Lihat titik tersimpan jika perekam terhenti.","restart lanjut gpx"),
        TrailFeature("P10",2,SETTINGS,"Dasbor per mode","Pilih mode dan atur tiga angka utama beserta ukurannya.","dashboard statistik besar fokus"),
        TrailFeature("B01",2,DEVICE,"Rata-rata posisi GPS","Diagnostik • Baca posisi saat diam sebelum menandai pos.","titik akurat waypoint"),
        TrailFeature("B02",3,REPORT,"Periksa titik tersaring","Analisis GPS • Tinjau alasan tiap bacaan tidak masuk jejak.","filter mentah"),
        TrailFeature("B03",2,TRACK,"Tandai sinyal seluler","Kompas • Catat tempat terakhir sinyal seluler tersedia.","telepon koneksi jaringan"),
        TrailFeature("B04",2,TRACK,"Pengingat dekat tujuan","Kompas • Pilih penanda, radius, dan pengingat saat kembali.","bunyi alarm peringatan"),
        TrailFeature("B05",1,PEAKS,"Koordinat dan Plus Code","Cari kode lengkap, periksa batas sel, atau salin lokasi.","lokasi koordinat lintang bujur"),
        TrailFeature("B06",1,EXPLORE,"Pos di grafik elevasi","Profil • Ketuk tanda pos atau geser grafik untuk menelusuri jalur.","waypoint ketinggian"),
        TrailFeature("B07",1,EXPLORE,"Ruas antarpos","Baca jarak dan perubahan lereng per bagian jalur.","segmen tanjakan turunan"),
        TrailFeature("B08",0,ROUTE,"Bandingkan beberapa jalur","Detail jalur • Pilih pembanding untuk menyandingkan profil.","alternatif grafik gpx"),
        TrailFeature("B09",1,EDIT_ROUTE,"Gambar dan sunting jalur","Geser peta, tambahkan titik atau sunting bagian tengah sketsa.","ukur rute jarak"),
        TrailFeature("B10",0,ROUTE,"Gabungkan jalur GPX","Bandingkan jalur • Buat salinan dengan segmen tetap terpisah.","gabung merge"),
        TrailFeature("B11",1,ROUTE,"Tangga dan jembatan","Periksa jalur • Tinjau tanda pada peta di sekitar jalur.","simbol jalan"),
        TrailFeature("B12",0,ROUTE,"Periksa batas akses","Periksa jalur • Tinjau tanda akses yang perlu dikonfirmasi.","izin larangan"),
        TrailFeature("B13",0,ROUTE,"Perpotongan aliran air","Periksa jalur • Lihat perpotongan dengan sungai di peta.","penyeberangan anak sungai"),
        TrailFeature("B14",1,MAP,"Lingkar jarak","Tampilkan radius dari pusat peta. Perbesar sampai lingkar terlihat.","ukur cincin"),
        TrailFeature("B15",1,EXPLORE,"Arah hadap lereng","Geser jalur, lalu pilih Baca titik untuk memeriksa kemiringan.","azimut aspek"),
        TrailFeature("B16",0,ROUTES,"Cek GPX ganda","Impor GPX • Tinjau pilihan jika bentuk jalur sama.","duplikat"),
        TrailFeature("B17",3,ROUTE,"Ekspor GPX tersamar","Pratinjau salinan dan sembunyikan zona pribadi sebelum menyimpan.","privasi rumah bagikan"),
        TrailFeature("B18",1,PINS,"Kelompok penanda","Pilih kelompok lokasi atau atur kelompok di detail titik.","gunung folder pin"),
        TrailFeature("B19",3,REPORT,"Putar dua rekaman","Dua jejak • Bandingkan posisi dan jarak pada waktu yang sama.","replay main ulang bandingkan"),
        TrailFeature("B20",1,FIELD,"Klinometer","Sensor • Ukur sudut dan perkirakan tinggi objek.","kemiringan"),
        TrailFeature("B21",0,ROUTE,"Salin peta ke kertas","Hadapkan ke utara dan kunci peta untuk menyalin jalur.","cetak skala"),
        TrailFeature("B22",3,REPORT,"Jarak pemakaian sepatu","Laporan • Pilih sepatu dan lihat jarak pemakaiannya.","kilometer peralatan"),
        TrailFeature("B23",2,ALERTS,"Ringkasan selama perjalanan","Pengingat perjalanan • Atur selang waktu atau jarak.","berkala laporan getar"),
        TrailFeature("B24",3,PLANS,"Tinjau rencana lewat","Rencana • Hubungkan rekaman bebas atau arsipkan rencana.","jadwal kemarin"),
        TrailFeature("B25",0,ROUTE,"Jenis jalur","Periksa jalur • Lihat bagian yang terpetakan dan yang belum diketahui.","jalan permukaan setapak"),
        TrailFeature("F01",2,DEVICE,"Uji GPS di bawah vegetasi","Diagnostik • Bandingkan satu menit di tempat terbuka dan tertutup.","kalibrasi hutan kanopi rapat"),
        TrailFeature("F02",1,DEVICE,"Kelancaran peta","Mulai pengukuran, jelajahi peta lalu lihat waktu gambar dan memori.","motorola ram frame fps lag"),
        TrailFeature("F03",1,MAP,"Kerapatan elevasi","Lapisan peta • Tampilkan jarak sampel dan batas detail koridor.","ketinggian kontur dem resolusi hd"),
        TrailFeature("F06",3,REPORT,"Kualitas GPS dan konsumsi baterai","Sinyal & daya • Bandingkan gerak, kondisi langit dan penggunaan daya HP.","profil hutan tertutup energi"),
        TrailFeature("N01",0,EXPLORE,"Jadwal bermalam","Di Waktu, tentukan batas hari untuk titik pilihan di profil.","multi hari kemah camp tahap"),
        TrailFeature("N02",0,ROUTE,"Jarak antarpenanda air","Tinjau ruas terpanjang tanpa sumber air yang ditandai di dekat jalur.","mata air isi ulang"),
        TrailFeature("N03",0,PLAN,"Kartu untuk kontak","Tentukan batas memberi kabar dan simpan ringkasan rencana.","darurat keluarga teman terlambat"),
        TrailFeature("N04",2,SAFETY,"Darurat dan posisi","Lihat posisi, identitas dan senter SOS. Tidak menghubungi petugas.","bantuan"),
        TrailFeature("N05",0,PACK,"Checklist peralatan","Periksa barang yang dimiliki dan isi tas untuk rencana ini.","packing perlengkapan alat"),
        TrailFeature("N06",0,FOOD,"Logistik dan menu","Susun kebutuhan makan dan minum per perjalanan.","air makanan bekal"),
        TrailFeature("N07",3,BACKUP,"Cadangan dan pemulihan","Buat salinan lokal atau pulihkan data dari berkas cadangan.","backup restore"),
        TrailFeature("N08",1,FIELD,"Cahaya matahari","Bandingkan jam terbit dan terbenam di lokasi pilihan.","fajar senja waktu"),
        TrailFeature("N09",3,STATS,"Kalender dan statistik","Lihat ringkasan per periode dan bandingkan pendakian.","laporan bulanan tahunan"),
        TrailFeature("E01",1,EARTH_VIEW,"Jelajahi Bumi","Putar globe dan terbang ke gunung dengan citra satelit.","google earth maps bumi panorama"),
        TrailFeature("E02",1,EARTH_VIEW,"Citra gunung","Cari cakupan detail, titik, GPX atau koordinat.","satelit sentinel foto cari nama"),
        TrailFeature("E03",1,MAP,"Satelit dan jalur","Padukan jalur dan peta satelit dari Lapisan peta.","hibrida medan citra maps"),
        TrailFeature("E04",1,TERRAIN,"Citra satelit 3D","Tinjau permukaan gunung terpilih di atas model elevasi.","tekstur foto relief earth"),
        TrailFeature("E05",1,EARTH_VIEW,"Cakupan citra jalur","Ukur bagian jalur yang masuk area citra rinci.","persentase satelit gpx gunung jarak"),
        TrailFeature("E06",1,EARTH_VIEW,"Tur GPX di Bumi","Putar dan ikuti jalur di atas citra satelit.","globe earth terbang simulasi kamera play putar"),
        TrailFeature("E07",0,PLAN,"Tinjau persiapan","Cek persediaan, perawatan dan catatan akses di sepanjang GPX sebelum berangkat.","cek ulang stok peralatan bekal kering tas konflik"),
    )+releaseFeatures()).sortedBy { it.group }
}

private val featureAliases=mapOf(
    "maps" to listOf("peta"),"map" to listOf("peta"),"peta" to listOf("maps"),
    "globe" to listOf("bumi"), "earth" to listOf("bumi"),"satellite" to listOf("satelit"),
    "satelit" to listOf("sentinel","satellite"),"kontur" to listOf("garis tinggi"),
    "play" to listOf("putar","tur gpx"),"replay" to listOf("putar","ulangi"),
    "tracking" to listOf("rekam"),"trek" to listOf("jalur"),"track" to listOf("jejak","jalur"),
    "waypoint" to listOf("penanda","titik"),"posisi" to listOf("lokasi"),
    "gear" to listOf("inventaris","peralatan"),"packing" to listOf("tas","kemas"),
    "batre" to listOf("baterai"), "sos" to listOf("darurat"),"rute" to listOf("jalur")
)

internal fun searchFeatures(query: String, group: Int=0): List<TrailFeature> {
    val q=query.trim().lowercase().replace(Regex("""\b([23])\s*[- ]\s*d\b"""),"\$1d")
    val code=Regex("""([a-z])[\s.-]*(\d{1,2})""").matchEntire(q)
    if(code!=null) {
        val id=code.groupValues[1].uppercase()+code.groupValues[2].padStart(2,'0')
        return trailFeatures.filter {it.id==id && (group==0 || it.group==group-1)}
    }
    val words=q.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    return trailFeatures.filter { (group==0 || it.group==group-1) && it.matches(words) }
}

private data class Source(val id:String,val label:String,val note:String,val recorded:Boolean=false)

@Composable
internal fun FeatureTabs(labels: List<String>, chosen: Int, select: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i,label ->
            val active=i==chosen
            Box(Modifier.weight(label.length+3.5f).clip(small).background(if (active) accent else soft)
                .selectable(active,role=Role.Tab) { select(i) }.heightIn(min=44.dp).padding(horizontal=1.dp),
                contentAlignment=Alignment.Center) {
                Txt(label,12,if (active) MaterialTheme.colorScheme.onPrimary else ink,bold,align=TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun Finder() {
    val v=hub
    val data=lib
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableIntStateOf(0) }
    var pick by rememberSaveable { mutableStateOf("") }
    val db=repo
    val keys=data.profile.shortcuts
    var only by rememberSaveable {mutableStateOf(false)}
    val results=remember(query,group,keys,only) {
        searchFeatures(query,group).filter { !only || it.id in keys }
    }
    val list=key(query,group,only) { rememberLazyListState() }
    Column(Modifier.fillMaxSize().imePadding()) {
        Top("Cari fitur") {
            if (query.isNotBlank() || group!=0 || only) Link("Atur ulang") { query="";group=0;only=false }
        }
        Column(Modifier.padding(horizontal=16.dp),verticalArrangement=tight) {
            Field("Nama atau kegunaan",query,hint="Coba GPS, air, kemah, privasi…") { query=it.take(90) }
            FeatureTabs(listOf("Semua")+featureGroups,group) { group=it }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Sub("${results.size} fitur ditemukan",Modifier.weight(1f))
                if(keys.isNotEmpty() || only) {
                    Row(Modifier.clip(pill).background(if(only)accent else soft)
                        .clickable {only=!only}.heightIn(min=40.dp).padding(horizontal=12.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=tight){
                        val fg=if(only) MaterialTheme.colorScheme.onPrimary else accent
                        Ic(I.Star,fg,16)
                        Txt("Favorit",12,fg,bold)
                    }
                } else Txt("★  Sematkan ke beranda",11,muted)
            }
        }
        if (results.isEmpty()) {
            Box(Modifier.padding(20.dp)) { Note("Coba kata yang lebih pendek atau pilih Semua.") }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,
                contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                results.groupBy { it.group }.forEach { (section,entries) ->
                    item { Box(Modifier.padding(top=5.dp)) { Cap(featureGroups[section]) } }
                    items(entries,key={ it.id }) { tool ->
                        val icon=when(tool.id) {
                            "B13","N02" -> I.WaterDrop
                            "B12","N03" -> I.HealthAndSafety
                            "B08","B10","B25" -> I.Route
                            "B16" -> I.FileUpload
                            "P05","N01","P08","N08" -> I.Schedule
                            "B21","B14" -> I.Map
                            "B04","B18" -> I.Place
                            "B17" -> I.VisibilityOff
                            "B23" -> I.Notifications
                            "N05" -> I.Backpack
                            "N06" -> I.Restaurant
                            else -> when (tool.page) {
                            DEVICE -> I.Sensors
                            REPORT,HISTORY,STATS -> I.BarChart
                            EARTH_VIEW -> I.Public
                            TERRAIN -> I.Terrain
                            SAFETY -> I.HealthAndSafety
                            else -> when (tool.group) {
                                0 -> I.EventNote
                                1 -> I.Map
                                2 -> I.Navigation
                                else -> I.AutoStories
                            }
                        }
                        }
                        val pin=tool.id in keys
                        Row(Modifier.fillMaxWidth().clip(round).background(card).padding(start=12.dp,end=5.dp,top=5.dp,bottom=5.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            Item(tool.title,tool.hint,icon,mod=Modifier.weight(1f)) {
                                chooseFeature(v,data,tool){ pick=it }
                            }
                            Glyph(if(pin)I.Star else I.StarBorder,
                                (if(pin)"Lepas " else "Sematkan ")+tool.title,
                                if(pin)soft else card,if(pin)accent else muted,48) {
                                db.editProfile { it.withShortcut(tool.id,!pin) }
                                if(pin && keys.size==1)only=false
                            }
                        }
                    }
                }
            }
        }
    }
    FeatureSources(pick){pick=""}
}

internal fun Profile.withShortcut(id:String,enabled:Boolean):Profile {
    if(trailFeatures.none {it.id==id})return this
    val before=shortcuts.distinct()
    val updated=if(enabled)(before+id).distinct() else before-id
    return copy(shortcuts=updated)
}

private fun chooseFeature(v:Hub,data:Library,tool:TrailFeature,pick:(String)->Unit) {
    when (tool.page) {
        EARTH_VIEW -> if(tool.id in listOf("E05","E06"))pick(tool.id) else v.stack.add(tool.destination())
        ROUTE,REPORT,TERRAIN,EXPLORE,PLAN,PACK,FOOD,JOURNAL,LOADOUT,GEAR_ITEM -> pick(tool.id)
        HOME -> v.root(HOME)
        else -> {
            v.stack.add(tool.destination(center=v.mapCenter))
            if (tool.page==TRACK && data.current==null && tool.id!="P09")
                v.message="Fitur ini tersedia saat rekaman berjalan."
        }
    }
}

@Composable
internal fun HomeShortcuts() {
    val data=lib
    val v=hub
    val items=remember(data.profile.shortcuts){
        data.profile.shortcuts.distinct().mapNotNull {id->trailFeatures.find {it.id==id}}
    }
    if(items.isEmpty())return
    var pick by rememberSaveable { mutableStateOf("") }
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=gap) {
        for(tool in items) Row(Modifier.clip(pill).background(soft).clickable {
                chooseFeature(v,data,tool){pick=it}
            }.heightIn(min=48.dp).padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Ic(I.Star,accent,16)
            Txt(tool.title,13,accent,bold)
        }
    }
    FeatureSources(pick){pick=""}
}

@Composable
private fun FeatureSources(pick:String,close:()->Unit) {
    val v=hub
    val data=lib
    val tool=trailFeatures.firstOrNull { it.id==pick } ?: return
    var filter by rememberSaveable(pick) { mutableStateOf("") }
    val recorded=tool.page in listOf(REPORT,JOURNAL) || pick=="P02"
    val gear=tool.page==GEAR_ITEM
    val plan=tool.page in listOf(PLAN,PACK,FOOD,LOADOUT)
    val sources=remember(tool,data) {
        buildList {
            if (gear) data.gear.sortedBy {it.name}.forEach {add(Source(it.id,it.name,it.kind))}
            else if (plan) data.plans.filter { !it.template && (tool.id!="E07" || !it.closed) }.sortedByDescending { it.date }.forEach {
                add(Source(it.id,it.name,it.date))
            } else {
                if (!recorded) data.trails.filter { it.points.size>=2 }.forEach {
                    add(Source(it.id,it.name,"Jalur • ${it.points.size} titik"))
                }
                if (recorded || tool.id in listOf("B17","P06","E05","E06","E04")) data.history.forEach {
                    add(Source(it.id,it.name,"Rekaman • "+dateText(it.started),true))
                }
            }
        }
    }
    val target=if (gear) GEAR else if (plan) PLANS else if (recorded) HISTORY else ROUTES
    val visible=remember(sources,filter) { sources.filter { (it.label+" "+it.note).contains(filter.trim(),true) } }
    AlertDialog(onDismissRequest={ close() },containerColor=card,
        title={ Title(tool.title) },text={
            Column(verticalArrangement=tight) {
                if (sources.isEmpty()) {
                    Sub(when {
                        gear -> "Tambahkan barang ke inventaris terlebih dahulu."
                    plan -> "Buat rencana pendakian terlebih dahulu."
                        recorded -> "Perlu rekaman pendakian yang sudah selesai."
                        else -> "Pilih atau gambar jalur dengan minimal dua titik."
                    })
                } else {
                    Sub(tool.hint)
                    if (sources.size>5) Field("Cari berdasarkan nama",filter) { filter=it.take(90) }
                    if (visible.isEmpty()) Sub("Tidak ada yang cocok.")
                    LazyColumn(Modifier.heightIn(max=340.dp)) {
                        items(visible) { s ->
                            Item(s.label,s.note,if (s.recorded) I.Hiking else if (gear) I.Backpack else if (plan) I.EventNote else I.Route) {
                                close()
                                v.stack.add(tool.destination(s.id,asReport=s.recorded && tool.id=="B17"))
                            }
                        }
                    }
                }
            }
        },
        confirmButton={ Link(if (gear) "Inventaris" else if (plan) "Rencana" else if (recorded) "Riwayat" else "Koleksi jalur") {
            close(); v.push(target)
        } },
        dismissButton={ Link("Batal") { close() } })
}
