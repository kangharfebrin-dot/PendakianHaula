package id.haula.trail

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun watchPosition(active: Boolean): Location? {
    val ctx = LocalContext.current
    var fix by remember { mutableStateOf<Location?>(null) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(active, owner) {
        val gps = ctx.getSystemService(LocationManager::class.java)
        val listener =
            object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    fix = location
                }

                override fun onProviderDisabled(provider: String) {
                    fix = null
                }

                override fun onProviderEnabled(provider: String) {}

                @Deprecated("Legacy Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
        @android.annotation.SuppressLint("MissingPermission")
        fun update() {
            gps.removeUpdates(listener)
            if (
                active &&
                    ctx.precise() &&
                    owner.lifecycle.currentState.isAtLeast(
                        androidx.lifecycle.Lifecycle.State.STARTED
                    )
            )
                runCatching {
                    gps.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        3500L,
                        0f,
                        listener,
                        Looper.getMainLooper(),
                    )
                }
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ -> update() }
        owner.lifecycle.addObserver(observer)
        update()
        onDispose {
            owner.lifecycle.removeObserver(observer)
            gps.removeUpdates(listener)
        }
    }
    return if (active) fix else null
}

fun Location.geo(ctx: android.content.Context? = null): Geo {
    val ele =
        if (ctx != null) MslAltitude.resolve(ctx, this)
        else altitude.takeIf { hasAltitude() }?.let { wgs84ToMsl(it, latitude, longitude) }
    return Geo(latitude, longitude, ele, time)
}

@Composable
fun MapSurface(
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
    onPan: () -> Unit = {},
    hold: ((Geo) -> Unit)? = null,
    tap: ((Geo) -> Unit)? = null,
    heading: Boolean = false,
    ready: (HaulaMap) -> Unit = {},
) {
    val v = hub
    var handle by remember { mutableStateOf<HaulaMap?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var followed by remember(handle, follow) { mutableStateOf(false) }
    Box(modifier.clip(if (simple) round else RectangleShape).background(soft)) {
        AndroidView(
            factory = { ctx ->
                HaulaMap(ctx).apply {
                    handle = this
                    problem = failure
                    mapScaleBar?.setMarginVertical(
                        ((bottomSpace + 24) * ctx.resources.displayMetrics.density).toInt()
                    )
                    move(initial, zoom)
                    if (fitInitially && fit.isNotEmpty() && !(follow && scene.position != null)) fit(fit)
                    ready(this)
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { map ->
                if (rememberCenter) {
                    v.mapCenter = map.centerPoint
                    v.mapZoom = map.level
                }
                map.release()
            },
            update = { map ->
                map.setScene(scene)
                map.onMove = onPan
                map.onHold = { at -> if (hold != null) hold(at) else v.push(Screen.PIN, at = at) }
                map.onSelect = { p, pin, peak ->
                    when {
                        tap != null -> tap(p)
                        pin != null && v.db.data.pins.any { it.id == pin.id } ->
                            v.push(Screen.PIN, pin.id)
                        pin != null -> v.push(Screen.PIN, id = pin.type, extra = pin.name, at = pin.at)
                        peak != null -> v.push(Screen.PEAK, peak.key)
                    }
                }
            },
        )
        HeadingEffect(handle, heading, scene.position)
        LaunchedEffect(handle, scene.position?.lat, scene.position?.lon, follow) {
            val map = handle ?: return@LaunchedEffect
            val p = scene.position ?: return@LaunchedEffect
            if (follow && (!followed || distance(map.centerPoint, p) > 3.0)) {
                map.move(p, if (followed) map.level else max(14, map.level))
                followed = true
            }
        }
        if (!simple) {
            Column(
                Modifier.align(if (rememberCenter) Alignment.TopEnd else Alignment.CenterEnd)
                    .padding(end = 12.dp, bottom = bottomSpace.dp, top = topSpace.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Glyph(I.Add, "Perbesar", card) { handle?.zoomBy(1) }
                Glyph(I.Remove, "Perkecil", card) { handle?.zoomBy(-1) }
                if (fit.isNotEmpty())
                    Glyph(I.ZoomOutMap, "Seluruh jalur", card) {
                        onPan()
                        handle?.fit(fit)
                    }
            }
        }
        Box(
            Modifier.align(Alignment.BottomStart)
                .padding(bottom = bottomSpace.dp, start = 8.dp)
                .background(white.copy(.87f), pill)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Txt("© OpenStreetMap contributors · Mapzen", 9, Deep)
        }
        if (problem != null)
            Box(Modifier.align(Alignment.Center).background(card)) { Note(problem!!, true) }
    }
}

@Composable
fun MapPage(d: Destination) {
    val v = hub
    val db = repo
    val ctx = LocalContext.current
    val data = lib
    val prof = data.profile
    val peaks by db.peaks.collectAsStateWithLifecycle()
    val live by db.live.collectAsStateWithLifecycle()
    val active by db.recording.collectAsStateWithLifecycle()
    val t = data.trail(d.id)
    val h = data.hikes.find { it.id == d.id }
    val comparison = data.trail(d.extra)
    val ref = t ?: h?.let { data.trail(it.trail) }
    var follow by rememberSaveable { mutableStateOf(false) }
    val fix = watchPosition(follow && !active)
    var layers by rememberSaveable { mutableStateOf(false) }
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
        back.ifEmpty { data.trail(data.current?.trail.orEmpty())?.points.orEmpty() }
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
            (if (prof.showPins) data.pins + ref?.pins.orEmpty() else emptyList()),
            if (prof.showPeaks) peaks else emptyList(),
            if (active) live.fix else fix?.geo(),
            if (active) live.accuracy else fix?.accuracy?.toDouble(),
            d.at,
            card.luminance() < .45f,
            live.offRoute,
            comparison?.points.orEmpty(),
        )
    LaunchedEffect(past) { if (h != null && d.at == null && past.isNotEmpty()) map?.fit(fit) }
    val root = v.stack.size == 1
    Box(Modifier.fillMaxSize()) {
        MapSurface(
            scene,
            Modifier.fillMaxSize(),
            d.at ?: v.mapCenter,
            if (d.at != null) 13 else v.mapZoom,
            fit,
            follow,
            root,
            heading = heading,
            topSpace = if (expanded) 12 else 86,
            bottomSpace = if (expanded) 12 else if (root) 78 else 66,
            fitInitially = d.at == null,
            onPan = { follow = false },
            ready = { map = it },
        )
        if (!expanded) Row(
            Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!root) Glyph(I.ArrowBack, "Kembali", card) { v.back() }
            Row(
                Modifier.weight(1f)
                    .height(49.dp)
                    .clip(pill)
                    .background(card)
                    .clickable { v.push(Screen.PEAKS) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Ic(I.Search, accent, 20)
                Txt(
                    h?.name ?: t?.name ?: d.extra.ifBlank { "Cari gunung, pos, koordinat" },
                    13,
                    ink,
                    bold,
                    lines = 1,
                )
            }
            Glyph(I.Layers, "Lapisan peta", card) { layers = true }
        }
        Column(Modifier.align(Alignment.CenterStart).padding(12.dp), verticalArrangement=tight) {
            DirectionButtons(heading) { heading = it }
        }
        Column(
            Modifier.align(Alignment.BottomEnd)
                .padding(end = 13.dp, bottom = if (expanded) 20.dp else if (root) 88.dp else 78.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Glyph(I.Terrain, "Medan 3D", card) {
                v.push(
                    Screen.TERRAIN,
                    id = t?.id.orEmpty(),
                    extra = t?.name.orEmpty(),
                    at = map?.centerPoint,
                )
            }
            Glyph(I.AddLocationAlt, "Tandai pusat peta", card) {
                v.push(Screen.PIN, at = map?.centerPoint)
            }
            Glyph(
                I.MyLocation,
                "Lokasi saya",
                if (follow) Pine else card,
                if (follow) white else accent,
            ) {
                if (follow) follow = false
                else
                    v.locate { ok ->
                        if (ok && ctx.gpsOn()) follow = true
                        else v.message = "Aktifkan GPS dan izinkan lokasi presisi"
                    }
            }
        }
        if (follow && scene.position == null)
            Box(Modifier.align(Alignment.TopCenter).padding(top = 78.dp)) {
                Tag("Menunggu GPS…", Deep, Lime)
            }
        if (!expanded) Row(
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
    if (layers) LayerDialog { layers = false }
}

@Composable
fun LayerDialog(close: () -> Unit) {
    val p = lib.profile
    val db = repo
    val recordingView = hub.dest.page == Screen.TRACK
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
                Sub("Indonesia • peta vektor lokal")
                SwitchRow("Relief medan", p.showRelief) {
                    db.editProfile { old -> old.copy(showRelief = it) }
                }
                SwitchRow("Garis kontur", p.showContours, "Perbesar peta untuk melihat estimasi.") {
                    db.editProfile { old -> old.copy(showContours = it) }
                }
                SwitchRow("Puncak", p.showPeaks) {
                    db.editProfile { old -> old.copy(showPeaks = it) }
                }
                SwitchRow("Lokasi pendakian", p.showPlaces, "Pos, kemah dan air dari OSM saat diperbesar. Periksa di lapangan.") {
                    db.editProfile { old -> old.copy(showPlaces = it) }
                }
                SwitchRow("Titik saya dan GPX", p.showPins) {
                    db.editProfile { old -> old.copy(showPins = it) }
                }
                SwitchRow("GPX rencana", p.showReferences, "Garis oranye putus-putus") {
                    db.editProfile { old -> old.copy(showReferences = it) }
                }
                if (!recordingView) SwitchRow("Jejak terdahulu", p.showHistory, "Tampilkan semua rekaman dalam ungu") {
                    db.editProfile { old -> old.copy(showHistory = it) }
                }
                SwitchRow("Peta malam", p.nightMap, "Aktif juga saat tema gelap atau AMOLED.") { on ->
                    db.editProfile { it.copy(nightMap=on) }
                }
                SwitchRow("Kemiringan GPX",p.gradient,"Biru turun >5%, hijau landai, kuning naik 5–15%, merah ≥15%. Oranye bila elevasi tidak tersedia.") { on ->
                    db.editProfile { it.copy(gradient=on) }
                }
                Sub(
                    "Tekan lama peta untuk menambah penanda. Ikon kompas mengubah arah peta. Warna hijau menunjukkan jejak aktual."
                )
                }
            }
        }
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
    val values =
        remember(pts, speed) {
            pts.mapIndexed { i, p ->
                if (!speed) p.ele
                else if (i == 0 || p.start || p.time <= pts[i - 1].time) null
                else distance(p, pts[i - 1]) * 3600 / (p.time - pts[i - 1].time)
            }
        }
    val course = remember(pts) { Course(pts) }
    val hi = values.filterNotNull().maxOrNull()
    val lo = values.filterNotNull().minOrNull()
    if (hi == null || lo == null || pts.size < 2) {
        Sub(if (speed) "Data kecepatan belum tersedia" else "Data elevasi belum tersedia")
        return
    }
    var shown by remember(pts) { mutableIntStateOf(-1) }
    val color = accent
    val grid = edge
    val length = course.cumulative.last().coerceAtLeast(1.0)
    val suffix = if (speed) " km/j" else " m"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Sub(
            if (speed) "Kecepatan"
            else "Elevasi" + if (pts.any { it.estimated }) " • termasuk estimasi" else ""
        )
        Sub(num(lo, 1) + " – " + num(hi, 1) + suffix)
    }
    Canvas(
        mod.pointerInput(pts) {
            detectTapGestures { at ->
                val goal = length * (at.x / size.width).coerceIn(0f, 1f)
                shown =
                    course.cumulative.indices.minByOrNull { abs(course.cumulative[it] - goal) }
                        ?: -1
            }
        }
    ) {
        for (i in 0..3) drawLine(
            grid,
            Offset(0f, size.height * i / 3f),
            Offset(size.width, size.height * i / 3f),
            1.dp.toPx(),
        )
        var seg = Path()
        var begin = 0f
        var prev = 0f
        var has = false
        fun finish() {
            if (!has) return
            drawPath(seg, color, style = Stroke(2.dp.toPx()))
            seg.lineTo(prev, size.height)
            seg.lineTo(begin, size.height)
            seg.close()
            drawPath(seg, Brush.verticalGradient(listOf(color.copy(.25f), color.copy(.02f))))
            has = false
            seg = Path()
        }
        pts.forEachIndexed { i, p ->
            val v = values[i]
            if (p.start || v == null) finish()
            if (v != null) {
                val x = (course.cumulative[i] / length * size.width).toFloat()
                val y = (size.height * (.9 - .8 * (v - lo) / max(1.0, hi - lo))).toFloat()
                if (!has) {
                    seg.moveTo(x, y)
                    begin = x
                    has = true
                } else seg.lineTo(x, y)
                prev = x
                if (shown == i) drawCircle(Clay, 5.dp.toPx(), Offset(x, y))
            }
        }
        finish()
        if (covered != null) {
            val x = (covered/length).coerceIn(0.0,1.0).toFloat()*size.width
            drawLine(Clay,Offset(x,0f),Offset(x,size.height),3.dp.toPx())
            drawCircle(Clay,5.dp.toPx(),Offset(x,5.dp.toPx()))
        }
    }
    if (covered != null) Sub("Posisi sepanjang jalur • " + km(covered))
    if (shown in pts.indices) {
        val at = pts[shown]
        Sub(km(course.cumulative[shown]) + "  •  " +
            (values[shown]?.let { num(it, 1) + suffix } ?: "—") +
            if (at.estimated && !speed) " • estimasi" else "")
        if (inspect != null) Item("Tampilkan titik di peta", coords(at), I.LocationOn) { inspect(at) }
    } else if (inspect != null) Sub("Ketuk grafik untuk melihat titik di peta.")
}
