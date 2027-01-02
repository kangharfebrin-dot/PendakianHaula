package id.haula.trail

import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun TrackPage() {
    val v = hub
    val db = repo
    val data = lib
    val current = data.current
    val running by db.recording.collectAsStateWithLifecycle()
    when {
        current == null ->
            Page {
                Title("Rekam pendakian")
                Box(Modifier.fillMaxWidth().height(215.dp).clip(jumbo)) {
                    Landscape(Modifier.fillMaxSize())
                    Column(
                        Modifier.align(Alignment.BottomStart).padding(18.dp),
                        verticalArrangement = tight,
                    ) {
                        Cap("GPS mandiri", Lime)
                        Txt("Mulai dari sini", 22, white, bold)
                        Sub("Rekam perjalanan tanpa jalur acuan.", color = white)
                    }
                }
                Action("Rekam bebas", I.Navigation, orange = true) { v.push(Screen.PREP) }
                Panel {
                    Item("Ikuti GPX", "${data.trails.size} jalur tersimpan", I.Route) {
                        v.push(Screen.ROUTES)
                    }
                    Line()
                    Item("Impor jalur", "Pilih berkas .gpx", I.FileUpload) { v.importRoute() }
                    Line()
                    Item("Periksa perangkat", "GPS, sensor dan izin", I.Sensors) {
                        v.push(Screen.DEVICE)
                    }
                }
                Section("Dari rencana", "Semua") { v.push(Screen.PLANS) }
                if (data.future.isEmpty())
                    Action("Buat rencana", I.Add, alt = true) { v.push(Screen.EDIT_PLAN) }
                data.future.take(4).forEach { p ->
                    Panel {
                        Item(p.name, dateText(p.date), I.CalendarMonth) {
                            v.push(Screen.PREP, p.id)
                        }
                    }
                }
            }
        !running -> Recovery(current)
        else -> Dashboard(current)
    }
}

@Composable
fun Recovery(h: Hike) {
    val v = hub
    val db = repo
    val ctx = LocalContext.current
    Page {
        Title("Rekaman tersimpan")
        Panel {
            Txt(h.name, 20, ink, bold)
            Sub("Tersimpan terakhir • " + dateText(h.last, "d MMM, HH:mm"))
            Metrics("Jarak" to km(h.length), "Waktu" to clock(h.activeTime), "Naik" to meters(h.up))
            Note(
                "GPS sedang tidak merekam. Lanjutkan pada segmen baru agar jarak selama jeda tidak ditambahkan.",
                true,
            )
        }
        RecoveryPreview(h)
        Action("Lanjutkan rekaman", I.PlayArrow, orange = true) {
            v.locate {
                if (it && ctx.gpsOn()) ctx.trackAction("START")
                else v.message = "Aktifkan lokasi presisi dan GPS"
            }
        }
        Action("Simpan dan akhiri", I.Stop, alt = true) {
            v.ask("Akhiri pendakian?", h.name, "Simpan") {
                ctx.finishSession()
                v.push(Screen.REPORT, h.id)
            }
        }
    }
}

@Composable
fun Prepare(d: Destination) {
    val db = repo
    val data = lib
    val v = hub
    val ctx = LocalContext.current
    val p = data.plan(d.id)
    val t = data.trail(p?.trail ?: d.extra)?.takeIf { it.points.size >= 2 }
    val stats = remember(t) { t?.points?.stats() }
    val kit = remember(p, data.gear, stats) { p?.let { packing(it, data.gear, stats) } }
    var name by rememberSaveable {
        mutableStateOf(p?.name ?: t?.name ?: "Pendakian " + dateText(now(), "d MMM"))
    }
    var mode by rememberSaveable { mutableIntStateOf(data.profile.mode) }
    var auto by rememberSaveable { mutableStateOf(data.profile.autoPause) }
    var follow by rememberSaveable { mutableStateOf(t != null) }
    var starting by remember { mutableStateOf(false) }
    var turnAt by rememberSaveable { mutableLongStateOf(0L) }
    fun start() {
        if (starting || db.data.current != null) return
        if (!ctx.precise() || !ctx.gpsOn()) {
            v.message = "Aktifkan GPS dan beri izin lokasi presisi"
            return
        }
        starting = true
        val hike =
            Hike(
                name = name.trim(),
                plan = p?.id.orEmpty(),
                trail = if (follow) t?.id.orEmpty() else "",
                peakKey = p?.peakKey.orEmpty(),
                escapeTrail=p?.escapeTrail.orEmpty(),
                plannedMinutes=p?.plannedMinutes ?: 0L,
                mode = mode,
                autoPause = auto,
                packed = kit?.rows?.mapNotNull { it.snapshot() }.orEmpty(),
                plannedMeters = if (follow) stats?.distance ?: 0.0 else 0.0,
                startBattery = ctx.battery(),
                turnAt = turnAt,
            )
        db.save(hike)
        ctx.syncTurnAlarm(hike)
        ctx.trackAction("START")
        v.root(Screen.TRACK)
    }
    val notify = rememberLauncherForActivityResult(RequestPermission()) { start() }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var checkTick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) checkTick++
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val bgPermission = rememberLauncherForActivityResult(RequestPermission()) { checkTick++ }
    val stepPermission = rememberLauncherForActivityResult(RequestPermission()) { checkTick++ }
    val hasStepSensor = remember {
        ctx.getSystemService(SensorManager::class.java)?.let {
            it.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
                ?: it.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        } != null
    }
    val unrestricted = remember(checkTick) { ctx.batteryUnrestricted() }
    val bgAllowed = remember(checkTick) { ctx.backgroundLocation() }
    val stepOk = remember(checkTick) { ctx.stepAllowed() }
    val powerSave = remember(checkTick) { ctx.powerSaveOn() }
    fun permissions() {
        v.locate { ok ->
            if (!ok) v.message = "Rekaman memerlukan izin lokasi presisi."
            else if (
                Build.VERSION.SDK_INT >= 33 &&
                    ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
            )
                notify.launch(Manifest.permission.POST_NOTIFICATIONS)
            else start()
        }
    }
    Page("Siapkan rekaman") {
        Panel {
            Field("Nama perjalanan", name) { name = it }
            if (t != null) {
                SwitchRow("Ikuti jalur", follow, t.name) { follow = it }
                if (follow)
                    Metrics(
                        "Jarak GPX" to km(stats!!.distance),
                        "Naik" to meters(stats.up),
                        "Segmen" to stats.segments.toString(),
                    )
            } else Item("Rekam bebas", "Tanpa peringatan keluar rute", I.Route)
            if (p != null && kit != null) {
                Item(
                    "Periksa checklist",
                    "${kit.packed} dari ${kit.rows.size} dikemas / dikonfirmasi",
                    I.Checklist,
                ) {
                    v.push(Screen.PACK, p.id)
                }
                if (kit.packed < kit.rows.size)
                    Note(
                        "Checklist belum lengkap. Hanya barang yang dicentang masuk riwayat.",
                        true,
                    )
            }
        }
        Panel {
            TurnControl(turnAt) { turnAt = it }
            Item("Pengingat perjalanan", "Minum, makan, istirahat dan suara", I.Notifications) { v.push(Screen.ALERTS) }
            Cap("Profil GPS")
            Choices(trackingModes, mode) { mode = it }
            Sub(
                "Target tiap ${intervals[mode]} detik. Interval panjang dapat melewatkan belokan dan menunda peringatan."
            )
            SwitchRow("Jeda otomatis", auto, "Aktif setelah berhenti sekitar satu menit.") {
                auto = it
            }
            if (powerSave) {
                Item(
                    "Mode hemat daya HP aktif",
                    "Matikan agar sistem tidak memutus chip GPS saat layar mati",
                    I.BatteryAlert,
                ) {
                    ctx.openBatterySaverSettings()
                }
            }
            if (!unrestricted) {
                Item(
                    "Bebaskan penghemat baterai",
                    "Izinkan agar GPS tetap merekam saat layar HP mati",
                    I.BatterySaver,
                ) {
                    ctx.requestUnrestrictedBattery()
                }
            }
            if (!bgAllowed && Build.VERSION.SDK_INT >= 29) {
                Item(
                    "Lokasi sepanjang waktu",
                    "Disarankan agar jejak tetap stabil saat layar terkunci",
                    I.MyLocation,
                ) {
                    if (ctx.precise())
                        bgPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else
                        v.locate { ok ->
                            checkTick++
                            if (ok)
                                bgPermission.launch(
                                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                                )
                        }
                }
            }
            if (hasStepSensor && !stepOk && Build.VERSION.SDK_INT >= 29) {
                Item(
                    "Izin sensor langkah",
                    "Tahan drift GPS saat diam & bangunkan jeda otomatis seketika",
                    I.DirectionsWalk,
                ) {
                    stepPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                }
            }
            Item("Diagnostik", if (ctx.gpsOn()) "GPS aktif" else "GPS belum aktif", I.Sensors) {
                v.push(Screen.DEVICE)
            }
        }
        Departure(p,t.takeIf { follow },kit,turnAt)
        Note(
            "Rekaman tetap berjalan saat layar mati. Tunggu posisi akurat sebelum berjalan. Simpan peta dan alat navigasi cadangan."
        )
        Action(
            "Mulai merekam",
            I.PlayArrow,
            orange = true,
            enabled = !starting && name.isNotBlank(),
        ) {
            if (p != null && kit != null && kit.packed != kit.rows.size)
                v.ask(
                    "Masih ada barang yang belum dikemas",
                    "Periksa kembali checklist. Mulai rekaman dengan barang yang sudah dicentang?",
                    "Mulai",
                ) {
                    permissions()
                }
            else permissions()
        }
    }
}

@Composable
private fun StopControls(h: Hike, fix: Geo?) {
    val v = hub
    val ctx = LocalContext.current
    val controls=lib.profile.field
    val size=if (controls.gloves || controls.rain) 58 else 50
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (size>50) 5.dp else 10.dp),
    ) {
        Glyph(I.AddLocationAlt, "Tandai lokasi", soft, accent, size) {
            if (fix != null) v.push(Screen.PIN, at = fix)
            else v.message = "Tunggu posisi GPS yang akurat"
        }
        Action(
            if (h.paused) "Lanjutkan" else "Jeda",
            if (h.paused) I.PlayArrow else I.Pause,
            Modifier.weight(1f),
            orange = true,
        ) {
            val command=if (h.paused) "RESUME" else "PAUSE"
            if (controls.rain) {
                val label=if (h.paused) "Lanjutkan" else "Jeda"
                v.ask("$label rekaman?", "Mode hujan aktif. Konfirmasi perubahan rekaman.",label) {
                    if (v.db.data.current?.let { it.id==h.id && it.paused==h.paused }==true) ctx.trackAction(command)
                }
            } else ctx.trackAction(command)
        }
        Glyph(I.Stop, "Akhiri rekaman", bad.copy(.12f), bad, size) {
            v.ask("Simpan dan akhiri?", h.name + " • " + km(h.length), "Akhiri") {
                v.touchLocked = false
                ctx.trackAction("FINISH")
                v.runTask("Menyimpan rekaman…") {
                    withTimeout(8000L) { while (v.db.data.current != null) delay(100) }
                    v.db.flush()
                    v.push(Screen.REPORT, h.id)
                }
            }
        }
    }
}

@Composable
private fun Timing(h: Hike, live: Live, horizontal: Boolean=false) {
    var t by remember(h.last) { mutableLongStateOf(h.activeTime) }
    LaunchedEffect(h.last, h.paused, live.autoStopped) {
        while (!h.paused && !live.autoStopped) {
            t = h.activeTime + (now() - h.last).coerceIn(0L, 12000L)
            delay(950)
        }
    }
    val eleTitle =
        when {
            live.barometric -> "Elevasi Baro"
            live.fix?.estimated == true -> "Elevasi DEM"
            else -> "Elevasi GPS"
        }
    val layout = lib.profile.layoutFor(h.mode)
    DashboardValues(layout.order.map { index ->
        val label = when {
            index==2 -> eleTitle
            index==7 && live.derivedPace -> "Est. laju"
            else -> dashboardLabels[index]
        }
        label to when (index) {
            0 -> km(h.length)
            1 -> clock(t)
            2 -> meters(live.fix?.ele)
            3 -> meters(h.up)
            4 -> meters(h.down)
            5 -> clock(h.moving)
            6 -> meters(live.accuracy.takeIf { live.fix!=null })
            7 -> if (live.fix==null) "—" else num(live.speed*3.6,1)+" km/j"
            8 -> if (live.battery<0) "—" else "${live.battery}%"
            else -> live.progress?.takeIf { live.fix!=null }?.let { km(it.total-it.covered) } ?: "—"
        }
    },layout.format,horizontal)
}

@Composable
fun Dashboard(h: Hike) {
    val ctx = LocalContext.current
    val v = hub
    val db = repo
    val data = lib
    val live by db.live.collectAsStateWithLifecycle()
    val back by db.backtrack.collectAsStateWithLifecycle()
    val peaks by db.peaks.collectAsStateWithLifecycle()
    val expanded = mapExpansion()
    var heading by rememberSaveable { mutableStateOf(false) }
    val safe = currentRecordedPosition(live) && !h.paused
    val gps = live.fix.takeIf { safe }
    var tab by rememberSaveable { mutableIntStateOf(when(v.dest.tool) {
        "B03","B04" -> 2
        "P08","H11","H12","H14","H15","H16","H17","H18","H31","H42","H53" -> 1
        "P03" -> 0
        else -> data.profile.trackingScreen
    }) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var recenter by remember(h.id) { mutableIntStateOf(0) }
    val trackCamera = rememberMapCamera()
    var activeMap by remember { mutableStateOf<HaulaMap?>(null) }
    val controls=data.profile.field
    val quick=idleControls(controls.graphics.minimal)
    val critical=controls.critical && live.battery in 0..data.profile.lowBattery
    var rainArmed by rememberSaveable(h.id,controls.rain) { mutableStateOf(controls.rain) }
    LaunchedEffect(rainArmed) {
        if (rainArmed) { v.touchLocked=true;rainArmed=false }
    }
    var guides by rememberSaveable { mutableStateOf(true) }
    var rings by rememberSaveable { mutableStateOf(false) }
    val t = data.trail(h.navigationId)
    var layers by remember { mutableStateOf(false) }
    val track = if (back.isNotEmpty()) back else t?.points.orEmpty()
    val candidates=remember(data.hikes,h.trail) {data.history.filter {it.trail==h.trail && it.trail.isNotBlank() && it.returnCount==0 && !it.usingExit}}
    var partner by rememberSaveable(h.id,controls.partner) {
        mutableStateOf(if (controls.partner) candidates.firstOrNull()?.id.orEmpty() else "")
    }
    val peer=candidates.find {it.id==partner}.takeIf {back.isEmpty() && !h.usingExit}
    val comparison=partnerMark(peer?.id.orEmpty(),live,h)
    val pin = data.pins.firstOrNull { it.id == h.targetPin }
    val stops by rememberStops(t)
    val match = live.progress.takeIf { safe }
    val ahead = remember(stops,track,match,live.offRoute,back.isEmpty()) {
        if (match != null && back.isEmpty() && !live.offRoute) upcomingStops(stops,track,match) else emptyList()
    }
    val upcoming = ahead.firstOrNull()
    val fork=live.fork.takeIf { safe && !live.offRoute && match!=null && data.profile.field.forks }
    val focus=if (match==null || live.offRoute || match.alternative!=null) null else
        listOfNotNull(fork?.along,upcoming?.along).minOrNull()?.minus(match.covered)
    val pos = pin?.at ?: if (live.offRoute) match?.closestPoint else match?.next
    val routeLabel = if (back.isNotEmpty()) "jejak pulang" else if (h.usingExit) "jalur keluar" else "GPX"
    val clipboard = LocalClipboardManager.current
    val warning = !safe || live.offRoute
    val stale = !safe && live.fix != null
    val stateText = if (stale && !h.paused && (live.acceptedAt != null || live.status == "Merekam"))
        "Menunggu posisi baru" else live.status
    DisposableEffect(Unit) {
        onDispose { if (db.data.current == null) v.touchLocked = false }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val short = maxWidth >= 600.dp && maxHeight < 420.dp
    Column(Modifier.fillMaxSize()) {
        if (!expanded) Column(
            Modifier.padding(horizontal = 14.dp, vertical = if (short) 3.dp else 9.dp),
            verticalArrangement = Arrangement.spacedBy(if (short) 3.dp else 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = tight) {
                Box(Modifier.size(10.dp).background(if (warning) Clay else accent, CircleShape))
                Txt(stateText, 13, if (warning) warn else accent, bold, Modifier.weight(1f))
                if (safe) Txt("± " + meters(live.accuracy), 12, muted, bold)
                Ic(I.BatteryFull, accent, 17)
                Txt(if (live.battery >= 0) "${live.battery}%" else "—", 12, muted)
                Glyph(I.Lock, "Kunci layar sentuh", card, sz = 36) { v.touchLocked = true }
                Glyph(I.HealthAndSafety, "Darurat", card, sz = 40) { v.push(Screen.SAFETY) }
                Glyph(I.Layers, "Lapisan", card, sz = 36) { layers = true }
            }
            if (live.powerSave) {
                Box(
                    Modifier.fillMaxWidth()
                        .clip(small)
                        .background(Clay.copy(.16f))
                        .clickable { ctx.openBatterySaverSettings() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Txt(
                        "Penghemat daya HP aktif • Ketuk untuk matikan agar GPS stabil saat layar mati",
                        11,
                        warn,
                        bold,
                    )
                }
            }
            Choices(listOf("Peta", "Statistik", "Kompas", "Elevasi", "Minimal"), tab) { tab = it }
        }
        if (tab == 0) {
            Box(Modifier.fillMaxWidth().weight(1f).revealOnTouch(quick)) {
                val profile = if (critical) data.profile.copy(showRelief=false,showContours=false,showPlaces=false,gradient=false) else data.profile
                val scene =
                    Scene(
                        profile,
                        if (profile.showReferences || back.isNotEmpty()) track else emptyList(),
                        live.points,
                        pins = rememberedMapPins(data.pins,t?.pins.orEmpty(),profile,pin?.id),
                        peaks = if (profile.showPeaks) peaks else emptyList(),
                        position = live.fix,
                        companion=comparison.first?.at,
                        lastKnown = stale,
                        accuracy = live.accuracy.takeIf { safe },
                        observedAt=live.acceptedAt, motionSpeed=live.speed, signalPower=live.medianSignal,
                        stepSketch=!h.paused && live.fix!=null,
                        target = pin?.at,
                        off = safe && live.offRoute,
                        dark = card.luminance() < .4f, guides = guides, rings = rings,
                    )
                val indicator=rememberMapIndicator(scene,recenter)
                val signalWarning=indicator?.warning
                MapSurface(
                    scene,
                    Modifier.fillMaxSize(),
                    gps ?: track.firstOrNull() ?: v.mapCenter,
                    if (gps != null) 15 else v.mapZoom,
                    track,
                    follow,
                    heading = heading,
                    onTurn = { heading = false },
                    camera = trackCamera,
                    recenter = recenter,
                    viewDot = indicator,
                    zoomButtons=quick.visible,
                    advance = match?.next.takeIf { data.profile.field.lead && !live.offRoute && match?.alternative==null && live.insight.usable },
                    focusMeters = focus.takeIf { data.profile.field.autoZoom && live.insight.usable },
                    onPan = { follow = false },
                    ready = { activeMap=it },
                )
                Column(Modifier.align(Alignment.CenterStart).padding(12.dp),verticalArrangement=tight) {
                    if(quick.visible) {
                        DirectionButtons(heading) { heading = it }
                        Glyph(I.Terrain,"Medan 3D langsung",card) { v.push(Screen.TERRAIN,h.id,"live",gps) }
                    } else Glyph(I.MoreHoriz,"Tampilkan alat rekaman",card) { quick.show() }
                    if(expanded) {
                        Glyph(I.Lock,"Kunci layar sentuh",card) { v.touchLocked = true }
                        Glyph(I.HealthAndSafety,"Darurat",card) { v.push(Screen.SAFETY) }
                    }
                }
                if(quick.visible) QuickTools(activeMap,Modifier.align(Alignment.BottomCenter).padding(bottom=32.dp),onMove={follow=false})
                if (peer!=null && !critical && safe && !live.offRoute) Box(Modifier.align(Alignment.TopStart).padding(start=6.dp,top=65.dp)) {
                    Tag(comparison.second,white,Color(0xff75219b))
                }
                if (critical) Box(Modifier.align(Alignment.TopStart).padding(5.dp)) { Tag("Hemat",Deep,Lime) }
                Box(Modifier.align(if (controls.hand==1) Alignment.BottomStart else Alignment.BottomEnd).padding(12.dp).padding(bottom=controls.graphics.dockOffset(!expanded).dp)) {
                    Glyph(
                        I.MyLocation,
                        "Ikuti posisi",
                        if (follow) Pine else card,
                        if (follow) white else accent,
                        sz=controls.touchSize,
                    ) {
                        recenter++
                        follow = true
                    }
                }
                if (stale) Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                    Tag("Posisi terakhir • " + dateText(live.fix!!.time, "HH:mm:ss"), Deep, Lime)
                } else if (live.offRoute)
                    Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                        Tag("Di luar $routeLabel • " + meters(match?.offset), white, bad)
                    }
                else if (signalWarning!=null) {
                    Box(Modifier.align(Alignment.TopCenter).padding(horizontal=58.dp,vertical=8.dp)) {
                        Tag(signalWarning,Deep,Lime)
                    }
                } else if (fork!=null && match!=null && follow) {
                    Box(Modifier.align(Alignment.TopCenter).padding(top=8.dp)) {
                        JunctionCard(fork,fork.along-match.covered) {
                            v.push(Screen.MAP,if (back.isEmpty()) h.navigationId else h.id,"fork",fork.at)
                        }
                    }
                } else if (safe && (live.insight.recovering || match?.alternative!=null)) {
                    Box(Modifier.align(Alignment.TopCenter).padding(10.dp)) {
                        Tag(if (live.insight.recovering) live.insight.label(true) else "Dua kemungkinan posisi",white,Deep)
                    }
                }
            }
        } else
            Column(
                Modifier.weight(1f)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = gap,
            ) {
                when (tab) {
                    1 ->
                        Panel {
                            Txt(h.name, 18, ink, bold)
                            Metrics(
                                "Naik" to meters(h.up),
                                "Turun" to meters(h.down),
                                "Tertinggi" to meters(h.top),
                            )
                            Metrics(
                                "Bergerak" to clock(h.moving),
                                "Berhenti¹" to
                                    clock((now() - h.started - h.moving).coerceAtLeast(0)),
                                "Laju" to
                                    (if (h.length > 1)
                                        num(h.moving / 60.0 / h.length, 1) + " mnt/km"
                                    else "—"),
                            )
                            Metrics(
                                (if(live.derivedPace) "Est. saat ini" else "Saat ini") to
                                    (if (safe) num(live.speed * 3.6, 1) + " km/j" else "—"),
                                "Rata-rata" to
                                    (if (h.moving > 0) num(h.length * 3600 / h.moving, 1) + " km/j"
                                    else "—"),
                            )
                            Sub(
                                "¹ Termasuk jeda dan waktu tanpa titik GPS. Ketinggian GPS dapat berbeda dari elevasi medan."
                            )
                            if (h.startBattery > live.battery && live.battery > 0)
                                Sub(
                                    "Baterai berkurang ${h.startBattery-live.battery} poin sejak mulai."
                                )
                            Sub("Target GPS ${live.interval}s • " + remainingBattery(h, live.battery))
                    SkySelector(h)
                    if (h.powerLog.isNotEmpty()) {
                        var showPower by rememberSaveable(h.id) { mutableStateOf(false) }
                        SwitchRow("Daya menurut sinyal GPS",showPower) { showPower=it }
                        if (showPower) EnergyPanel(h)
                    }
                    TurnControl(h.turnAt) { at ->
                        db.updateHike(h.id) {
                            val updated = it.copy(turnAt = at, alerts = it.alerts - "turn")
                            ctx.syncTurnAlarm(updated)
                            updated
                        }
                    }
                    if (candidates.isNotEmpty() && back.isEmpty() && !h.usingExit) {
                        Pick("Rekan virtual",peer?.name ?: "Nonaktif",listOf("Nonaktif")+candidates.map {it.name+" • "+dateText(it.started,"d MMM yy")}) {
                            partner=candidates.getOrNull(it-1)?.id.orEmpty()
                        }
                        if (peer!=null) Sub("Cincin ungu • "+comparison.second+". Selisih jarak sejak titik pertama pada waktu berjalan yang sama termasuk jeda. Bukan posisi orang lain.")
                    }
                    ExitControl(h)
                    LatestReport(h)
                    InsightPanel(h,live,safe)
                    PowerDestination(h,live,track,match)
                    LiveCheck(h,live)
                    SupplyLedger(h)
                    if (match!=null && ahead.isNotEmpty() && !h.paused) {
                        Cap("Di depan • sepanjang jalur")
                        for (point in ahead) {
                            val left=point.along-match.covered
                            Item(point.pin.name,eta(h,left),if (point.pin.type=="Sumber air") I.WaterDrop else I.Place,trailDistance(left)) {
                                v.push(Screen.MAP,h.navigationId,point.pin.name,point.pin.at)
                            }
                        }
                        Sub("Perkiraan dari laju bergerak. Pos ditampilkan sampai batas segmen GPX.")
                    }
                    DashboardPicker(h.mode)
                    BackByDaylight(h,live.points,safe)
                    Link("Pengingat perjalanan") { v.push(Screen.ALERTS) }
                    ElevationChart(live.points, speed = true)
                        }
                    2 -> {
                        if (pin == null && match != null) {
                            Sub(if (live.offRoute) "Arah ke titik terdekat pada $routeLabel. Periksa medan sebelum bergerak."
                                else "Arah ke titik berikut pada $routeLabel.")
                        }
                        CompassPanel(gps, pos)
                    }
                    3 ->
                        Panel {
                            Cap("Profil terekam")
                            ElevationChart(live.points)
                            Metrics("Total naik" to meters(h.up), "Total turun" to meters(h.down))
                            if (track.isNotEmpty()) {
                                Cap(if (back.isEmpty()) "Rencana" else "Jalur pulang")
                                val index by rememberRouteIndex(track)
                                val route = index
                                if (route != null) {
                                    val here = if (match != null && !live.offRoute) route.locateMatch(match) else null
                                    var cursor by rememberSaveable { mutableDoubleStateOf(-1.0) }
                                    val location = if (cursor >= 0) route.point(cursor) else here
                                    RouteChart(route, location) { cursor = it.index }
                                    if (here != null) {
                                        val leg = route.segment(here.segment)
                                        val label = if (route.segments > 1) "Sisa segmen" else "Sisa jalur"
                                        Metrics(label to km(leg.end.along-here.along), "Naik lagi" to meters((leg.end.up-here.up).takeIf { route.verticalKnown }),
                                            "Turun lagi" to meters((leg.end.down-here.down).takeIf { route.verticalKnown }))
                                        val bends by rememberBends(route)
                                        val next = bends?.aheadOf(here)
                                        if (next != null) {
                                            val left = next.point.along - here.along
                                            Sub("Bentuk GPX • ${next.label} ${num(abs(next.angle),0)}° dalam ${trailDistance(left)}")
                                        }
                                        val hill = route.climbAhead(here)
                                        if (hill != null) {
                                            val rest = hill.end.up - max(here.up,hill.start.up)
                                            val whenText = if (here.along >= hill.start.along) "Sedang menanjak"
                                                else "Tanjakan dalam " + meters(hill.start.along - here.along)
                                            Sub(whenText + "  •  " + meters(rest) + " naik hingga ujung tanjakan")
                                        }
                                        if (here.segment < route.segments-1)
                                            Note("GPX terputus di akhir segmen. Periksa kelanjutan jalur.", true)
                                    }
                                    if (cursor >= 0 && location != null) {
                                        Item("Titik pilihan • ${km(location.along)}",
                                            meters(location.at.ele) + " • " + percentGrade(route.slope(location)), I.Place) {
                                            v.push(Screen.MAP, h.id, at = location.at)
                                        }
                                        Link("Kembali ke posisi rekaman") { cursor = -1.0 }
                                    }
                                    if (back.isEmpty() && t != null)
                                        Link("Jelajahi jalur") { v.push(Screen.EXPLORE, t.id, location?.index?.toString().orEmpty()) }
                                }
                            }
                        }
                    else -> {
                        Cap("Tampilan minimal")
                        Txt(km(h.length), 44, accent, bold)
                        Txt(clock(h.activeTime), 34, ink, bold)
                        Txt(meters(gps?.ele), 34, ink, bold)
                        Sub("Interval GPS ${live.interval} detik • ${trackingModes[h.mode]}")
                        Action("Kunci layar sentuh", I.Lock, alt = true) { v.touchLocked = true }
                    }
                }
                if (gps != null)
                    Item(
                        coords(gps),
                        "Posisi terakhir • " + dateText(gps.time, "HH:mm:ss"),
                        I.ContentCopy,
                    ) {
                        clipboard.setText(AnnotatedString(coords(gps)))
                        v.message = "Koordinat disalin"
                    }
                if (pin != null) {
                    TargetAlert(h,pin)
                    Link("Lepas tujuan") { db.updateHike(h.id) { it.copy(targetPin = "",pinRadius=0,repeatPin=false,pinExited=false) } }
                }
                if (gps != null) Link("Tandai sinyal seluler di sini") {
                    v.push(Screen.PIN,id="Sinyal seluler",extra="Sinyal seluler",at=gps)
                }
                Action("Pilih penanda tujuan", I.Place, alt = true) { v.push(Screen.PINS) }
                if (h.plan != "")
                    Action("Rencana & perlengkapan", I.Backpack, alt = true) {
                        v.push(Screen.PLAN, h.plan)
                    }
                Note("Arah kompas adalah garis lurus. Tetap ikuti jalur yang sudah diperiksa.")
            }
        if (!expanded) Surface(color = card) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = if (short) 5.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 10.dp),
            ) {
                if (match!=null || (pin!=null && gps!=null)) Column(
                    if (short) Modifier.heightIn(max=46.dp).verticalScroll(rememberScrollState()) else Modifier,
                    verticalArrangement = Arrangement.spacedBy(if (short) 3.dp else 10.dp)
                ) {
                    if (pin != null && gps != null)
                        Sub(pin.name + " • " + meters(distance(gps, pin.at)) + " garis lurus")
                    if (match != null) {
                        if (upcoming != null && safe && !h.paused) {
                            val left = upcoming.along - match.covered
                            Txt("${upcoming.pin.name} • ${meters(left)} • ${eta(h,left)}",13,accent,bold,lines=2)
                        }
                        Sub(
                            (if (back.isEmpty()) "GPX" else "Kembali") +
                                " • ${num(match.percent,0)}% • sisa " +
                                km(match.total - match.covered) +
                                " • selisih " +
                                meters(match.offset)
                        )
                        Gauge(match.covered, match.total, if (live.offRoute) bad else accent)
                        if (match.alternative!=null && !live.offRoute) {
                            if(match.passEvidence!=0) {
                                val earlier=(match.covered<match.alternative)==(match.passEvidence==1)
                                Sub("Arah langkah sesuai lintasan "+if(earlier) "lebih awal. Periksa pilihan." else "berikutnya. Periksa pilihan.")
                            }
                            Txt("Jalur bertumpuk • ${km(match.covered)}  →  pilih ${km(match.alternative)}",
                                13, accent,bold,Modifier.fillMaxWidth().clickable { ctx.trackAction("OTHER_PASS") }.padding(vertical=7.dp))
                        }
                    }
                }
                val numbers=if (safe) live else live.copy(fix = null, speed = 0.0, barometric = false)
                if (!short) Timing(h,numbers)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = gap,
                ) {
                    if (short) Box(Modifier.weight(1.2f)) { Timing(h,numbers,true) }
                    Box(Modifier.weight(1f)) { StopControls(h, gps.takeIf { safe && !h.paused }) }
                    Glyph(
                        I.Undo,
                        "Kembali lewat jejak",
                        if (back.isNotEmpty()) Lime else soft,
                        if (back.isNotEmpty()) Deep else accent,
                        50,
                    ) {
                        if (back.isNotEmpty()) {
                            ctx.trackAction("OUTBOUND")
                            v.message = "Jejak balik dinonaktifkan"
                        } else if (live.points.size < 2)
                            v.message = "Jejak belum cukup untuk diikuti"
                        else
                            v.ask(
                                "Ikuti jejak pulang?",
                                "Arah dan peringatan beralih ke jejak yang sudah terekam. Celah rekaman tidak disambungkan. Tekan tombol panah balik lagi untuk mengakhirinya.",
                                "Ikuti",
                            ) {
                                ctx.trackAction("RETURN")
                                tab = 0
                                follow = true
                            }
                    }
                }
            }
        }
    }
    if (v.touchLocked) {
        TouchLockOverlay { v.touchLocked = false }
    }
    }
    if (layers) LayerDialog(if (track.size > 1) guides else null, { guides = it }, rings, { rings = it }) { layers = false }
}

@Composable
private fun TouchLockOverlay(onUnlock: () -> Unit) {
    BackHandler { }
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.22f))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        Surface(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 28.dp)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Buka kunci layar"
                        onLongClick("Buka kunci layar") {
                            onUnlock()
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val job =
                                    scope.launch {
                                        // Elapsed display time is independent of the animator scale.
                                        val first = withFrameNanos { it }
                                        do {
                                            val held = withFrameNanos { it } - first
                                            progress = (held / 1_100_000_000f).coerceIn(0f,1f)
                                        } while (progress < 1f)
                                        onUnlock()
                                    }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    job.cancel()
                                    progress = 0f
                                }
                            }
                        )
                    },
            color = Deep,
            shape = round,
            shadowElevation = 10.dp,
        ) {
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Ic(I.Lock, Lime, 20)
                    Txt("Layar terkunci • Tahan 1 detik untuk buka", 13, white, bold)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(pill),
                    color = Lime,
                    trackColor = white.copy(alpha = 0.2f),
                )
            }
        }
    }
}
