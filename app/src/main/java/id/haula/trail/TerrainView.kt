package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Composable
fun TerrainView(d: Destination) {
    val v = hub
    val db = repo
    val session = lib.hikes.firstOrNull { it.id == d.id }
    val route = lib.trail(session?.trail ?: d.id)
    val live by db.live.collectAsStateWithLifecycle()
    val active = session != null && !session.done
    val archived by produceState<List<Geo>>(emptyList(),session?.end) {
        if (session?.done==true) value = db.path(session.id)
    }
    val recorded = if(active) live.points else archived
    val fix = if(active) live.fix else null
    val points = route?.points.orEmpty()
    val bounds = remember(route,archived,d,recorded.isEmpty()) { points+recorded+listOfNotNull(fix) }
    val center =
        remember(bounds, d) {
            if (bounds.isEmpty()) d.at ?: v.mapCenter
            else
                Geo(
                    (bounds.minOf { it.lat } + bounds.maxOf { it.lat }) / 2,
                    (bounds.minOf { it.lon } + bounds.maxOf { it.lon }) / 2,
                )
        }
    val radius =
        remember(bounds) {
            if (bounds.size < 2) 5500.0
            else (bounds.maxOf { distance(it, center) } * 1.12).coerceIn(1750.0, 100000.0)
        }
    val model by
        produceState<Result<TerrainScene>?>(null, center, points) {
            value =
                withContext(Dispatchers.Default) {
                    runCatching {
                        TerrainScene(
                            checkNotNull(db.terrain) { "Data elevasi tidak terbaca." },
                            center,
                            radius,
                            points,
                        )
                    }
                }
        }
    var angle by rememberSaveable { mutableFloatStateOf(-26f) }
    var tilt by rememberSaveable { mutableFloatStateOf(39f) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    var exaggeration by rememberSaveable { mutableFloatStateOf(1.3f) }
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val grid = model?.getOrNull()
    LaunchedEffect(grid,recorded,fix) {
        if (grid != null)
            snapshotFlow { listOf(angle, tilt, exaggeration, scale) }
                .conflate()
                .collect { (a, t, s, zoom) ->
                    bitmap =
                        withContext(Dispatchers.Default) {
                            grid.render(a, t, s, zoom,recorded,fix).asImageBitmap()
                        }
                }
    }
    Column(Modifier.fillMaxSize()) {
        Top(
            "Medan 3D",
            action = {
                Glyph(I.Refresh, "Atur ulang", card) {
                    angle = -26f
                    tilt = 39f
                    scale = 1f
                    exaggeration = 1.3f
                }
            },
        )
        Box(
            Modifier.fillMaxWidth()
                .weight(1f)
                .background(
                    Brush.verticalGradient(listOf(soft, MaterialTheme.colorScheme.background))
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, rotation ->
                        angle = (angle + 180 * pan.x / size.width + rotation + 360) % 360
                        tilt = (tilt - 100 * pan.y / size.height).coerceIn(12f, 86f)
                        scale = (scale * zoom).coerceIn(.6f, 2.8f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            val error = model?.exceptionOrNull()
            if (error != null)
                Box(Modifier.padding(16.dp)) {
                    Note(error.message ?: "Medan belum tersedia.", true)
                }
            else if (image == null) CircularProgressIndicator()
            else Image(image, "Relief 3D", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Box(Modifier.align(Alignment.TopStart).padding(16.dp)) {
                Tag(session?.name ?: d.extra.ifBlank { coords(center) }, ink, card)
            }
            if (image != null)
                Box(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Tag("Putar, geser vertikal, atau cubit", accent, card)
                }
        }
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = 345.dp)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = gap,
        ) {
            if (session != null) {
                Sub("Hijau • jejak aktual    Oranye • GPX" + if (active) "    Biru • posisi terakhir" else "")
                if (fix!=null && distance(fix,center) > radius) Sub("Posisi mungkin keluar bidang. Buka kembali untuk memusatkan.", color=warn)
            }
            if (grid != null) {
                Metrics(
                    "Lebar area" to km(grid.radius * 2),
                    "Terendah" to meters(grid.low.toDouble()),
                    "Tertinggi" to meters(grid.high.toDouble()),
                )
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt("Skala tinggi", 14, ink, bold, Modifier.weight(1f))
                        Txt(num(exaggeration, 1) + "×", 14, accent, bold)
                    }
                    Slider(exaggeration, { exaggeration = it }, valueRange = .5f..2.8f)
                }
            }
            Sub(
                "Estimasi medan Mapzen • " +
                    if (grid?.detailed == true) "Detail pusat ±38 m." else "Detail dasar ±153 m."
            )
            Sub(
                if (points.isEmpty())
                    "Ilustrasi relief untuk meninjau bentuk medan. Gunakan peta 2D untuk navigasi."
                else
                    "Oranye menunjukkan posisi GPX di permukaan model. Ketinggian di file bisa berbeda."
            )
        }
    }
}
