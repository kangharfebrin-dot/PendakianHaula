package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

private data class TerrainFrame(val pose: TerrainPose, val stretch: Float, val contours: Boolean, val slope: Boolean,
    val landscape: Boolean, val details: Boolean, val size: IntSize)
private val terrainState = Saver<TerrainPose, FloatArray>(
    save = { floatArrayOf(it.angle,it.tilt,it.zoom,it.x,it.y) },
    restore = { TerrainPose(it[0],it[1],it[2],it[3],it[4]) },
)

private fun Modifier.terrainGestures(
    panOnly: Boolean, pose: () -> TerrainPose, change: (TerrainPose) -> Unit,
) = pointerInput(Unit) {
    detectTapGestures(onDoubleTap = { tap ->
        val p = pose()
        val unit = min(size.width,size.height).coerceAtLeast(1)
        val factor = if (p.zoom >= 7.99f) 1f/p.zoom else 2f
        change(p.move((tap.x-size.width*.5f)/unit,(tap.y-size.height*.5f)/unit,0f,0f,factor,0f))
    })
}.pointerInput(panOnly) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var many = false
        do {
            val event = awaitPointerEvent()
            val count = event.changes.count { it.pressed }
            if (count >= 2) many = true
            if (event.changes.any { it.positionChanged() }) {
                val unit = min(size.width,size.height).coerceAtLeast(1)
                val pan = event.calculatePan()
                val p = pose()
                if (panOnly || many) {
                    val focus = event.calculateCentroid(useCurrent = false)
                    if (focus.isSpecified && focus.x.isFinite() && focus.y.isFinite()) {
                        change(p.move((focus.x-size.width*.5f)/unit,(focus.y-size.height*.5f)/unit,
                            pan.x/unit,pan.y/unit,event.calculateZoom(),event.calculateRotation()))
                    }
                } else if (count == 1) change(p.orbit(pan.x/unit,pan.y/unit))
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (count > 0)
    }
}

@Composable
fun TerrainView(d: Destination) {
    val v = hub
    val db = repo
    val session = lib.hikes.firstOrNull { it.id == d.id }
    val route = lib.trail(session?.trail ?: d.id)
    val live by db.live.collectAsStateWithLifecycle()
    val active = session != null && !session.done
    val archived by produceState<List<Geo>>(emptyList(),session?.end) {
        if (session?.done == true) value = db.path(session.id)
    }
    val recorded = if (active) live.points else archived
    val fix = if (active && session?.paused != true && currentRecordedPosition(live)) live.fix else null
    val points = route?.points.orEmpty()
    val selected = d.at?.takeIf { d.extra == "Titik jalur" || d.extra == "Pusat peta" }
    var whole by rememberSaveable { mutableStateOf(false) }
    val focus = selected.takeUnless { whole }
    val bounds = remember(route,archived,d,recorded.isEmpty()) { points+recorded+listOfNotNull(fix) }
    val center = remember(bounds,d,focus) {
        focus ?: if (bounds.isEmpty()) d.at ?: v.mapCenter else Geo(
            (bounds.minOf { it.lat } + bounds.maxOf { it.lat }) / 2,
            (bounds.minOf { it.lon } + bounds.maxOf { it.lon }) / 2,
        )
    }
    val radius = remember(bounds,center,focus) {
        when {
            focus != null -> if (d.extra == "Pusat peta") 3250.0 else 1900.0
            bounds.size < 2 -> 5500.0
            else -> (bounds.maxOf { distance(it,center) } * 1.12).coerceIn(1750.0,100000.0)
        }
    }
    val model by produceState<Result<Pair<TerrainScene,TerrainDetails?>>?>(null,center,radius,points) {
        value = null
        value = withContext(Dispatchers.Default) {
            runCatching {
                val grid = TerrainScene(checkNotNull(db.terrain) { "Data elevasi tidak terbaca." },
                    center,radius,points,surroundings = true) { ensureActive() }
                val detail = try {
                    grid.readDetails(db.ctx.assets,db.peaks.value,route?.pins.orEmpty()) { ensureActive() }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) { null }
                grid to detail
            }
        }
    }
    var landscape by rememberSaveable { mutableStateOf(true) }
    var features by rememberSaveable { mutableStateOf(true) }
    var pose by rememberSaveable(stateSaver = terrainState) { mutableStateOf(TerrainPose()) }
    var stretch by rememberSaveable { mutableFloatStateOf(1f) }
    var contours by rememberSaveable { mutableStateOf(true) }
    var slope by rememberSaveable { mutableStateOf(false) }
    var panOnly by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val bitmap = remember { mutableStateOf<ImageBitmap?>(null) }
    val ready by remember { derivedStateOf { bitmap.value != null } }
    var sharp by remember { mutableStateOf(false) }
    var lastSharp by remember { mutableStateOf<TerrainFrame?>(null) }
    val zoomLabel by remember { derivedStateOf { (pose.zoom*10).roundToInt()/10.0 } }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val grid = model?.getOrNull()?.first
    val context = model?.getOrNull()?.second
    // Do not queue a render per event. Finish the in-flight preview, take only
    // the latest pose, and cancel high resolution work if the camera moves again.
    LaunchedEffect(grid,recorded,fix,density) {
        if (grid == null) { bitmap.value = null; lastSharp = null; sharp = false; return@LaunchedEffect }
        var pending: Job? = null
        fun current() = TerrainFrame(pose,stretch,contours,slope,landscape,features,viewport)
        suspend fun draw(frame: TerrainFrame, fast: Boolean): ImageBitmap = withContext(Dispatchers.Default) {
            val heap = Runtime.getRuntime()
            val headroom = heap.maxMemory() - heap.totalMemory() + heap.freeMemory()
            val raster = TerrainRaster.fit(frame.size.width,frame.size.height,fast,frame.pose.zoom,
                extraDetail = heap.maxMemory() >= (256L shl 20) && headroom >= (72L shl 20))
            grid.render(frame.pose,frame.stretch,raster,recorded,fix,frame.contours,frame.slope,
                landscape=frame.landscape,details=context.takeIf { frame.details },
                uiScale=density*raster.width/frame.size.width) { ensureActive() }
                .asImageBitmap()
        }
        snapshotFlow { current() }.filter { it.size.width > 0 && it.size.height > 0 }
            .conflate().collect { frame ->
                pending?.cancel()
                // A new recorded point at a stationary camera must not flash
                // a lower-resolution mesh or re-run the gesture settling delay.
                if (sharp && frame == lastSharp) {
                    bitmap.value = draw(frame,false)
                    return@collect
                }
                sharp = false
                bitmap.value = draw(frame,true)
                pending = launch {
                    delay(150)
                    if (current() == frame) {
                        val result = draw(frame,false)
                        if (current() == frame) {
                            bitmap.value = result
                            lastSharp = frame
                            sharp = true
                        }
                    }
                }
            }
    }
    androidx.activity.compose.BackHandler(fullscreen) { fullscreen = false }
    fun reset() {
        pose = TerrainPose()
        stretch = 1f
        panOnly = false
    }
    Column(Modifier.fillMaxSize()) {
        if (!fullscreen) Top("Medan 3D", action = {
            Glyph(I.Refresh,"Atur ulang",card,click = ::reset)
        })
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val side = maxWidth > maxHeight && maxWidth >= 540.dp
            val paneW = if (!fullscreen && side) (maxWidth*.40f).coerceAtMost(390.dp) else 0.dp
            val paneH = if (!fullscreen && !side) (maxHeight*.40f).coerceAtMost(340.dp) else 0.dp
            Box(Modifier.fillMaxSize().padding(end=paneW,bottom=paneH)
                .background(Brush.verticalGradient(if (landscape)
                    listOf(Color(0xffa2c8dc),Color(0xffe0ebe9),soft)
                    else listOf(soft,MaterialTheme.colorScheme.background)))
                .onSizeChanged { viewport = it }.terrainGestures(panOnly,{ pose }) { pose = it },
                contentAlignment = Alignment.Center) {
                val error = model?.exceptionOrNull()
                if (error != null) Box(Modifier.padding(24.dp)) {
                    Note(error.message ?: "Medan belum tersedia.",true)
                } else if (!ready) CircularProgressIndicator()
                else Canvas(Modifier.fillMaxSize(), contentDescription = "Relief 3D") {
                    val image = bitmap.value ?: return@Canvas
                    drawImage(image, dstSize = IntSize(size.width.roundToInt(),size.height.roundToInt()),
                        filterQuality = if (image.width > size.width) FilterQuality.Medium else FilterQuality.Low)
                }
                if (grid != null) {
                    val step by remember(grid) { derivedStateOf { contourInterval(grid.radius,pose.zoom,grid.detailed) } }
                    Column(Modifier.align(Alignment.TopStart).padding(12.dp),verticalArrangement=tight) {
                        Row(Modifier.background(card,pill).padding(3.dp)) {
                            for (name in listOf("Bentang","Ikhtisar")) {
                                val on = landscape == (name=="Bentang")
                                Box(Modifier.clip(pill).background(if (on) accent else card)
                                    .clickable { landscape = name=="Bentang" }
                                    .heightIn(min = 38.dp).padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center) {
                                    Txt(name,12,if (on) MaterialTheme.colorScheme.onPrimary else ink,bold)
                                }
                            }
                        }
                        Tag((if (sharp) "HD  •  " else "") + num(zoomLabel,1) + "×",ink,card)
                        if (contours) Tag("Kontur $step m",ink,card)
                        if (slope) Tag("Lereng • derajat",ink,card)
                    }
                    Column(Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .verticalScroll(rememberScrollState()),verticalArrangement=tight) {
                        Glyph(if (fullscreen) I.FullscreenExit else I.Fullscreen,
                            if (fullscreen) "Keluar layar penuh" else "Layar penuh",card) { fullscreen = !fullscreen }
                        Glyph(I.Add,"Perbesar medan",card) { pose = pose.zoomBy(1.6f) }
                        Glyph(I.Remove,"Perkecil medan",card) { pose = pose.zoomBy(1/1.6f) }
                        Glyph(if (panOnly) Icons.AutoMirrored.Outlined.RotateRight else I.OpenWith,
                            if (panOnly) "Mode putar" else "Mode geser",
                            if (panOnly) accent else card, if (panOnly) MaterialTheme.colorScheme.onPrimary else accent) {
                            panOnly = !panOnly
                        }
                        if (fullscreen) {
                            Glyph(I.Terrain,"Warna lereng",if (slope) Pine else card,
                                if (slope) white else accent) { slope = !slope }
                            Glyph(I.Layers,"Garis kontur 3D",if (contours) Pine else card,
                                if (contours) white else accent) { contours = !contours }
                            Glyph(I.Refresh,"Atur ulang",card,click = ::reset)
                        }
                    }
                    val credit = landscape && features && context != null
                    if (credit) MapCredit(10)
                    Box(Modifier.align(Alignment.BottomStart)
                        .padding(start=12.dp,end=68.dp,bottom=if (credit) 46.dp else 10.dp)) {
                        if (slope) Box(Modifier.background(card,small).padding(9.dp)) { TerrainKey(grid,true) }
                        else Tag(if (panOnly) "Geser • cubit untuk zoom" else "Putar • geser dua jari",accent,card)
                    }
                }
            }
            if (!fullscreen) {
                val panel = if (side) Modifier.align(Alignment.CenterEnd).width(paneW).fillMaxHeight()
                    else Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(paneH)
                Column(panel.verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=gap) {
                    Txt(session?.name ?: route?.name ?: d.extra.takeUnless { it == "Pusat peta" || it.isBlank() }
                        ?: coords(center),16,ink,bold,lines=1)
                    if (grid != null) {
                        Metrics("Area fokus" to km(grid.radius*2), "Terendah" to meters(grid.low.toDouble()),
                            "Tertinggi" to meters(grid.high.toDouble()))
                        Choices(listOf("Ketinggian", "Kemiringan"), if (slope) 1 else 0) { slope = it == 1 }
                        if (!slope) TerrainKey(grid,false,landscape)
                        else Sub("Kemiringan permukaan dalam derajat. Warna tidak menunjukkan keamanan atau kemiringan jalur GPX.")
                        SwitchRow("Garis kontur 3D",contours,
                            "Interval otomatis sesuai zoom. Setiap garis kelima lebih tebal.") { contours = it }
                        if (selected != null && (points.isNotEmpty() || recorded.isNotEmpty())) {
                            SwitchRow("Seluruh jalur", whole, "Matikan untuk kembali ke titik yang dipilih.") {
                                whole = it
                                reset()
                            }
                        }
                        if (landscape && context != null) {
                            SwitchRow("Detail peta",features,"Biru untuk aliran air, cokelat untuk setapak dan trek. Cakupan terbatas.") {
                                features = it
                            }
                            if (features && context.limited) Sub("Sebagian detail tidak tersedia pada cakupan ini.")
                        } else if (landscape) Sub("Detail peta belum tersedia untuk medan ini.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt("Skala tinggi",14,ink,bold,Modifier.weight(1f))
                            Txt(num(stretch,1)+"×",14,accent,bold)
                        }
                        Slider(stretch,{ stretch=it },valueRange=.5f..2.8f)
                    }
                    if (points.isNotEmpty()) Sub((if (slope) "Nila" else "Oranye") + " • GPX mengikuti medan. Elevasi di berkas tetap utuh.")
                    if (session != null) {
                        Sub("Hijau • jejak aktual" + if (active) "    Biru • GPS terkini" else "")
                        if (fix!=null && distance(fix,center)>radius) Sub("Posisi mungkin di luar bidang. Buka kembali untuk memusatkan.",color=warn)
                    }
                    Sub("Ketuk dua kali untuk zoom. Putar dan miringkan dengan satu jari. Geser dengan dua jari atau pilih mode geser.")
                    Sub("Jarak sampel elevasi di pusat sekitar " + (if (grid?.detailed == true) "38 m." else "153 m."))
                    Sub("Detail berkurang di kejauhan. Gunakan peta 2D untuk navigasi.")
                }
            }
        }
    }
}

@Composable
private fun TerrainKey(grid: TerrainScene, slope: Boolean, landscape: Boolean = false) {
    val shades = if (slope) slopeTones else if (landscape) landscapeTones else heightTones
    val brush = remember(slope,landscape) { Brush.horizontalGradient(shades.map { Color(it) }) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Spacer(Modifier.fillMaxWidth().height(8.dp).background(brush,pill))
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
            if (slope) slopeStops.forEach { Txt("$it°" + if (it == 50) "+" else "",11,ink,bold) }
            else {
                Sub("0 m")
                Sub(meters(grid.colorCeiling/2.0))
                Sub(meters(grid.colorCeiling.toDouble()))
            }
        }
    }
}
