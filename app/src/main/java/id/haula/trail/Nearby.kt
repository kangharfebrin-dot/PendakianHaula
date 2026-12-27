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
fun NearbyList(p: Peak) {
    val db = repo
    val v = hub
    val places by
        produceState<List<Pair<Pin, Double>>>(emptyList(), p.key) {
            value = withContext(Dispatchers.IO) { db.places.nearby(p.at) }
        }
    if (places.isEmpty()) return
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val types = listOf("Semua", "Basecamp", "Pos", "Sumber air", "Kemah", "Shelter")
    val shown = places.filter { filter == 0 || it.first.type == types[filter] }
    Section("Sekitar puncak")
    Panel {
        Sub(
            "Radius 10 km • Perkiraan dari nama dan kategori OSM. Bisa berada di jalur lain. Nama basecamp belum tentu pos resmi."
        )
        Choices(types, filter) { filter = it }
        if (shown.isEmpty()) Sub("Tidak ada penanda yang tercatat untuk kategori ini.")
        shown.take(12).forEach { (pin, d) ->
            Item(
                pin.name,
                pin.type,
                if (pin.type == "Sumber air") I.WaterDrop else I.Place,
                km(d),
            ) {
                v.push(Screen.MAP, id = pin.type, extra = pin.name, at = pin.at)
            }
        }
        Sub("Pastikan akses, izin kemah, ketersediaan dan keamanan air di lapangan.", color = warn)
    }
}
