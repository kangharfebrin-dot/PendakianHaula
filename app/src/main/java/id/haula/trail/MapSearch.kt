package id.haula.trail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FindCoordinates() {
    val v = hub
    var value by rememberSaveable { mutableStateOf("") }
    val point = remember(value) { parseCoordinates(value) }
    val cell = remember(value) { codeCell(value) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Field("Lintang, bujur", value, hint = "-7.62738, 111.19432") { value = it }
    Sub("Masukkan derajat desimal atau Plus Code lengkap, misalnya 6PH57VP3+PR.")
    if (point == null && value.isNotBlank()) {
        Sub("Periksa koordinat atau gunakan Plus Code lengkap. Kode pendek perlu nama wilayah.", color = warn)
    }
    if (point != null) {
        Panel {
            val code = if (cell != null) value.trim().uppercase() else plusCode(point)
            Item(coords(point), "Plus Code • $code", I.Place)
            if (cell != null) {
                val c = cell.corners
                fun span(i: Int) = distance(c[0],c[i]).let { if (it < 1) "<1 m" else num(it,1)+" m" }
                Sub("Luas sel sekitar ${span(1)} × ${span(3)}. Titik berada di tengah sel.")
            }
            Link("Salin Plus Code") {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(code))
                v.message = "Plus Code disalin"
            }
            if (point.lat !in -11.71..7.1 || point.lon !in 92.66..141.13) {
                Note("Di luar cakupan peta detail Indonesia.", true)
            }
            Action("Lihat di peta", I.Map) {
                v.push(Screen.MAP, extra = if (cell!=null) code else coords(point), at = point)
            }
            Action("Buat penanda", I.AddLocationAlt, alt = true) {
                v.push(Screen.PIN, at = point)
            }
        }
    }
}

@Composable
fun FindPlaces() {
    val v = hub
    val db = repo
    val personal = lib.pins
    val all by produceState<List<Pin>?>(null) {
        value = withContext(Dispatchers.IO) { db.places.all }
    }
    val types = listOf("Semua", "Titik saya", "Basecamp", "Pos", "Kemah", "Shelter", "Sumber air")
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val center = remember { v.mapCenter }
    val sorted = remember(all, personal) {
        (personal + all.orEmpty()).map { it to distance(center, it.at) }.sortedBy { it.second }
    }
    val found = remember(sorted, query, kind) {
        val words = query.trim().split(Regex("""\s+"""))
        sorted.filter { (p, _) ->
            (kind == 0 || (kind == 1 && !p.id.startsWith("osm-")) || types[kind] == p.type) &&
                words.all { p.name.contains(it, true) || p.type.contains(it, true) }
        }
    }
    Field("Cari nama atau jenis lokasi", query) { query = it }
    Choices(types, kind) { kind = it }
    Sub("Urut dari pusat peta terakhir. Cek akses dan keamanan air di lapangan.")
    if (all == null) Sub("Mencari lokasi…")
    else Sub("${found.size} lokasi")
    LazyColumn(verticalArrangement = gap, contentPadding = PaddingValues(bottom = 20.dp)) {
        items(found, key = { it.first.id }) { (p, dist) ->
            Panel(pad = 10) {
                Item(p.name, p.type + " • " + coords(p.at),
                    if (p.type == "Sumber air") I.WaterDrop else I.Place,
                    if (dist < 1000) meters(dist) else km(dist)) {
                    v.push(Screen.MAP, id = p.type, extra = p.name, at = p.at)
                }
            }
        }
    }
}
