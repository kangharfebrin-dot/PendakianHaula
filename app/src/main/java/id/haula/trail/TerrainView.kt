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
    val landscape: Boolean, val details: Boolean, val size: IntSize,
    val marker: FlightMarker?, val moving: Boolean, val camera:TourCamera?,val leg:Int, val sun:SunRay?)
private val terrainState = Saver<TerrainPose, FloatArray>(
    save = { floatArrayOf(it.angle,it.tilt,it.zoom,it.x,it.y) },
    restore = { TerrainPose(it[0],it[1],it[2],it[3],it[4]) },
)

private fun Modifier.terrainGestures(
    panOnly: Boolean, flight: RoutePlayer?, pose: () -> TerrainPose, change: (TerrainPose) -> Unit,
) = pointerInput(flight) {
    detectTapGestures(onDoubleTap = { tap ->
        val p = pose()
        val unit = min(size.width,size.height).coerceAtLeast(1)
        val factor = if (p.zoom >= 7.99f) 1f/p.zoom else 2f
        change(p.move((tap.x-size.width*.5f)/unit,(tap.y-size.height*.5f)/unit,0f,0f,factor,0f))
    })
}.pointerInput(panOnly,flight) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var many = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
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
    val route = lib.trail(session?.navigationId ?: d.id)
    val live by db.live.collectAsStateWithLifecycle()
    val active = session != null && !session.done
    val archived by produceState<List<Geo>>(emptyList(),session?.end) {
        if (session?.done == true) value = db.path(session.id)
    }
    val recorded = if (active) live.points else archived
    val fix = if (active && session?.paused != true && currentRecordedPosition(live)) live.fix else null
    val points = route?.points.orEmpty()
    val flightPoints = if (session?.done == true && archived.size > 1) archived else points
    val flight = rememberFlightRoute(flightPoints,d)
    val index = flight?.first
    var split by rememberSaveable { mutableStateOf(d.tool=="H07") }
    var photoPreview by rememberSaveable {mutableStateOf(d.tool=="E04")}
    var cameraMode by rememberSaveable { mutableIntStateOf(when(d.tool) {"H19"->1;"H20"->2;else->0}) }
    var lighting by rememberSaveable { mutableStateOf(d.tool in listOf("H21","H22","H28")) }
    var day by rememberSaveable { mutableStateOf(today()) }
    var zone by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(420) }
    var linked by remember { mutableStateOf<HaulaMap?>(null) }
    val player = if (index != null) rememberPlayer(index,flight.second,if (split) linked else null) else null
    var engaged by rememberSaveable { mutableStateOf(cameraMode>0) }
    var frozen by remember { mutableStateOf<Geo?>(null) }
    var windowOrigin by remember(player) { mutableStateOf<Geo?>(null) }
    val flying = player != null && engaged
    fun pivot() = if (!flying) null else frozen ?: player?.head?.value?.at
    LaunchedEffect(player,flying) {
        if (!flying) {
            windowOrigin=null
            return@LaunchedEffect
        }
        snapshotFlow { pivot() }.filterNotNull().collect { at ->
            windowOrigin = nextSceneCenter(windowOrigin,at)
        }
    }
    MeasureMapFrames(if (player?.playing == true) MapTask.FLY else MapTask.TERRAIN)
    val selected = d.at?.takeIf { d.extra == "Titik jalur" || d.extra == "Pusat peta" }
    var whole by rememberSaveable { mutableStateOf(false) }
    val focus = if (flying) windowOrigin else selected.takeUnless { whole }
    val bounds = remember(route,archived,d,recorded.isEmpty()) { points+recorded+listOfNotNull(fix) }
    val center = remember(bounds,d,focus) {
        focus ?: if (bounds.isEmpty()) d.at ?: v.mapCenter else Geo(
            (bounds.minOf { it.lat } + bounds.maxOf { it.lat }) / 2,
            (bounds.minOf { it.lon } + bounds.maxOf { it.lon }) / 2,
        )
    }
    val radius = remember(bounds,center,focus,flying) {
        when {
            flying -> FLY_RADIUS
            focus != null -> if (d.extra == "Pusat peta") 3250.0 else 1900.0
            bounds.size < 2 -> 5500.0
            else -> (bounds.maxOf { distance(it,center) } * 1.12).coerceIn(1750.0,100000.0)
        }
    }
    val model by produceState<Result<Triple<TerrainScene,TerrainDetails?,EarthDrape?>>?>(null,center,radius,points) {
        // The old scene keeps drawing while the upcoming one is built.
        // A discontinuity in the GPX waits for its own terrain below.
        value = withContext(Dispatchers.Default) {
            runCatching {
                val grid = TerrainScene(checkNotNull(db.terrain) { "Data elevasi tidak terbaca." },
                    center,radius,points,surroundings = true) { ensureActive() }
                val detail = try {
                    grid.readDetails(db.ctx.assets,db.peaks.value,route?.pins.orEmpty()) { ensureActive() }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) { null }
                val photo = try {
                    db.earth?.drape(center,radius)
                } catch (e:CancellationException) { throw e } catch (_:Exception) { null }
                ensureActive()
                Triple(grid,detail,photo)
            }
        }
    }
    var landscape by rememberSaveable { mutableStateOf(true) }
    var features by rememberSaveable { mutableStateOf(true) }
    var pose by rememberSaveable(stateSaver = terrainState) { mutableStateOf(TerrainPose()) }
    var stretch by rememberSaveable { mutableFloatStateOf(1f) }
    var contours by rememberSaveable { mutableStateOf(true) }
    var slope by rememberSaveable { mutableStateOf(d.tool=="H25") }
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
    val drape=model?.getOrNull()?.third
    val photo=photoPreview || lib.profile.field.photoTerrain
    val textured=photo && drape!=null && !slope && landscape
    val budget = remember { RenderBudget() }
    val smoother=remember { TourSmoother() }
    val critical=lib.profile.field.critical && live.battery in 0..lib.profile.lowBattery
    val ray=remember(lighting,center,day,minutes,zone) {
        if (lighting) sunAt(center,java.time.LocalDate.parse(day),minutes,timeZoneAt(zone)) else null
    }
    val sunlight=rememberUpdatedState(ray)
    val lowRam = remember { db.ctx.getSystemService(android.app.ActivityManager::class.java).isLowRamDevice }
    var saving by remember { mutableStateOf(db.ctx.powerSaveOn()) }
    DisposableEffect(db) {
        val power = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context,intent: android.content.Intent) {
                saving = db.ctx.powerSaveOn()
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(db.ctx,power,
            android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { db.ctx.unregisterReceiver(power) }
    }
    val waiting by remember(grid,player,flying) { derivedStateOf {
        val at = if (!flying) null else frozen ?: player?.head?.value?.at
        at != null && (grid == null || grid.radius != FLY_RADIUS || distance(grid.center,at) > .94*grid.radius)
    } }
    SideEffect {
        player?.waitingForScene = waiting
        player?.maxSpeed = when(cameraMode) {
            2 -> 5.0
            1 -> 48.0 / max(1f,pose.zoom)
            else -> 135.0 / max(1f,pose.zoom)
        }
    }
    LaunchedEffect(model?.exceptionOrNull()) {
        if (model?.isFailure == true) player?.stop()
    }
    // Do not queue a render per event. Finish the in-flight preview, take only
    // the latest pose, and cancel high resolution work if the camera moves again.
    LaunchedEffect(grid,recorded,fix,density,player,index,saving,critical,photo,drape) {
        if (grid == null) { bitmap.value = null; lastSharp = null; sharp = false; return@LaunchedEffect }
        var pending: Job? = null
        fun current() = TerrainFrame(pose,stretch,contours,slope,landscape,features,viewport,
            if (engaged && player != null) index?.marker(player.head.value,frozen) else null,
            player?.playing == true,
            if (engaged && player!=null && frozen==null) index?.tour(player.head.value,cameraMode,pose.zoom) else null,
            player?.head?.value?.segment ?: 0,sunlight.value)
        suspend fun draw(frame: TerrainFrame, fast: Boolean): ImageBitmap = withContext(Dispatchers.Default) {
            val heap = Runtime.getRuntime()
            val headroom = heap.maxMemory() - heap.totalMemory() + heap.freeMemory()
            val tour=smoother.advance(frame.camera,frame.leg,System.nanoTime(),frame.moving)
            val view=if (tour==null) frame.pose else TerrainPose(tour.angle,tour.tilt,tour.zoom)
            val walk=tour?.walking==true
            val raster = budget.choose(frame.size.width,frame.size.height,fast,view.zoom,
                heap.maxMemory() shr 20,headroom shr 20,lowRam,saving || critical)
            val start = System.nanoTime()
            val result = grid.render(view,if (walk) 1f else frame.stretch,raster,recorded,fix,frame.contours,frame.slope,
                landscape=walk || frame.landscape,details=context.takeIf { frame.details && !critical },
                uiScale=density*raster.width/frame.size.width,flight=frame.marker,sun=frame.sun,walking=walk,
                drape=drape.takeIf { photo && !critical }) { ensureActive() }
                .asImageBitmap()
            if (fast) budget.observe(System.nanoTime()-start)
            result
        }
        snapshotFlow { current() }.filter { it.size.width > 0 && it.size.height > 0 }
            .conflate().collect { frame ->
                pending?.cancel()
                if (frame.marker?.let { distance(it.pivot,grid.center) > grid.radius*.94 || grid.radius != FLY_RADIUS } == true) {
                    sharp=false
                    return@collect
                }
                // A new recorded point at a stationary camera must not flash
                // a lower-resolution mesh or re-run the gesture settling delay.
                if (!frame.moving && sharp && frame == lastSharp) {
                    bitmap.value = draw(frame,false)
                    return@collect
                }
                sharp = false
                bitmap.value = draw(frame,true)
                if (frame.moving) return@collect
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
    fun followFlight() {
        if (player == null) return
        val at = player.head.value.at
        windowOrigin=nextSceneCenter(windowOrigin,at)
        frozen=null
        engaged=true
        player.follow()
        if (split && !player.playing) linked?.move(at)
        pose=pose.copy(x=0f,y=0f)
    }
    val activeFlight = player.takeIf { engaged }
    fun detach() {
        if (activeFlight==null) player?.freeCamera()
        if (activeFlight?.following == true) {
            frozen=activeFlight.head.value.at
            activeFlight.freeCamera()
        }
    }
    fun reset() {
        player?.stop()
        frozen=null
        engaged=false
        pose = TerrainPose()
        stretch = 1f
        panOnly = false
        cameraMode=0
        split=false
        lighting=false
    }
    Column(Modifier.fillMaxSize()) {
        if (!fullscreen) Top("Medan 3D", action = {
            Glyph(I.Public,"Lihat di Bumi",card) {
            player?.stop()
            v.push(Screen.EARTH_VIEW,d.id,"dekat",pivot() ?: center,if(flying)player?.head?.value?.index else null)
        }
        if (player!=null) Glyph(I.Splitscreen,if(split) "Tutup peta 2D" else "Bagi layar 2D dan 3D",if(split) soft else card) {
                split=!split
            }
            Glyph(I.Refresh,"Atur ulang",card,click = ::reset)
        })
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val side = maxWidth > maxHeight && maxWidth >= 540.dp
            val paneW = if (!fullscreen && side) (maxWidth*.40f).coerceAtMost(390.dp) else 0.dp
            val paneH = if (!fullscreen && !side) (maxHeight*.40f).coerceAtMost(340.dp) else 0.dp
            val divided=split && index!=null && player!=null
            val sideSplit=divided && side
            val splitWidth=if (sideSplit) (maxWidth-paneW)*.38f else 0.dp
            val splitHeight=if (divided && !side) (maxHeight-paneH)*.36f else 0.dp
            if (split && index!=null && player!=null) {
                val splitBox=if (sideSplit) Modifier.width(splitWidth).fillMaxHeight()
                    else Modifier.height(splitHeight).fillMaxWidth()
                Box(splitBox) {
                    MapSurface(Scene(lib.profile,reference=flightPoints,pins=route?.pins.orEmpty(),
                        dark=card.luminance()<.4f,guides=true,previewTools=true),Modifier.fillMaxSize(),
                        remember(index) {player.head.value.at},15,fitInitially=false,simple=true,
                        onPan=::detach,ready={ linked=it })
                    if (!player.following) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                        Glyph(I.MyLocation,"Ikuti di dua peta",card,click=::followFlight)
                    }
                }
                DisposableEffect(Unit) { onDispose { linked=null } }
            }
            Box(Modifier.fillMaxSize().padding(start=splitWidth,top=splitHeight,end=paneW,bottom=paneH)
                .background(Brush.verticalGradient(if (landscape)
                    listOf(Color(0xffa2c8dc),Color(0xffe0ebe9),soft)
                    else listOf(soft,MaterialTheme.colorScheme.background)))
                .onSizeChanged { viewport = it }.terrainGestures(panOnly,activeFlight,{ pose }) { next ->
                    detach()
                    pose=next
                },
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
                if (waiting && ready) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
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
                        if (contours && cameraMode==2 && flying && frozen==null) Tag("Kontur ${if(grid.detailed) 5 else 10} m",ink,card)
                        else if (contours && !divided) Tag("Kontur $step m",ink,card)
                    if (cameraMode!=0 && flying && frozen==null && !divided) Tag(if(cameraMode==2) "Mata • 1,7 m" else "Terbang",ink,card)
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
                            if (drape!=null) Glyph(I.SatelliteAlt,"Citra medan",if (textured) Pine else card,
                                if(textured) white else accent) {
                                slope=false
                                landscape=true
                                photoPreview=false
                                db.fieldEdit { it.copy(photoTerrain=!textured) }
                            }
                            Glyph(I.Terrain,"Warna lereng",if (slope) Pine else card,
                                if (slope) white else accent) { slope = !slope }
                            Glyph(I.Layers,"Garis kontur 3D",if (contours) Pine else card,
                                if (contours) white else accent) { contours = !contours }
                            Glyph(I.Refresh,"Atur ulang",card,click = ::reset)
                        }
                    }
                    val credit = landscape && features && context != null
                    val controls = player != null && index != null
                    if (credit || textured) MapCredit(if (controls) 66 else 10,textured && !critical)
                    if (player != null && index != null) {
                        FlightBar(index,player,engaged,{
                            if (player.head.value.along >= index.distance) player.seek(index.point(0.0))
                            followFlight()
                            player.toggle()
                        },::followFlight,::detach)
                    }
                    if (!controls || (slope && !flying && !side)) Box(Modifier.align(Alignment.BottomStart)
                        .padding(start=12.dp,end=68.dp,bottom=((if (credit) 46 else 10)+if (controls) 56 else 0).dp)) {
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
                        if (textured && !critical) {
                            val source=drape?.images?.firstOrNull()?.pixels
                            if (source!=null) Sub("Citra Sentinel-2 • ${source.tile.yearsLabel} • sekitar ${(11520.0/source.w).roundToInt()} m per piksel di area terpilih. Warna relief di luar batas citra.")
                        } else if (!slope) TerrainKey(grid,false,landscape)
                        else Sub("Kemiringan permukaan dalam derajat. Warna tidak menunjukkan keamanan atau kemiringan jalur GPX.")
                        if (engaged && index != null && player != null) {
                            FlightSeek(index,player) { sample ->
                                player.seek(sample,center=true)
                                followFlight()
                            }
                        }
                        SwitchRow("Garis kontur 3D",contours,
                            "Interval otomatis sesuai zoom. Setiap garis kelima lebih tebal.") { contours = it }
                        if (player!=null && index!=null) {
                            InlineChoices(listOf("Bebas","Terbang","Sudut mata"),cameraMode) { mode->
                                cameraMode=mode
                                if (mode>0) {
                                    landscape=true
                                    followFlight()
                                }
                            }
                            if (cameraMode>0) Sub(if (cameraMode==2)
                                "Simulasi 1,7 m di atas sampel medan. Skala tinggi 1×. Pohon dan bangunan tidak dimodelkan."
                                else "Kamera menghaluskan belokan dari arah GPX. Geser untuk lepas.")
                        }
                        if(landscape && drape!=null) SwitchRow("Citra satelit 3D",photo,
                            when { critical -> "Warna relief saat baterai kritis."
                                slope -> "Pilih Ketinggian untuk melihat citra."
                                else -> "Tekstur permukaan dari beberapa tanggal. Bentuk medan tetap mengikuti data elevasi."
                            }) { enabled -> photoPreview=false; db.fieldEdit { it.copy(photoTerrain=enabled) } }
                        SwitchRow("Matahari & bayangan",lighting,"Arah cahaya dari tanggal, jam dan bentuk medan.") { lighting=it }
                        if (ray!=null) {
                            DateField("Tanggal simulasi",day) { day=it }
                            Choices(timeZones,zone){zone=it}
                            Txt(timeText(minutes.toLong())+" • "+headingText(ray.bearing)+" • "+num(ray.elevation,1)+"°",14,ink,bold)
                            Slider(minutes.toFloat(),{ minutes=(it/5).roundToInt()*5 },valueRange=0f..1435f)
                            SunPanel(if (engaged) player?.readout?.at ?: grid.center else grid.center,ray,player?.playing==true)
                        }
                        if (player!=null && index!=null) CrossPanel(index,player)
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
                    val area = if (flying) frozen ?: player?.readout?.at ?: center else center
                    DensityNote(area)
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
