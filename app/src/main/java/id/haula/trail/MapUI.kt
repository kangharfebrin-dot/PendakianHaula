package id.haula.trail

import android.location.Location
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.*
import kotlinx.coroutines.*

fun Location.geo(ctx: android.content.Context? = null): Geo {
    val ele =
        if (ctx != null) MslAltitude.resolve(ctx, this)
        else altitude.takeIf { hasAltitude() }?.let { wgs84ToMsl(it, latitude, longitude) }
    return Geo(latitude, longitude, ele, time)
}

// The explorer changes its visible region without reallocating Mapsforge's two
// render buffers. Both sizes are centered, keeping projection and gestures aligned.
data class MapFrame(val canvas: DpSize, val visible: DpSize)

/** One display filter per visible receiver. Releasing the camera must not
 * turn a suspect reading into a confirmed fix or hide its warning. */
@Composable
internal fun rememberMapIndicator(scene: Scene, recenter: Int=0): DotReading? {
    val smoother=remember(recenter) { GpsDisplay() }
    val raw=scene.position
    return remember(smoother,raw,scene.observedAt,scene.accuracy,scene.lastKnown,scene.profile.field.graphics.smoothGps) {
        if(raw!=null && !scene.lastKnown && scene.observedAt!=null && scene.accuracy!=null && scene.profile.field.graphics.smoothGps)
            smoother.observe(raw,scene.observedAt,scene.accuracy,scene.motionSpeed,scene.signalPower)
        else { smoother.clear(); null }
    }
}

@Composable
internal fun MapSurface(
    scene: Scene,
    modifier: Modifier,
    initial: Geo,
    zoom: Int,
    fit: List<Geo> = emptyList(),
    follow: Boolean = false,
    rememberCenter: Boolean = false,
    topSpace: Int = 10,
    bottomSpace: Int = 10,
    simple: Boolean = false,
    fitInitially: Boolean = true,
    zoomButtons: Boolean = true,
    scaleLeft: Int = 12,
    camera: MapCamera = rememberMapCamera(),
    frame: MapFrame? = null,
    onPan: () -> Unit = {},
    hold: ((Geo) -> Unit)? = null,
    tap: ((Geo) -> Unit)? = null,
    inspect: ((Geo) -> Boolean)? = null,
    heading: Boolean = false,
    onTurn: () -> Unit = {},
    advance: Geo? = null,
    focusMeters: Double? = null,
    recenter: Int = 0,
    viewDot: DotReading? = null,
    ready: (HaulaMap) -> Unit = {},
) {
    val v = hub
    val task=when (v.dest.page) {
        Screen.EXPLORE, Screen.REPLAY -> MapTask.ROUTE
        Screen.TRACK -> MapTask.RECORD
        else -> MapTask.MAP
    }
    if(v.dest.page!=Screen.TERRAIN) MeasureMapFrames(task)
    val stats=activeFrames(task)
    val isRecording by repo.recording.collectAsStateWithLifecycle()
    val canPrefetch=scene.profile.field.graphics.quality!=1 && task!=MapTask.RECORD &&
        !isRecording && graphicsPressure(scene.profile.field.graphics,task)==0
    var handle by remember { mutableStateOf<HaulaMap?>(null) }
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(handle,owner) {
        val map=handle
        val observer=androidx.lifecycle.LifecycleEventObserver { _,e ->
            if(e==androidx.lifecycle.Lifecycle.Event.ON_STOP) map?.dormant(true)
            if(e==androidx.lifecycle.Lifecycle.Event.ON_START) map?.dormant(false)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var problem by remember { mutableStateOf<String?>(null) }
    val viewport = with(androidx.compose.ui.platform.LocalDensity.current) {
        frame?.let { IntSize(it.visible.width.roundToPx(), it.visible.height.roundToPx()) } ?: IntSize.Zero
    }
    val session=remember(v) { v.viewportSession }
    if (rememberCenter) androidx.lifecycle.compose.LifecycleResumeEffect(handle) {
        onPauseOrDispose { handle?.let { v.rememberViewport(session,it.plane) } }
    }
    var followed by remember(handle, follow, recenter) { mutableStateOf(false) }
    Box(modifier.clip(if (simple) round else RectangleShape).background(soft)) {
        AndroidView(
            factory = { ctx ->
                HaulaMap(ctx).apply {
                    this.viewport(viewport.width, viewport.height)
                    handle = this
                    problem = failure
                    if (!camera.attach(this)) {
                        val national = if (rememberCenter) v.nationalCamera else null
                        if (national!=null) restore(national.center,national.zoom,national.angle)
                        else move(initial, zoom)
                        if (national==null && fitInitially && fit.isNotEmpty() && !(follow && scene.position != null && !scene.lastKnown)) fitOnLoad(fit)
                    }
                    ready(this)
                }
            },
            modifier = if (frame == null) Modifier.fillMaxSize() else Modifier.requiredSize(frame.canvas),
            onRelease = { map ->
                camera.detach(map)
                if (rememberCenter) v.rememberViewport(session,map.plane)
                map.release()
            },
            update = { map ->
                map.viewport(viewport.width, viewport.height)
                map.stats=stats
                map.prefetch=canPrefetch
                val layers=scene.fieldLayers()
                map.setScene(if(viewDot==null) layers else layers.copy(visual=viewDot.at,suspect=viewDot.jump))
                map.onMove = {
                    if (scene.mapTools || v.dest.page==Screen.TRACK) v.views.add(map.plane)
                    map.manualCamera()
                    if(heading)map.manualTurn()
                    onPan()
                }
                map.onTurn = onTurn
                map.onHold = { at -> if (hold != null) hold(at) else v.push(Screen.PIN, at = at) }
                map.onSelect = { p, pin, peak ->
                    when {
                        tap != null -> tap(p)
                        inspect?.invoke(p) == true -> Unit
                        pin != null && v.db.data.pins.any { it.id == pin.id } ->
                            v.push(Screen.PIN, pin.id)
                        pin != null -> v.push(Screen.PIN, id = pin.type, extra = pin.name, at = pin.at)
                        peak != null -> v.push(Screen.PEAK, peak.key)
                        else -> map.detailAt(p)?.let { v.message = "Dekat tanda peta • " + it.label }
                    }
                }
            },
        )
        // The same AndroidView survives entering full screen. Reposition only on layout changes.
        LaunchedEffect(handle, bottomSpace, scaleLeft, frame) {
            val view = handle ?: return@LaunchedEffect
            val density = view.resources.displayMetrics.density
            val dy = frame?.let { (it.canvas.height - it.visible.height).value * .5f } ?: 0f
            val dx = frame?.let { (it.canvas.width - it.visible.width).value * .5f } ?: 0f
            view.scaleMargins((scaleLeft + dx) * density, (bottomSpace + 24 + dy) * density)
        }
        HeadingEffect(handle, heading, scene.position.takeUnless { scene.lastKnown }, scene.mapTools || v.dest.page==Screen.TRACK,scene)
        if (!heading) handle?.let { NorthButton(it, scene.previewTools, topSpace) }
        LaunchedEffect(handle, scene.position?.lat, scene.position?.lon, viewDot?.at, follow, scene.lastKnown, advance, focusMeters, recenter) {
            val map = handle ?: return@LaunchedEffect
            val p = viewDot?.at ?: scene.position ?: return@LaunchedEffect
            if (!follow) return@LaunchedEffect
            if (scene.lastKnown) {
                if (scene.mapTools && !followed) map.centerGps(p,true,scene.accuracy, north=!heading)
            } else if (map.centerGps(p,!followed,scene.accuracy,advance,focusMeters,
                    north=scene.mapTools && !heading)) followed = true
        }
        if (!simple && zoomButtons) {
            val side=scene.profile.field.hand
            val button=scene.profile.field.touchSize
            Column(
                Modifier.align(if (side==1 && (scene.mapTools || rememberCenter)) Alignment.TopStart
                    else if (scene.mapTools || rememberCenter) Alignment.TopEnd else Alignment.CenterEnd)
                    .padding(start=12.dp,end = 12.dp, bottom = bottomSpace.dp, top = topSpace.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Glyph(I.Add, "Perbesar", card, sz = button) { handle?.zoomBy(1) }
                Glyph(I.Remove, "Perkecil", card, sz = button) { handle?.zoomBy(-1) }
                if (fit.isNotEmpty())
                    Glyph(I.ZoomOutMap, "Seluruh jalur", card, sz = button) {
                        onPan()
                        handle?.fit(fit)
                    }
            }
        }
        MapCredit(bottomSpace,scene.satellite)
        if (problem != null)
            Box(Modifier.align(Alignment.Center).background(card)) { Note(problem!!, true) }
    }
}

/** Keep the source legible initially and permanently accessible from the map. */
@Composable
internal fun BoxScope.MapCredit(bottomSpace: Int, satellite:Boolean=false) {
    val v = hub
    var expanded by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(5_500)
        expanded = false
    }
    Box(Modifier.align(Alignment.BottomStart)
        .padding(bottom = (bottomSpace - 10).coerceAtLeast(0).dp)
        .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
        .clickable(onClickLabel = "Sumber dan lisensi peta") { v.push(Screen.ABOUT) },
        contentAlignment = Alignment.CenterStart) {
        Row(Modifier.padding(start = 8.dp).background(white.copy(.94f), pill)
            .padding(horizontal = 5.dp, vertical = 3.dp),verticalAlignment = Alignment.CenterVertically) {
            Ic(I.Info,Deep,17,"Sumber dan lisensi peta")
            if (expanded) Txt(if(satellite) " © OpenStreetMap • Citra" else " © OpenStreetMap",11,Deep,bold)
        }
    }
}

@Composable
private fun BoxScope.NorthButton(map: HaulaMap, preview: Boolean, topSpace: Int) {
    val visible by remember(map) { derivedStateOf { abs(map.angle.floatValue) > .01f } }
    if (!visible) return
    val label = "Kembalikan utara ke atas"
    BoxWithConstraints(Modifier.matchParentSize()) {
        val short = maxHeight < (topSpace + 284).dp
        val placement = when {
            preview -> Modifier.align(Alignment.CenterStart).padding(start = 10.dp)
            short -> Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
            else -> Modifier.align(Alignment.TopStart)
                .padding(start = 10.dp, top = (if (map.clipped) 76 else topSpace).dp)
        }
        Box(placement.size(48.dp).clip(CircleShape).background(card).clickable(onClickLabel = label) {
            map.north()
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(31.dp).graphicsLayer { rotationZ = map.angle.floatValue }
                .semantics { contentDescription = label }) {
                val needle = Path()
                fun tip(end: Float, color: Color) {
                    needle.rewind()
                    needle.moveTo(center.x, end)
                    needle.lineTo(size.width * .30f, center.y)
                    needle.lineTo(size.width * .70f, center.y)
                    needle.close()
                    drawPath(needle, color)
                }
                tip(0f, Color(0xffd43d32))
                tip(size.height, Color(0xff74928b))
                drawCircle(white, 1.5.dp.toPx())
            }
        }
    }
}

@Composable
fun MapPage(d: Destination) {
    val v = hub
    val db = repo
    val ctx = LocalContext.current
    val data = lib
    var fromOrbit by rememberSaveable { mutableStateOf(d.extra=="Satelit dan jalur") }
    val prof = if(fromOrbit)data.profile.copy(field=data.profile.field.copy(satellite=true,trailOnly=false)) else data.profile
    val peaks by db.peaks.collectAsStateWithLifecycle()
    val live by db.live.collectAsStateWithLifecycle()
    val active by db.recording.collectAsStateWithLifecycle()
    val t = data.trail(d.id)
    val h = data.hikes.find { it.id == d.id }
    val comparison = data.trail(d.extra)
    val cell = remember(d) { codeCell(d.extra)?.takeIf { it.center == d.at } }
    val ref = t ?: h?.let { data.trail(if (it.done) it.trail else it.navigationId) }
    // The receiver belongs to the visible page. Panning only releases the camera.
    var allowed by remember { mutableStateOf(ctx.precise()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(ctx) {
        allowed = ctx.precise()
        onPauseOrDispose { }
    }
    var follow by rememberSaveable { mutableStateOf(v.stack.size==1 && d.at==null && d.id.isEmpty()) }
    var recenter by remember { mutableIntStateOf(0) }
    val search = watchPosition(allowed && !active, mapOnly = true, request=recenter)
    val fix = search.current ?: search.preview
    val fresh = active && currentRecordedPosition(live) && data.current?.paused != true
    var layers by rememberSaveable { mutableStateOf(d.tool=="F03" || d.tool=="E03") }
    var guides by rememberSaveable { mutableStateOf(true) }
    var rings by rememberSaveable { mutableStateOf(d.tool=="B14") }
    var heading by rememberSaveable { mutableStateOf(false) }
    val expanded = mapExpansion()
    var map by remember { mutableStateOf<HaulaMap?>(null) }
    val past by produceState<List<Geo>>(emptyList(), h?.id) { if (h != null) value = db.path(h.id) }
    val paths by
        produceState<List<List<Geo>>>(emptyList(), prof.showHistory, data.history.size) {
            value = if (prof.showHistory) data.history.map { db.path(it.id) } else emptyList()
        }
    val back by db.backtrack.collectAsStateWithLifecycle()
    val activeReference = if (active && v.stack.size == 1)
        back.ifEmpty { data.trail(data.current?.navigationId.orEmpty())?.points.orEmpty() }
    else emptyList()
    val planned = ref?.points ?: activeReference
    val actual = if (h != null) past else if (active) live.points else emptyList()
    val fit =
        remember(ref, past, comparison) {
            (ref?.points.orEmpty() + past + comparison?.points.orEmpty()).ifEmpty {
                ref?.pins.orEmpty().map { it.at }
            }
        }
    val scene =
        Scene(
            prof,
            if (prof.showReferences || (active && back.isNotEmpty() && v.stack.size == 1)) planned else emptyList(),
            actual,
            paths,
            rememberedMapPins(data.pins,ref?.pins.orEmpty(),prof,data.current?.targetPin),
            if (prof.showPeaks) peaks else emptyList(),
            if (active) live.fix else fix?.geo(),
            if (active) live.accuracy.takeIf { fresh } else fix?.accuracy?.toDouble(),
            d.at,
            card.luminance() < .45f,
            fresh && live.offRoute,
            comparison?.points.orEmpty(),
            lastKnown = if (active) !fresh && live.fix != null else search.preview != null,
            observedAt=if(active) live.acceptedAt else search.current?.takeIf { search.liveSample }?.elapsedRealtimeNanos?.div(1_000_000L),
            signalPower=if(active) live.medianSignal else search.sky?.median,
            motionSpeed=if(active) live.speed else search.current?.takeIf { it.hasSpeed() }?.speed?.toDouble(),
            stepSketch=if(active) data.current?.paused==false else allowed && search.enabled,
            mapTools = true, guides = guides, rings = rings,
            immersive = expanded, codeBox = cell?.corners.orEmpty(),
        )
    val indicator=rememberMapIndicator(scene,recenter)
    LaunchedEffect(past) { if (h != null && d.at == null && past.isNotEmpty()) map?.fitOnLoad(fit) }
    val root = v.stack.size == 1
    val prefs=prof.field.graphics
    val tools=idleControls(prefs.minimal)
    BoxWithConstraints(Modifier.fillMaxSize().revealOnTouch(tools)) {
        val compact = maxHeight < (if (expanded) 366.dp else 510.dp)
        val shortSearch=!root || maxWidth<410.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.05f
        MapSurface(
            scene,
            Modifier.fillMaxSize(),
            d.at ?: v.mapCenter,
            if (cell != null) 20 else if (d.at!=null && d.extra=="fork") 18 else if (d.at != null && d.extra=="survey") 17 else if (d.at != null) 13 else v.mapZoom,
            fit,
            follow,
            root,
            heading = heading,
            onTurn = { heading = false },
            topSpace = if (expanded) 12 else 86,
            bottomSpace = if (expanded) 12 else if (root) 78 else 66,
            fitInitially = d.at == null,
            zoomButtons = !compact && tools.visible,
            scaleLeft = if (compact && maxWidth >= 500.dp) 186 else 12,
            recenter = recenter,
            viewDot = indicator,
            onPan = { follow = false; heading = false },
            ready = {
                map = it
                if (!it.restoredView && d.viewAngle!=null && d.at!=null) {
                    val p=it.plane
                    val span=d.viewSpan
                    val z=if (span!=null && span>0) log2(cos(d.at.lat*RAD)*2*PI*EARTH*minOf(
                        it.resources.displayMetrics.widthPixels,it.resources.displayMetrics.heightPixels)/span/p.tile) else p.zoom
                    it.restore(d.at,z,d.viewAngle)
                }
            },
        )
        if (!expanded && tools.visible) Row(
            Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!root) Glyph(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", card) { v.back() }
            Row(
                Modifier.weight(1f)
                    .height(49.dp)
                    .clip(pill)
                    .background(card)
                    .clickable(onClickLabel="Cari gunung, pos, koordinat") { v.push(Screen.PEAKS) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Ic(I.Search, accent, 20)
                Txt(
                    if (d.at!=null && d.extra=="fork") "Simpang GPX"
                    else if (d.at!=null && d.extra=="survey") "Titik pemeriksaan"
                    else if (d.at!=null && d.extra=="Satelit dan jalur") ref?.name ?: h?.name ?: "Cari di peta"
                    else if (d.at != null && d.extra.isNotBlank() && comparison == null) d.extra
                    else h?.name ?: t?.name ?: d.extra.ifBlank { if(shortSearch) "Cari di peta" else "Cari gunung, pos, koordinat" },
                    13,
                    ink,
                    bold,
                    lines = 1,
                )
            }
            Glyph(I.Public, "Jelajahi Bumi", if (scene.satellite) Pine else card,
                if (scene.satellite) white else accent, sz = 48) {
                follow=false
                val m=map
                val center=m?.centerPoint ?: d.at ?: v.mapCenter
                v.changeView(Screen.EARTH_VIEW,t?.id ?: h?.id.orEmpty(),center,
                    if ((m?.level ?: 4)>8) "dekat" else "",m?.plane?.angle?:0.0,
                    m?.let { it.plane.metersPerPixel(center)*minOf(it.viewportWidth,it.viewportHeight) })
            }
            Glyph(I.Layers, "Lapisan peta", card, sz = 48) { layers = true }
        }
        fun field() { v.push(Screen.FIELD, at = map?.centerPoint ?: d.at ?: v.mapCenter) }
        val leftControls: @Composable () -> Unit = {
            DirectionButtons(heading) { rotate ->
                heading=rotate
                if (rotate && (active || allowed)) { follow=true; recenter++ }
                if (!rotate) map?.north()
            }
            Column(
                Modifier.clip(small).background(card).clickable {
                    val center = map?.centerPoint ?: d.at ?: v.mapCenter
                    v.push(Screen.EDIT_ROUTE, ref?.id.orEmpty(), (map?.level ?: v.mapZoom).toString(), center)
                }.widthIn(min = 48.dp).heightIn(min = 48.dp).padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Ic(I.Straighten, accent, 19, "Ukur jarak")
                Txt("Ukur", 11, accent, bold)
            }
            if (!compact) Glyph(I.Sensors, "Alat lapangan", card, sz = 48, click = ::field)
        }
        val locate: @Composable () -> Unit = {
            Glyph(
                I.MyLocation,
                "Lokasi saya",
                if (follow && (active || allowed)) Pine else card,
                if (follow && (active || allowed)) white else accent,
                sz = 48,
            ) {
                v.locate { ok ->
                    allowed = ok
                    if (ok) {
                        heading = false
                        follow = true
                        recenter++
                        if (!ctx.gpsOn()) v.message = "GPS mati • aktifkan lokasi untuk memperbarui posisi"
                    } else v.message = "Izinkan lokasi presisi untuk menemukan posisi"
                }
            }
        }
        fun terrain() {
            val m=map
            val center=m?.centerPoint ?: d.at ?: v.mapCenter
            v.changeView(Screen.TERRAIN,t?.id ?: h?.id.orEmpty(),center,"Pusat peta",
                m?.plane?.angle?:0.0,m?.let { it.plane.metersPerPixel(center)*minOf(it.viewportWidth,it.viewportHeight) })
        }
        fun mark() { map?.centerPoint?.let { v.push(Screen.PIN, at = it) } }
        if(!tools.visible) {
            Row(Modifier.align(if(prof.field.hand==1) Alignment.BottomStart else Alignment.BottomEnd)
                .padding(horizontal=12.dp,vertical=24.dp),horizontalArrangement=tight) {
                Glyph(I.MoreHoriz,"Tampilkan alat peta",card) { tools.show() }
                locate()
            }
        } else if (compact) {
            Row(Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
                horizontalArrangement = tight, verticalAlignment = Alignment.CenterVertically) { leftControls() }
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
                horizontalArrangement = tight, verticalAlignment = Alignment.CenterVertically) {
                locate()
                Box {
                    var menu by remember { mutableStateOf(false) }
                    Glyph(I.MoreVert, "Alat peta", card) { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Txt("Mode lapangan") },onClick = { menu=false;v.push(Screen.FIELD_OPTIONS) })
                        DropdownMenuItem(text = { Txt("Tampilan sebelumnya") },onClick = {
                            menu=false; follow=false; heading=false; map?.let(v::restoreVisit)
                        })
                        DropdownMenuItem(text = { Txt("Medan 3D") }, leadingIcon = { Ic(I.Terrain) },
                            onClick = { menu = false; terrain() })
                        DropdownMenuItem(text = { Txt("Alat lapangan") }, leadingIcon = { Ic(I.Sensors) },
                            onClick = { menu = false; field() })
                        DropdownMenuItem(text = { Txt("Tandai pusat peta") }, leadingIcon = { Ic(I.AddLocationAlt) },
                            onClick = { menu = false; mark() })
                        if (fit.isNotEmpty()) DropdownMenuItem(text = { Txt("Seluruh jalur") },
                            leadingIcon = { Ic(I.ZoomOutMap) },
                            onClick = { menu = false; follow = false; map?.fit(fit) })
                        DropdownMenuItem(text = { Txt("Perbesar") }, leadingIcon = { Ic(I.Add) },
                            onClick = { menu = false; map?.zoomBy(1) })
                        DropdownMenuItem(text = { Txt("Perkecil") }, leadingIcon = { Ic(I.Remove) },
                            onClick = { menu = false; map?.zoomBy(-1) })
                    }
                }
            }
        } else {
            Column(Modifier.align(if (prof.field.hand==1) Alignment.CenterEnd else Alignment.CenterStart).padding(12.dp), verticalArrangement = tight) { leftControls() }
            Column(
                Modifier.align(if (prof.field.hand==1) Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(start=13.dp,end=13.dp,bottom=(if(expanded) 20.dp else if(root) 88.dp else 78.dp)+
                        prefs.dockOffset(compact || maxHeight<620.dp).dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                val shortcut=prefs.shortcut.coerceIn(shortcutNames.indices)
                Glyph(quickIcon(shortcut),shortcutNames[shortcut],card,sz=prof.field.touchSize) {
                    val p=map?.centerPoint ?: v.mapCenter
                    when(shortcut) {
                        1->v.push(Screen.DEVICE)
                        2->field()
                        3->v.changeView(Screen.EARTH_VIEW,t?.id ?: h?.id.orEmpty(),p,"dekat",
                            map?.plane?.angle ?: 0.0,map?.let { it.plane.metersPerPixel(p)*minOf(it.viewportWidth,it.viewportHeight) })
                        4->v.push(Screen.EDIT_ROUTE,ref?.id.orEmpty(),(map?.level ?: v.mapZoom).toString(),p)
                        5->v.push(Screen.GRAPHICS)
                        else->terrain()
                    }
                }
                Glyph(I.AddLocationAlt, "Tandai pusat peta", card, sz = 48, click = ::mark)
                locate()
            }
        }
        if (!compact && tools.visible) QuickTools(map,Modifier.align(Alignment.BottomCenter)
            .padding(bottom=if (expanded) 28.dp else if (root) 91.dp else 81.dp),onMove={ follow=false; heading=false })
        val probe=map?.takeIf { tools.visible && prof.densityProbe }
        if (probe!=null) DensityReticle()
        val showFix=(follow && (active || (allowed && (search.enabled || recenter>0)))) || scene.position!=null
        if (showFix || probe!=null) Column(
            Modifier.align(Alignment.TopCenter)
                .padding(horizontal=if (compact) 36.dp else 65.dp)
                .padding(top = if (expanded || !tools.visible) 8.dp else 70.dp),
            horizontalAlignment=Alignment.CenterHorizontally,
        ) {
            if (showFix) {
                val caution=indicator?.warning
                val status = caution ?: when {
                    scene.lastKnown && active && live.status==HELD_POSITION -> "GPS belum bergeser • posisi terakhir"
                    scene.lastKnown && scene.position != null -> if (active)
                        "Posisi terakhir • " + dateText(scene.position.time, "HH:mm:ss")
                        else "Posisi terakhir • ${fixAge(search.ageSeconds)} lalu" + if (!search.enabled) " • GPS mati" else ""
                    scene.position == null && active -> live.status
                    scene.position == null -> search.message
                    else -> "GPS ±" + meters(scene.accuracy) + when { !follow->" • Jelajah bebas"; heading->" • Ikuti arah"; else->" • Ikuti lokasi" }
                }
                Box(Modifier.clip(pill).clickable(onClickLabel = "Diagnostik GPS") { v.push(Screen.DEVICE) }
                    .heightIn(min = 48.dp),contentAlignment = Alignment.Center) {
                    if (caution!=null || scene.lastKnown || scene.position == null) Tag(status,Deep,Lime)
                    else Tag(status,white,if (follow) Pine else Deep)
                }
            }
            if (probe!=null) DensityProbe(probe)
        }
        if (!expanded && tools.visible) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (root) {
                Action("Koleksi", I.Route, Modifier.weight(1f), alt = true) {
                    v.push(Screen.ROUTES)
                }
                Action("Impor GPX", I.FileUpload, Modifier.weight(1.12f), orange = true) {
                    v.importRoute()
                }
                Glyph(I.Place, "Titik saya", card, sz = 50) { v.push(Screen.PINS) }
            } else if (t != null && t.points.size > 1) {
                Action("Ikuti jalur", I.Navigation, Modifier.weight(1f), orange = true) {
                    if (data.current == null) v.push(Screen.PREP, extra = t.id)
                    else v.root(Screen.TRACK)
                }
                Glyph(I.ShowChart, "Profil jalur", card, sz = 50) { v.push(Screen.EXPLORE, t.id) }
                Glyph(I.Route, "Detail GPX", card, sz = 50) { v.push(Screen.ROUTE, t.id) }
            } else if (d.at != null) {
                Action("Tandai lokasi", I.AddLocationAlt, orange = true) {
                    v.push(Screen.PIN, id = d.id, extra = d.extra, at = d.at)
                }
            } else
                Box(Modifier.fillMaxWidth().background(card, round).padding(12.dp)) {
                    Sub("Oranye • Rencana     Hijau • Aktual     Ungu • Pembanding")
                }
        }
    }
    if (layers) LayerDialog(if (planned.size > 1) guides else null, { guides = it }, rings, { rings = it }, fromOrbit=fromOrbit, keepLayers={ fromOrbit=false }) { layers = false }
}

@Composable
private fun MapLegend(night: Boolean) {
    val symbols = remember { MapSymbols() }
    Column(
        Modifier.fillMaxWidth().background(if (night) Deep else Warm, small).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        for (pair in MapSymbol.entries.chunked(2)) {
            Row(horizontalArrangement = gap) {
                for (symbol in pair) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = tight) {
                        Canvas(Modifier.size(21.dp)) {
                            symbols.draw(drawContext.canvas.nativeCanvas, center.x, center.y, density, symbol, night)
                        }
                        Txt(symbol.title,12,if (night) white else Deep,bold)
                    }
                }
            }
        }
    }
}

@Composable
fun LayerDialog(guides: Boolean? = null, setGuides: (Boolean) -> Unit = {},
                rings: Boolean = false, setRings: (Boolean) -> Unit = {},
                quality: QualityTrace? = null, showQuality: Boolean = false, setQuality: (Boolean) -> Unit = {}, fromOrbit:Boolean=false, keepLayers:()->Unit={}, close: () -> Unit) {
    val p = lib.profile
    val db = repo
    val recordingView = hub.dest.page == Screen.TRACK
    val explorer = hub.dest.page == Screen.EXPLORE
    androidx.activity.compose.BackHandler { close() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.28f))
            .clickable(onClickLabel = "Tutup lapisan", onClick = close))
        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().fillMaxHeight(.76f),
            color = card, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 10.dp
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Title("Lapisan peta", Modifier.weight(1f))
                    Link("Selesai", click = close)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                GraphicsLink()
                var legend by rememberSaveable { mutableStateOf(false) }
                Link(if (legend) "Sembunyikan legenda" else "Tampilkan legenda") { legend = !legend }
                if (legend) {
                    MapLegend(p.nightMap || card.luminance() < .45f)
                    Sub("Geser dengan satu jari. Cubit dan putar dengan dua jari. Ketuk panah merah untuk kembali ke utara. Ketuk dua kali lalu geser untuk zoom satu jari.")
                    Sub("Palang cokelat menandai tangga. Garis ganda biru menandai jembatan. Periksa akses secara langsung, termasuk saat tidak ada keterangan peta.")
                    Sub("Perbesar untuk melihat setapak, anak sungai dan jalan kecil. Detail tiap wilayah berbeda.")
                }
                SwitchRow("Satelit dan jalur",fromOrbit || p.field.satellite,
                    if (p.field.trailOnly) "Aktifkan untuk keluar dari fokus setapak."
                    else "Citra di skala luas dan area gunung terpilih. Di luar cakupan detail, peta jalur tetap terlihat.") { on ->
                    keepLayers()
                    db.fieldEdit { it.copy(satellite=on, trailOnly=if(on)false else it.trailOnly) }
                }
                if (quality != null) {
                    SwitchRow("Akurasi rekaman",showQuality,"Ganti warna jalur dengan estimasi akurasi posisi dari HP.",setQuality)
                    if (showQuality) {
                        val patterns = listOf("utuh","garis panjang","garis pendek","titik")
                        qualityLabels.forEachIndexed { i,label ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                                Spacer(Modifier.size(12.dp).background(Color(qualityColors[i]),pill))
                                Sub(label + " • " + patterns[i],Modifier.weight(1f))
                                Txt(km(quality.lengths[i]),12,ink,bold)
                            }
                        }
                        Sub("Nilai yang lebih besar dari kedua ujung ruas. ${quality.gaps} jeda atau batas segmen. Waktu kosong, terbalik atau >2 menit memutus garis.")
                    }
                }
                if (guides != null) SwitchRow("Arah dan patok jarak", guides,
                    "Panah mengikuti urutan GPX. Angka menandai jarak dari awal sesuai zoom.", setGuides)
                SwitchRow("Lingkar jarak", rings,
                    "Dua lingkaran dari pusat peta saat diperbesar. Angka menunjukkan perkiraan jarak lurus.", setRings)
                SwitchRow("Pertegas jalur", p.highlightPaths,
                    "Perbesar untuk melihat setapak, anak sungai, tangga berpalang dan jembatan bergaris ganda. Ketuk garis untuk membaca tanda yang tersedia.") {
                    db.editProfile { old -> old.copy(highlightPaths = it) }
                }
                SwitchRow("Kerapatan elevasi",p.densityProbe,"Tampilkan jarak sampel di pusat halaman Peta.") { on ->
                    db.editProfile { it.copy(densityProbe=on) }
                }
                SwitchRow("Relief medan", p.showRelief) {
                    db.editProfile { old -> old.copy(showRelief = it) }
                }
                SwitchRow("Garis kontur", p.showContours, "Perbesar peta untuk melihat estimasi.") {
                    db.editProfile { old -> old.copy(showContours = it) }
                }
                SwitchRow("Puncak", p.showPeaks, "Nama dan elevasi jika tercatat di katalog.") {
                    db.editProfile { old -> old.copy(showPeaks = it) }
                }
                SwitchRow("Lokasi pendakian", p.showPlaces, "Pos, tempat kemah dan sumber air saat diperbesar. Cek kondisi di lapangan.") {
                    db.editProfile { old -> old.copy(showPlaces = it) }
                }
                SwitchRow("Titik saya dan GPX", p.showPins) {
                    db.editProfile { old -> old.copy(showPins = it) }
                }
                if (!explorer && p.showPins) PinGroups()
                if (!explorer) SwitchRow("GPX rencana", p.showReferences, "Garis oranye putus-putus") {
                    db.editProfile { old -> old.copy(showReferences = it) }
                }
                if (!recordingView && !explorer) SwitchRow("Jejak terdahulu", p.showHistory, "Tampilkan semua rekaman dalam ungu") {
                    db.editProfile { old -> old.copy(showHistory = it) }
                }
                SwitchRow("Peta malam", p.nightMap, "Aktif juga saat tema gelap atau AMOLED.") { on ->
                    db.editProfile { it.copy(nightMap=on) }
                }
                SwitchRow("Kemiringan GPX",p.gradient,"Biru turun >5%, hijau landai, kuning tua naik 5–<15%, merah ≥15%. Oranye bila elevasi tidak tersedia.") { on ->
                    db.editProfile { it.copy(gradient=on) }
                }
                Sub(
                    if (explorer) "Ketuk garis jalur untuk memilih titik. Tekan lama di peta untuk membuat penanda." else "Tekan lama untuk menandai. Ukur membuat sketsa garis lurus. Jejak aktual berwarna hijau dan pembanding berwarna ungu."
                )
                }
            }
        }
    }
}

/** Lower bound with the earlier reading winning a tie at a GPX break. */
internal fun nearestReading(cumulative: DoubleArray, goal: Double): Int {
    if (cumulative.isEmpty() || !goal.isFinite()) return -1
    fun firstAtLeast(value: Double): Int {
        var a=0
        var b=cumulative.size
        while (a < b) {
            val mid=(a+b) ushr 1
            if (cumulative[mid]<value) a=mid+1 else b=mid
        }
        return a
    }
    val i=firstAtLeast(goal)
    return when {
        i==0 -> 0
        i==cumulative.size || goal-cumulative[i-1] <= cumulative[i]-goal -> firstAtLeast(cumulative[i-1])
        else -> i
    }
}

@Composable
fun ElevationChart(
    pts: List<Geo>,
    mod: Modifier = Modifier.fillMaxWidth().height(118.dp),
    speed: Boolean = false,
    covered: Double? = null,
    inspect: ((Geo) -> Unit)? = null,
) {
    var pairwise by rememberSaveable { mutableStateOf(false) }
    val values=remember(pts,speed,pairwise) {
        if(speed) chartSpeed(pts,pairwise) else pts.map { it.ele }
    }
    if(speed && pts.size>1) {
        Choices(listOf("Laju stabil","Antartitik"),if(pairwise) 1 else 0) { pairwise=it==1 }
        Sub(if(pairwise) "Setiap pasangan titik. Pergeseran GPS singkat bisa terlihat sebagai lonjakan."
            else "Dihitung dari jejak selama sekitar 8 detik atau lebih. Jeda di atas satu menit memutus grafik.")
    }
    val course = remember(pts) { Course(pts) }
    val hi = remember(values) { values.asSequence().filterNotNull().maxOrNull() }
    val lo = remember(values) { values.asSequence().filterNotNull().minOrNull() }
    val estimated = remember(pts) { pts.any { it.estimated } }
    if (hi == null || lo == null || pts.size < 2) {
        Sub(if (speed) "Data kecepatan belum tersedia" else "Data elevasi belum tersedia")
        return
    }
    var shown by remember(pts) { mutableIntStateOf(-1) }
    val color = (if (speed) TrailTone.Water else TrailTone.Travel).text(card.luminance()<.4f)
    val grid = edge
    val length = course.cumulative.last().coerceAtLeast(1.0)
    val suffix = if (speed) " km/j" else " m"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Sub(
            if (speed) "Kecepatan"
            else "Elevasi" + if (estimated) " • termasuk estimasi" else ""
        )
        Sub(num(lo, 1) + " – " + num(hi, 1) + suffix)
    }
    val position = rememberUpdatedState(covered)
    val traces = remember(pts,values,course,color,grid) {
        Modifier.drawWithCache {
            val stroke=Path()
            val fill=Path()
            val fade=Brush.verticalGradient(listOf(color.copy(.25f),color.copy(.02f)))
            val style=Stroke(2.dp.toPx())
            val xScale = size.width/length
            val yScale = .8*size.height/max(1.0,hi-lo)
            fun x(i:Int)=(course.cumulative[i]*xScale).toFloat()
            fun y(v:Double)=(size.height*.9-(v-lo)*yScale).toFloat()
            var begin = -1
            fun finish(end:Int) {
                if (begin<0) return
                fill.lineTo(x(end),size.height)
                fill.lineTo(x(begin),size.height)
                fill.close()
                begin=-1
            }
            pts.forEachIndexed { i,p ->
                val value=values[i]
                if (p.start || value==null) finish(i-1)
                if (value!=null) {
                    val px=x(i)
                    val py=y(value)
                    if (begin<0) {
                        stroke.moveTo(px,py)
                        fill.moveTo(px,py)
                        begin=i
                    } else {
                        stroke.lineTo(px,py)
                        fill.lineTo(px,py)
                    }
                }
            }
            finish(pts.lastIndex)
            onDrawBehind {
                for (i in 0..3) {
                    val at=size.height*i/3f
                    drawLine(grid,Offset(0f,at),Offset(size.width,at),1.dp.toPx())
                }
                drawPath(fill,fade)
                drawPath(stroke,color,style=style)
                values.getOrNull(shown)?.let { value ->
                    val at=Offset(x(shown),y(value))
                    drawCircle(white,7.dp.toPx(),at)
                    drawCircle(Clay,5.dp.toPx(),at)
                }
                position.value?.let {
                    val px=(it/length).coerceIn(0.0,1.0).toFloat()*size.width
                    drawLine(Clay,Offset(px,0f),Offset(px,size.height),3.dp.toPx())
                    drawCircle(Clay,5.dp.toPx(),Offset(px,5.dp.toPx()))
                }
            }
        }
    }
    Spacer(mod.pointerInput(pts) {
        detectTapGestures { at ->
            if (size.width>0) shown=nearestReading(course.cumulative,length*(at.x/size.width).coerceIn(0f,1f))
        }
    }.then(traces))
    if (covered != null) {
        Sub("Posisi sepanjang jalur • " + km(covered))
    }
    if (shown in pts.indices) {
        val at = pts[shown]
        Sub(km(course.cumulative[shown]) + "  •  " +
            (values[shown]?.let { num(it, 1) + suffix } ?: "—") +
            if (at.estimated && !speed) " • estimasi" else "")
        if (inspect != null) Item("Tampilkan titik di peta", coords(at), I.LocationOn) { inspect(at) }
    } else if (inspect != null) Sub("Ketuk grafik untuk melihat titik di peta.")
}

internal fun mapPins(pins: List<Pin>, route: List<Pin>, profile: Profile, target: String?): List<Pin> {
    if (!profile.showPins) return emptyList()
    val group=profile.mapGroup
    val selected=if (group.isBlank() || pins.none { it.group==group }) pins
        else pins.filter { it.group==group || it.id==target }
    return selected+route
}

@Composable
internal fun rememberedMapPins(pins: List<Pin>, route: List<Pin>, profile: Profile, target: String?) =
    remember(pins,route,profile.showPins,profile.mapGroup,target) { mapPins(pins,route,profile,target) }

@Composable
private fun PinGroups() {
    val data=lib
    val db=repo
    val groups=remember(data.pins) { listOf("")+data.pins.map { it.group }.filter { it.isNotBlank() }.distinct().sorted() }
    if (groups.size<=1) return
    val labels=groups.map { it.ifBlank { "Semua kelompok" } }
    Pick("Kelompok titik pribadi",labels[groups.indexOf(data.profile.mapGroup).coerceAtLeast(0)],labels) { n ->
        db.editProfile { it.copy(mapGroup=groups[n]) }
    }
    Sub("Tujuan aktif dan penanda GPX tetap terlihat.")
}
