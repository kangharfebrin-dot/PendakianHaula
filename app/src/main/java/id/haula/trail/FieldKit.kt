package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@Composable
internal fun FieldKit(d: Destination) {
    val v = hub
    val ctx = LocalContext.current
    val base = d.at ?: v.mapCenter
    val dates = remember(d.extra) { runCatching { LocalDate.parse(d.extra) }.getOrElse { LocalDate.now() } }
    var tab by rememberSaveable { mutableIntStateOf(when { d.tool=="S06" -> 1; d.tool=="B20" -> 3; d.id=="sun" || d.tool=="N08" -> 2; else -> 0 }) }
    var lat by rememberSaveable { mutableDoubleStateOf(base.lat) }
    var lon by rememberSaveable { mutableDoubleStateOf(base.lon) }
    var name by rememberSaveable { mutableStateOf(if (d.id == "sun" || d.id == "route") "Lokasi pilihan" else "Pusat peta") }
    var search by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    var choosePin by remember { mutableStateOf(false) }
    val gps = watchPosition(search)
    val observed = gps.current
    val selected = remember(lat,lon) { Geo(lat,lon) }
    val noLocal = selected.lat !in -12.0..8.0 || selected.lon !in 94.0..142.0
    val state = rememberSaveableStateHolder()
    fun locate(point: Geo, label: String) {
        search = false
        lat = point.lat
        lon = point.lon
        name = label
    }
    LaunchedEffect(search, observed) {
        if (search && observed != null)
            locate(observed.geo(), "GPS • " + dateText(observed.time,"HH:mm:ss") + " • ±" + meters(observed.accuracy.toDouble()))
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Top("Alat lapangan")
        Box(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
            Choices(listOf("Arah", "Puncak", "Cahaya", "Sensor"), tab) { search = false; tab = it }
        }
        state.SaveableStateProvider(tab) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = gap) {
                if (tab != 3) Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                        Column(Modifier.weight(1f)) {
                            Cap("Titik acuan")
                            Txt(name, 14, ink, bold, lines = 2)
                        }
                        Glyph(I.Map, "Lihat titik acuan") { v.push(Screen.MAP, extra = name, at = selected) }
                        Glyph(if (search) I.Close else I.MyLocation, if (search) "Batalkan GPS" else "Ambil titik GPS") {
                            if (search) search = false
                            else v.locate { ok ->
                                if (ok && ctx.gpsOn()) search = true
                                else v.message = "GPS dan izin lokasi presisi diperlukan."
                            }
                        }
                    }
                    Txt(coords(selected), 14, ink, bold)
                    Sub(dms(selected))
                    Sub("Plus Code • " + plusCode(selected))
                    if (search) Sub(gps.message + " • menunggu posisi baru")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Link("Koordinat") { manual = true }
                        if (lib.pins.isNotEmpty()) Link("Titik saya") { choosePin = true }
                        Link("Atur ulang") { locate(base, if (d.id == "sun" || d.id == "route") "Lokasi pilihan" else "Pusat peta") }
                    }
                    if (noLocal) Sub("Di luar cakupan data Indonesia.", color = warn)
                }
                when (tab) {
                    0 -> DirectionPanel(selected)
                    1 -> PeakRadar(selected)
                    2 -> SunTimes(selected,dates)
                    3 -> LevelAndPressure()
                }
            }
        }
    }
    if (manual) AskText("Koordinat lintang, bujur",coords(selected),{manual = false}) { raw ->
        val p = parseCoordinates(raw)
        if (p == null) v.message = "Gunakan derajat desimal atau Plus Code lengkap."
        else locate(p, "Koordinat manual")
    }
    if (choosePin) {
        val pins = lib.pins
        AlertDialog(onDismissRequest = { choosePin = false }, title = { Title("Titik acuan") },
            text = { LazyColumn { items(pins) { pin ->
                Item(pin.name,coords(pin.at), I.Place) { locate(pin.at,pin.name); choosePin = false }
            } } },
            confirmButton = { Link("Tutup") { choosePin = false } })
    }
}

@Composable
private fun DirectionPanel(at: Geo) {
    val v = hub
    val pins = lib.pins
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var angle by rememberSaveable { mutableStateOf("") }
    var range by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    val projection = projectPoint(at,angle.dec(Double.NaN),range.dec(Double.NaN))
    val pin = pins.find { it.id == key }
    val to = if (mode == 0) projection else pin?.at
    CompassPanel(at,to)
    Panel {
        Cap("Arah tujuan")
        Choices(listOf("Azimut dan jarak","Titik tersimpan"),mode) { mode = it }
        if (mode == 0) {
            Row(horizontalArrangement = gap) {
                Field("Azimut • °", angle, Modifier.weight(1f), number = true) { angle = it }
                Field("Jarak • m", range, Modifier.weight(1f), number = true) { range = it }
            }
            Sub("Ukur searah jarum jam dari utara geografis, 0–360°. Jarak 0,1 m hingga 200 km.")
        } else if (pins.isEmpty()) Sub("Belum ada titik pribadi. Tekan lama di peta untuk menambahkan titik.")
        else Pick("Tujuan",pin?.name ?: "Pilih titik",pins.map { it.name }) { key = pins[it].id }
        if (to != null) {
            val a = bearing(at,to)
            val length = distance(at,to)
            if (length < .01) Sub("Tujuan sama dengan titik acuan.")
            else {
                Metrics("Arah" to headingText(a), "Arah balik" to headingText(bearing(to,at)),
                    "Garis lurus" to if (length < 1000) meters(length) else km(length))
                Txt(coords(to),15,ink,bold)
                Note("Garis lurus hanya menunjukkan arah. Medan dan akses belum diperiksa.")
                Action("Lihat tujuan di peta", I.Map) {
                    v.push(Screen.MAP, extra = if (mode == 1) pin?.name.orEmpty() else "Proyeksi azimut", at = to)
                }
                if (mode == 0) Action("Tandai proyeksi", I.Place, alt = true) {
                    v.push(Screen.PIN, extra = "Azimut " + headingText(a), at = to)
                }
            }
        }
    }
}

@Composable
private fun SunTimes(at: Geo, initial: LocalDate) {
    var date by rememberSaveable { mutableStateOf(initial.toString()) }
    var zoneIndex by rememberSaveable { mutableIntStateOf(0) }
    val day = LocalDate.parse(date)
    val zone = timeZoneAt(zoneIndex)
    val light = daylight(at,day,zone)
    val civil = daylight(at,day,zone,96.0)
    Panel {
        DateField("Tanggal",date) { date = it }
        Choices(timeZones,zoneIndex) { zoneIndex = it }
        Cap("Perkiraan • ${zone.id}")
        if (light != null && civil != null) {
            val rise = LocalTime.parse(light.first)
            val set = LocalTime.parse(light.second)
            val dawn = LocalTime.parse(civil.first)
            val dusk = LocalTime.parse(civil.second)
            val night = card.luminance() < .45f
            val tick = if (night) Lime else Pine
            Canvas(Modifier.fillMaxWidth().height(36.dp)) {
                val y = size.height / 2
                fun bar(a: LocalTime, b: LocalTime, color: Color) {
                    val x = size.width * a.toSecondOfDay() / 86400f
                    val w = size.width * b.toSecondOfDay() / 86400f
                    val height = 16.dp.toPx()
                    if (x < w) drawRect(color, androidx.compose.ui.geometry.Offset(x,y-height/2),androidx.compose.ui.geometry.Size(w-x,height))
                    else {
                        drawRect(color, androidx.compose.ui.geometry.Offset(x,y-height/2),androidx.compose.ui.geometry.Size(size.width-x,height))
                        drawRect(color, androidx.compose.ui.geometry.Offset(0f,y-height/2),androidx.compose.ui.geometry.Size(w,height))
                    }
                }
                bar(LocalTime.MIN,LocalTime.MAX,Color(0xff344661))
                bar(dawn,dusk,Clay)
                bar(rise,set,Color(0xffffd974))
                for (n in 1..3) {
                    val x = size.width*n/4
                    drawLine(tick,androidx.compose.ui.geometry.Offset(x,0f),androidx.compose.ui.geometry.Offset(x,size.height),1.dp.toPx())
                }
            }
            Metrics("Fajar sipil" to civil.first, "Terbit" to light.first)
            Metrics("Terbenam" to light.second, "Senja berakhir" to civil.second)
            Txt("Lama siang • "+durationText(Math.floorMod(ChronoUnit.MINUTES.between(rise,set),1440L)),14,ink,bold)
            Sub("Pita 00–24 jam. Garis tiap 6 jam. Kuning untuk siang, oranye untuk fajar dan senja sipil.")
        } else Note("Waktu matahari tidak tersedia untuk tanggal atau lokasi ini.")
        Note("Horizon dianggap datar. Lereng, vegetasi dan awan dapat mengurangi cahaya lebih awal.")
    }
}
