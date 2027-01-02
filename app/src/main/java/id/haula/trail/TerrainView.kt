package id.haula.trail

import androidx.compose.foundation.*
import androidx.core.graphics.withScale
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

private data class TerrainImage(val surface:android.graphics.Bitmap,val ink:android.graphics.Picture,
    val start:Long,val full:Boolean,val pose:TerrainPose,val lens:GroundView?,val divider:Float)
private data class TerrainFrame(val pose: TerrainPose, val stretch: Float, val contours: Boolean, val slope: Boolean,
    val landscape: Boolean, val details: Boolean, val size: IntSize,
    val marker: FlightMarker?, val moving: Boolean, val camera:TourCamera?,val leg:Int, val sun:SunRay?,val rejoin:TerrainReturn?,val aspect:Boolean,val divider:Float)
private val terrainState = Saver<TerrainPose, FloatArray>(
    save = { floatArrayOf(it.angle,it.tilt,it.zoom,it.x,it.y) },
    restore = { TerrainPose(it[0],it[1],it[2],it[3],it[4]) },
)

private fun Modifier.terrainGestures(
    panOnly:Boolean, flight:RoutePlayer?, pose:()->TerrainPose, trim:(Float,Float)->Unit,
    inspect:State<(Float,Float)->Unit>,change:(TerrainPose)->Unit,
) = pointerInput(flight) {
    detectTapGestures(onLongPress={ tap->inspect.value(tap.x/size.width,tap.y/size.height) },onDoubleTap = { tap ->
        val p = pose()
        val unit = min(size.width,size.height).coerceAtLeast(1)
        val factor = if (p.zoom >= 7.99f) 1f/p.zoom else 2f
        if (flight?.following==true) trim(factor,0f)
        else change(p.move((tap.x-size.width*.5f)/unit,(tap.y-size.height*.5f)/unit,0f,0f,factor,0f))
    })
}.pointerInput(panOnly,flight) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var many = false
        var shifted=androidx.compose.ui.geometry.Offset.Zero
        var dragged=false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val count = event.changes.count { it.pressed }
            if (count >= 2) many = true
            if (event.changes.any { it.positionChanged() }) {
                val unit = min(size.width,size.height).coerceAtLeast(1)
                val pan = event.calculatePan()
                shifted+=pan
                if (many || shifted.getDistance()>viewConfiguration.touchSlop) dragged=true
                if(!dragged) continue
                val p = pose()
                if (many && flight?.following==true && shifted.getDistance()<=viewConfiguration.touchSlop*3) {
                    if(count>1) trim(event.calculateZoom(),event.calculateRotation())
                } else if (panOnly || many) {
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
    val graphics=lib.profile.field.graphics
    val pressure=graphicsPressure(graphics,MapTask.TERRAIN)
    val reduced=pressure>=2
    val busy by db.recording.collectAsStateWithLifecycle()
    val gpu=remember { SurfaceFilter() }
    var panorama by rememberSaveable { mutableStateOf(false) }
    var rotation by remember { mutableFloatStateOf(0f) }
    val session = lib.hikes.firstOrNull { it.id == d.id }
    val route = lib.trail(session?.navigationId ?: d.id)
    val live by db.live.collectAsStateWithLifecycle()
    val active = session != null && !session.done
    val archived by produceState<List<Geo>>(emptyList(),session?.end) {
        if (session?.done == true) value = db.path(session.id)
    }
    val recorded = if (active) live.points else archived
    val fix = if (active) live.fix else null
    val stale=active && fix!=null && (session?.paused==true || !currentRecordedPosition(live))
    var gpsCenter by remember { mutableStateOf<Geo?>(null) }
    val points = route?.points.orEmpty()
    val flightPoints = if (session?.done == true && archived.size > 1) archived else points
    val flight = rememberFlightRoute(flightPoints,d)
    val index = flight?.first
    var split by rememberSaveable { mutableStateOf(d.tool=="H07") }
    var photoPreview by rememberSaveable {mutableStateOf(d.tool=="E04")}
    val preference=when(graphics.camera) { 0->5;1->4;2->1;3->2;4->3;in 6..9->graphics.camera;else->0 }
    var cameraMode by rememberSaveable { mutableIntStateOf(when(d.tool) {"H19"->1;"H20"->2;else->preference}) }
    var lighting by rememberSaveable { mutableStateOf(graphics.sun || d.tool in listOf("H21","H22","H28")) }
    var day by rememberSaveable { mutableStateOf(today()) }
    var zone by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(if(graphics.sun) java.time.LocalTime.now().let { it.hour*60+it.minute } else 420) }
    var linked by remember { mutableStateOf<HaulaMap?>(null) }
    val player = if (index != null) rememberPlayer(index,flight.second,if (split) linked else null, pins=route?.pins.orEmpty()) else null
    var engaged by rememberSaveable { mutableStateOf(d.tool in listOf("H19","H20") || d.routeCursor!=null && followView(cameraMode)) }
    var showHead by rememberSaveable { mutableStateOf(engaged || d.routeCursor!=null) }
    var frozen by remember { mutableStateOf<Geo?>(null) }
    var releasedLeg by remember(player) { mutableIntStateOf(-1) }
    var rejoin by remember(player) { mutableStateOf<TerrainReturn?>(null) }
    var nominalZoom by rememberSaveable { mutableFloatStateOf(-1f) }
    var yaw by rememberSaveable { mutableFloatStateOf(0f) }
    var windowOrigin by remember(player) { mutableStateOf<Geo?>(null) }
    val flying = player != null && engaged
    fun pivot():Geo? {
        if (!flying) return null
        val head=player.head.value
        return frozen ?: rejoin?.pivot(head) ?: head.at
    }
    val transition=rejoin
    LaunchedEffect(transition?.start,transition?.origin,transition?.segment) {
        val start=transition ?: return@LaunchedEffect
        val tick=withFrameNanos { it }
        do {
            val now=withFrameNanos { it }
            val t=(now-tick)/350_000_000f
            rejoin=if(t<1f) start.copy(progress=t) else null
        } while (t<1f)
    }
    LaunchedEffect(player,flying) {
        if (!flying) {
            windowOrigin=null
            return@LaunchedEffect
        }
        snapshotFlow { pivot() }.filterNotNull().collect { at ->
            val next=nextSceneCenter(windowOrigin,at)
            if(next!=windowOrigin) {
                val cursor=player?.head?.value
                val ahead=if (player?.playing==true && cursor!=null && index!=null && frozen==null)
                    index.ahead(cursor,player.reverse,FLY_RADIUS*.21).at else null
                windowOrigin=if(ahead!=null && distance(at,ahead)<FLY_RADIUS*.24) ahead else at
            }
        }
    }
    val task=if(player?.playing==true) MapTask.FLY else MapTask.TERRAIN
    MeasureMapFrames(task)
    val stats=activeFrames(task)
    val touch=remember { LongArray(1) }
    val selected = d.at?.takeIf { d.extra == "Titik jalur" || d.extra == "Pusat peta" }
    // Reserve the lower part of the viewport for the transport bar.
    // A near top-down perspective keeps both route ends in the usable space.
    val routeOverview=remember { TerrainPose(0f,79f,.74f,0f,-.035f) }
    var whole by rememberSaveable { mutableStateOf(cameraMode==5 && flightPoints.size>1) }
    val focus = if (flying) windowOrigin else gpsCenter ?: selected.takeUnless { whole }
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
        value = withContext(DrawingQueue.spare) {
            runCatching {
                val grid = TerrainScene(checkNotNull(db.terrain) { "Data elevasi tidak terbaca." },
                    center,radius,points,surroundings = true) { ensureActive() }
                grid.summit // cache on the bounded background worker before publishing this scene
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
    var pose by rememberSaveable(stateSaver = terrainState) {
        mutableStateOf(if (whole && cameraMode==5) routeOverview else TerrainPose(angle=d.viewAngle?.toFloat() ?: -26f,
            tilt=d.viewPitch?.let { (90.0-it).toFloat().coerceIn(12f,86f) } ?: 39f,
            zoom=d.viewSpan?.takeIf { it>0 }?.let { (radius*2.45/it).coerceIn(.6,8.0).toFloat() } ?: 1f))
    }
    LaunchedEffect(panorama,graphics,pressure) {
        if (panorama) {
            val start=withFrameNanos { it }
            val gate=FrameGate()
            while (isActive) {
                val t=withFrameNanos { it }
                if (!gate.allow(t,graphics.intervalAt(pressure))) continue
                rotation=signedAngle((t-start)/1e9*8.0).toFloat()
            }
        }
    }
    var stretch by rememberSaveable { mutableFloatStateOf(1f) }
    var contours by rememberSaveable { mutableStateOf(true) }
    var slope by rememberSaveable { mutableStateOf(d.tool=="H25") }
    var aspect by rememberSaveable { mutableStateOf(false) }
    var compare by rememberSaveable { mutableFloatStateOf(-1f) }
    var panOnly by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(graphics.full) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val bitmap = remember { mutableStateOf<TerrainImage?>(null) }
    val ready by remember { derivedStateOf { bitmap.value != null } }
    var sharp by remember { mutableStateOf(false) }
    var lastSharp by remember { mutableStateOf<TerrainFrame?>(null) }
    val zoomLabel by remember { derivedStateOf { (pose.zoom*10).roundToInt()/10.0 } }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val grid = model?.getOrNull()?.first
    val context = model?.getOrNull()?.second
    val drape=model?.getOrNull()?.third
    val photo=photoPreview || lib.profile.field.photoTerrain
    val textured=(photo || compare>=0) && drape!=null && !slope && !aspect && landscape
    val budget = remember(graphics.fps,pressure,graphics.quality) { RenderBudget(graphics.intervalAt(pressure)) }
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
        player?.autoReturnAllowed=followView(cameraMode) && !panorama
        player?.maxSpeed = when(cameraMode) {
            2 -> 5.0
            1,3,7,8 -> 48.0 / max(1f,pose.zoom)
            else -> 135.0 / max(1f,pose.zoom)
        }
    }
    LaunchedEffect(model?.exceptionOrNull()) {
        if (model?.isFailure == true) player?.stop()
    }
    // Do not queue a render per event. Finish the in-flight preview, take only
    // the latest pose, and cancel high resolution work if the camera moves again.
    LaunchedEffect(grid,recorded,fix,stale,density,player,index,saving,critical,photo,drape,graphics,pressure,busy) {
        if (grid == null) { bitmap.value = null; lastSharp = null; sharp = false; return@LaunchedEffect }
        var pending: Job? = null
        fun current() = TerrainFrame(pose,stretch,contours,slope,landscape,features,viewport,
            if(panorama) FlightMarker(grid.center,grid.center,null)
            else if (engaged && player!=null) index?.marker(player.head.value,pivot(),player.reverse)
            else if(showHead && player!=null && index!=null) index.marker(player.head.value,grid.center,player.reverse) else null,
            player?.playing == true || panorama || rejoin!=null,
            if (panorama) TourCamera(pose.angle+rotation,4f,pose.zoom,true)
            else if (engaged && player!=null && frozen==null) index?.tour(player.head.value,cameraMode,
                    (pose.zoom*2.0.pow(player.zoomBias)).toFloat().coerceIn(.6f,8f),player.reverse,
                    if(cameraMode==9) grid.summit else null)?.let {
                val camera=it.copy(angle=signedAngle((it.angle+yaw).toDouble()).toFloat())
                grid.aim(player.head.value.at,camera)
            } else null,
            player?.head?.value?.segment ?: 0,sunlight.value,rejoin,aspect,
            if(landscape && !slope && !aspect && !critical && drape!=null) compare else -1f)
        val draft=DraftImage()
        fun present(image:TerrainImage) {
            draft.publish(image.surface)
            bitmap.value=image
        }
        suspend fun draw(frame: TerrainFrame, fast: Boolean): TerrainImage = withContext(DrawingQueue.active(busy)) {
            val heap = Runtime.getRuntime()
            val headroom = heap.maxMemory() - heap.totalMemory() + heap.freeMemory()
            val tour=smoother.advance(frame.camera,frame.leg,System.nanoTime(),frame.moving)
            val wanted=if (tour==null) frame.pose else TerrainPose(tour.angle,tour.tilt,tour.zoom)
            val view=frame.rejoin?.takeIf { it.segment==frame.leg && tour?.walking!=true }?.view(wanted) ?: wanted
            val walk=tour?.walking==true
            val raster = budget.choose(frame.size.width,frame.size.height,fast,view.zoom,
                heap.maxMemory() shr 20,headroom shr 20,lowRam,reduced || (saving && graphics.save) || critical,if(fast && pressure==1) 2 else graphics.detail(reduced))
            val start = System.nanoTime()
            val ink=android.graphics.Picture()
            var lens:GroundView?=null
            val result = grid.render(view,if (walk) 1f else frame.stretch,raster,recorded,fix,frame.contours,frame.slope,
                landscape=walk || frame.landscape,details=context.takeIf { frame.details && !critical },
                uiScale=density*raster.width/frame.size.width,flight=frame.marker,sun=frame.sun ?: if(graphics.shadow==2) SunRay(315.0,41.0) else null,walking=walk,
                drape=drape.takeIf { (photo || frame.divider>0) && !critical },overlay=ink,shadow=graphics.shadow,
                aspectMap=frame.aspect,compare=frame.divider,lens={ lens=it },
                hd=graphics.crisp && !reduced,staleFix=stale,
                draft=draft,parallel=!busy && pressure==0 && !lowRam && !critical && !reduced && !saving && graphics.quality!=1 &&
                    headroom>=(72L shl 20)) { ensureActive() }
            if (fast) budget.observe(System.nanoTime()-start)
            TerrainImage(result,ink,start,!fast,view,lens,frame.divider)
        }
        snapshotFlow { current() }.filter { it.size.width > 0 && it.size.height > 0 }
            .conflate().collect { frame ->
                pending?.cancelAndJoin()
                if (!panorama && engaged && frame.marker?.let { distance(it.pivot,grid.center) > grid.radius*.94 || grid.radius != FLY_RADIUS } == true) {
                    sharp=false
                    return@collect
                }
                // A new recorded point at a stationary camera must not flash
                // a lower-resolution mesh or re-run the gesture settling delay.
                if (!frame.moving && sharp && frame == lastSharp) {
                    present(draw(frame,false))
                    return@collect
                }
                sharp = false
                val tick=android.os.SystemClock.uptimeMillis()
                present(draw(frame,true))
                val remaining=graphics.intervalAt(pressure)-(android.os.SystemClock.uptimeMillis()-tick)
                if (remaining>0) delay(remaining)
                if (frame.moving) return@collect
                pending = launch {
                    delay(if(busy) 185 else 115)
                    if (current() == frame) {
                        val result = draw(frame,false)
                        if (current() == frame) {
                            present(result)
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
        panorama=false
        if(cameraMode==5 || cameraMode==0)cameraMode=4
        showHead=true
        val at = player.head.value.at
        gpsCenter=null
        val from=frozen
        if(from!=null && cameraMode!=2 && releasedLeg==player.head.value.segment && distance(from,at)<FLY_RADIUS*.45) {
            rejoin=TerrainReturn(pose,from,player.head.value.segment)
        }
        if (nominalZoom>0) {
            pose=pose.copy(zoom=nominalZoom)
            nominalZoom=-1f
        }
        yaw=0f
        windowOrigin=nextSceneCenter(windowOrigin,at)
        frozen=null
        engaged=true
        player.follow()
        if (split && !player.playing) linked?.move(at)
        pose=pose.copy(x=0f,y=0f)
    }
    DisposableEffect(player) {
        player?.onFollow={ followFlight() }
        onDispose { player?.onFollow=null }
    }
    val activeFlight = player.takeIf { engaged }
    fun detach() {
        panorama=false
        rejoin=null
        if (activeFlight==null) player?.freeCamera()
        if (activeFlight?.following == true) {
            nominalZoom=pose.zoom
            bitmap.value?.let { pose=it.pose.copy(tilt=it.pose.tilt.coerceIn(12f,86f)) }
            releasedLeg=activeFlight.head.value.segment
            frozen=activeFlight.head.value.at
            activeFlight.freeCamera()
        }
    }
    fun reset() {
        panorama=false
        player?.stop()
        showHead=false
        rejoin=null
        gpsCenter=null
        yaw=0f
        nominalZoom=-1f
        frozen=null
        engaged=false
        pose = TerrainPose()
        stretch = 1f
        panOnly = false
        cameraMode=0
        aspect=false
        compare=-1f
        split=false
        lighting=false
    }
    val idle=idleControls()
    var probe by remember { mutableStateOf<Pair<Geo,FieldSlope?>?>(null) }
    var checking by remember { mutableStateOf<Job?>(null) }
    val scope=rememberCoroutineScope()
    val inspectHit=rememberUpdatedState<(Float,Float)->Unit> { x,y->
        val lens=bitmap.value?.lens
        checking?.cancel()
        checking=scope.launch {
            val result=withContext(DrawingQueue.spare) {
                val at=lens?.hit(x,y)
                if(lens==null || at==null) null else lens.scene.inspect(at) ?: (at to null)
            }
            if(result==null) v.message="Tekan lama pada permukaan yang terlihat."
            else probe=result
        }
    }
    probe?.let { hit->
        GroundInspector(hit,{ probe=null },{
            detach()
            cameraMode=0
            engaged=false
            whole=false
            gpsCenter=hit.first
            pose=pose.copy(x=0f,y=0f,zoom=max(1.8f,pose.zoom))
            probe=null
        })
    }
    Column(Modifier.fillMaxSize()) {
        if (!fullscreen) Top("Medan 3D", action = {
            Glyph(I.Public,"Lihat di Bumi",card) {
                val seen=bitmap.value?.pose ?: pose
                v.changeView(Screen.EARTH_VIEW,d.id,pivot() ?: center,"dekat",seen.angle.toDouble(),
                    radius*2.45/seen.zoom,player?.takeIf { flying || it.playing || it.head.value.index>0 },90.0-seen.tilt,
                    bitmap.value?.let { SceneCarry.of(it.surface,it.ink) })
            }
            if(player!=null) Glyph(I.Map,"Jalur 2D",card) {
                val seen=bitmap.value?.pose ?: pose
                v.changeView(Screen.EXPLORE,d.id,player.head.value.at,if(session?.done==true)"rekaman" else "",
                    seen.angle.toDouble(),radius*2.45/seen.zoom,player)
            }
            if (player!=null) Glyph(I.Splitscreen,if(split) "Tutup peta 2D" else "Bagi layar 2D dan 3D",if(split) soft else card) {
                split=!split
            } else Glyph(I.Refresh,"Atur ulang",card,click = ::reset)
        })
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).tourTouch(player).revealOnTouch(idle)) {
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
                .onSizeChanged { viewport = it }.terrainGestures(panOnly,activeFlight,{
                    if (activeFlight?.following==true && frozen==null) bitmap.value?.pose ?: pose else pose
                }, { factor,turn ->
                    touch[0]=android.os.SystemClock.uptimeMillis()
                    if(factor.isFinite() && factor>0) pose=pose.zoomBy(factor)
                    if(turn.isFinite()) yaw=signedAngle((yaw+turn).toDouble()).toFloat()
                },inspectHit) { next ->
                    touch[0]=android.os.SystemClock.uptimeMillis()
                    detach()
                    pose=next.copy(tilt=next.tilt.coerceIn(12f,86f))
                },
                contentAlignment = Alignment.Center) {
                val error = model?.exceptionOrNull()
                if (error != null) Box(Modifier.padding(24.dp)) {
                    Note(error.message ?: "Medan belum tersedia.",true)
                } else if (!ready) CircularProgressIndicator()
                else Canvas(Modifier.fillMaxSize(), contentDescription = "Relief 3D") {
                    val image = bitmap.value ?: return@Canvas
                    drawIntoCanvas { canvas ->
                        val c=canvas.nativeCanvas
                        gpu.draw(c,image.surface,size.width.roundToInt(),size.height.roundToInt(),if(reduced) 0f else .22f)
                        c.withScale(size.width/image.surface.width,size.height/image.surface.height) {
                            drawPicture(image.ink)
                        }
                        if(image.divider>0f) {
                            for(k in 0..1) {
                                val x=size.width*(if(k==0) image.divider else (1+image.divider)*.5f)
                                drawLine(Color.White.copy(alpha=.86f),androidx.compose.ui.geometry.Offset(x,0f),
                                    androidx.compose.ui.geometry.Offset(x,size.height),2.dp.toPx())
                            }
                        }
                        stats?.picture(image.start,System.nanoTime()-image.start,image.full,touch[0])
                    }
                }
                LayerArrival(d,ready || error!=null)
                if (waiting && ready) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
                if (grid != null) {
                    val step by remember(grid) { derivedStateOf { contourInterval(grid.radius,pose.zoom,grid.detailed) } }
                    if(idle.visible) Column(Modifier.align(Alignment.TopStart).padding(12.dp),verticalArrangement=tight) {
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
                        if (cameraMode!=0 && flying && frozen==null && !divided) Tag(if(cameraMode==2) "Mata • 1,7 m" else terrainCameras[cameraMode],ink,card)
                        if(aspect) Tag("Arah turun lereng",ink,card)
                        else if (slope) Tag("Lereng • derajat",ink,card)
                    }
                    if(!idle.visible) Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                        Glyph(I.MoreHoriz,"Tampilkan alat medan",card) { idle.show() }
                    } else Column(Modifier.align(if(lib.profile.field.hand==1) Alignment.CenterStart else Alignment.TopEnd).padding(10.dp)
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
                        if (fix!=null && fix.valid()) Glyph(I.MyLocation,"Lokasi saya di medan",card) {
                            detach()
                            engaged=false
                            whole=false
                            gpsCenter=Geo(fix.lat,fix.lon)
                            pose=TerrainPose(angle=0f,tilt=62f,zoom=2f)
                            if (stale) v.message="Posisi terakhir • "+dateText(fix.time,"HH:mm:ss")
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
                                if (slope) white else accent) { aspect=false; slope = !slope }
                            Glyph(I.Layers,"Garis kontur 3D",if (contours) Pine else card,
                                if (contours) white else accent) { contours = !contours }
                        }
                        if (fullscreen || player!=null) Glyph(I.Refresh,"Atur ulang",card,click = ::reset)
                    }
                    val credit = landscape && features && context != null
                    val controls = player != null && index != null
                    if (credit || textured) MapCredit(if (controls) 66 else 10,textured && !critical)
                    if (player != null && index != null) {
                        FlightBar(index,player,engaged || showHead,{
                            panorama=false
                            showHead=true
                            if(cameraMode==5) whole=true
                            if(followView(cameraMode)) {
                                followFlight()
                                player.start(followCamera=true)
                            } else player.start(followCamera=false)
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
                        Choices(listOf("Ketinggian", "Kemiringan","Arah"), when { aspect->2; slope->1;else->0 }) {
                            aspect=it==2
                            slope=it==1
                        }
                        SwitchRow("Garis kontur 3D",contours,
                            "Interval otomatis sesuai zoom. Setiap garis kelima lebih tebal.") { contours=it }
                        Sub("Tekan lama di medan untuk melihat tinggi, kemiringan dan arah lereng.")
                        if(aspect) Sub("Arah menurun • biru utara, kuning timur, merah selatan, hijau barat. Datar berwarna kelabu.")
                        else if (textured && !critical) {
                            val source=drape?.images?.firstOrNull()?.pixels
                            if (source!=null) Sub("Citra Sentinel-2 • ${source.tile.yearsLabel} • sekitar ${(11520.0/source.w).roundToInt()} m per piksel di area terpilih. Warna relief di luar batas citra.")
                        } else if (!slope) TerrainKey(grid,false,landscape)
                        else Sub("Kemiringan permukaan dalam derajat. Warna tidak menunjukkan keamanan atau kemiringan jalur GPX.")
                        if(landscape && drape!=null && !slope && !aspect && !critical) {
                            SwitchRow("Bandingkan permukaan",compare>0,"Kiri citra, tengah kontur, kanan relief. Area di luar cakupan citra mengikuti relief.") {
                                compare=if(it) .36f else -1f
                            }
                            if(compare>0) Slider(compare,{compare=it},valueRange=.18f.. .72f)
                        }
                        if ((engaged || showHead) && index != null && player != null) {
                            FlightSeek(index,player) { sample ->
                                player.seek(sample,center=followView(cameraMode))
                                if(followView(cameraMode)) followFlight()
                            }
                        }
                        if (player!=null && index!=null) {
                            val names=terrainCameras
                            InlineChoices(names.take(3),if(cameraMode<3) cameraMode else -1) { mode->
                                cameraMode=mode
                                landscape=true
                                if(mode==0) { detach();showHead=true } else followFlight()
                            }
                            InlineChoices(names.subList(3,6),cameraMode-3) { m->
                                cameraMode=m+3
                                panorama=false
                                if(cameraMode==5) {
                                    engaged=false
                                    showHead=true
                                    whole=true
                                    frozen=null
                                    rejoin=null
                                    gpsCenter=null
                                    pose=routeOverview
                                    player.freeCamera()
                                } else { landscape=true;followFlight() }
                            }
                            for(first in listOf(6,8)) InlineChoices(names.subList(first,first+2),cameraMode-first) { item->
                                cameraMode=first+item
                                landscape=true
                                followFlight()
                            }
                            if (cameraMode>0) Sub(when(cameraMode) {
                                6 -> "Helikopter melayang lebih tinggi sambil memutari jalur."
                                7 -> "Chase mengikuti arah maju dari jarak dekat."
                                8 -> "Lihat profil medan dari samping jalur."
                                9 -> "Kamera menghadap titik tertinggi pada area medan aktif."
                                2 -> "Simulasi 1,7 m di atas sampel medan. Skala tinggi 1×. Pohon dan bangunan tidak dimodelkan."
                                5 -> "Lihat seluruh GPX. Garis yang tertutup punggungan mengikuti kedalaman medan."
                                else -> "Arah kamera mengikuti belokan jalur. Geser untuk lepas."
                            })
                        }
                        if((cameraMode==0 || !engaged || frozen!=null) && !panorama) {
                            FreeCamera(pose) { next -> detach(); pose=next }
                        }
                        Link(if(panorama) "Hentikan panorama" else "Panorama 360° dari pusat medan") {
                            player?.stop()
                            engaged=false
                            frozen=null
                            rotation=0f
                            landscape=true
                            panorama=!panorama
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
                        MeshTrialPanel(grid,!busy && !reduced && !panorama && player?.playing!=true)
                    }
                    if (points.isNotEmpty()) Sub((if (slope) "Nila" else "Oranye") + " • GPX mengikuti medan. Elevasi di berkas tetap utuh.")
                    if (session != null) {
                        Sub("Hijau • jejak aktual" + when { stale->"    Oker • posisi terakhir"; active && fix!=null->"    Biru • GPS terkini"; else->"" })
                        if(stale) Sub("Posisi terakhir • "+dateText(fix.time,"HH:mm:ss"),color=warn)
                        if (fix!=null && distance(fix,center)>radius) Sub("Posisi di luar medan. Ketuk bidik lokasi untuk kembali.",color=warn)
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
