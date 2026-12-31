package id.haula.trail

import android.Manifest
import android.content.Intent
import android.hardware.*
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun compassReading(): Float? = sensorBearing().angle

internal data class SensorBearing(val angle:Float?=null,val weak:Boolean=false)

@Composable
internal fun sensorBearing(): SensorBearing {
    val ctx = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var heading by remember { mutableStateOf(SensorBearing()) }
    DisposableEffect(lifecycle) {
        val sensors = ctx.getSystemService(SensorManager::class.java)
        val rotation = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravity = FloatArray(3)
        val magnetic = FloatArray(3)
        var haveGravity=false
        var quality=SensorManager.SENSOR_STATUS_UNRELIABLE
        var haveMagnetic=false
        val mat = FloatArray(9)
        val displayMat = FloatArray(9)
        val angles = FloatArray(3)
        val watcher =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val type=event.sensor.type
                    if (type==Sensor.TYPE_MAGNETIC_FIELD || type==Sensor.TYPE_ROTATION_VECTOR) {
                        quality=event.accuracy
                        if (quality<=SensorManager.SENSOR_STATUS_UNRELIABLE) {
                            haveMagnetic=false
                            heading=SensorBearing()
                            return
                        }
                    }
                    if (type==Sensor.TYPE_ROTATION_VECTOR) {
                        SensorManager.getRotationMatrixFromVector(mat,event.values)
                    } else {
                        if (type==Sensor.TYPE_ACCELEROMETER) {
                            event.values.copyInto(gravity,endIndex=3)
                            haveGravity=true
                        } else {
                            event.values.copyInto(magnetic,endIndex=3)
                            haveMagnetic=true
                        }
                        // A fresh acceleration sample cannot restore a rejected compass.
                        if (!haveGravity || !haveMagnetic || !SensorManager.getRotationMatrix(mat,null,gravity,magnetic)) {
                            heading=SensorBearing()
                            return
                        }
                    }
                    val (axisX, axisY) = when (view.display?.rotation) {
                        android.view.Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        android.view.Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        android.view.Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    if (!SensorManager.remapCoordinateSystem(mat, axisX, axisY, displayMat)) return
                    SensorManager.getOrientation(displayMat, angles)
                    val angle=angles[0].takeIf { it.isFinite() }?.let { azimuth(it/RAD).toFloat() }
                    heading=SensorBearing(angle,quality==SensorManager.SENSOR_STATUS_ACCURACY_LOW)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    if (sensor?.type!=Sensor.TYPE_MAGNETIC_FIELD && sensor?.type!=Sensor.TYPE_ROTATION_VECTOR) return
                    if (accuracy<=SensorManager.SENSOR_STATUS_UNRELIABLE) {
                        haveMagnetic=false
                        heading=SensorBearing()
                    } else if (heading.angle!=null) {
                        heading=heading.copy(weak=accuracy==SensorManager.SENSOR_STATUS_ACCURACY_LOW)
                    }
                    quality=accuracy
                }
            }
        val observer =
            androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    if (rotation != null)
                        sensors.registerListener(watcher, rotation, SensorManager.SENSOR_DELAY_UI)
                    else if (mag != null && accel != null)
                        listOf(mag, accel).forEach {
                            sensors.registerListener(watcher, it, SensorManager.SENSOR_DELAY_UI)
                        }
                } else if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                    haveMagnetic=false
                    haveGravity=false
                    heading=SensorBearing()
                    sensors.unregisterListener(watcher)
                }
            }
        lifecycle.lifecycle.addObserver(observer)
        onDispose {
            lifecycle.lifecycle.removeObserver(observer)
            sensors.unregisterListener(watcher)
        }
    }
    return heading
}

@Composable
fun CompassPanel(pos: Geo?, target: Geo?) {
    val signal = sensorBearing()
    val reading = signal.angle
    val declination =
        pos?.let {
            GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), it.ele?.toFloat() ?: 0f, now())
                .declination
        } ?: 0f
    val degree = reading?.let { (it + declination + 360) % 360 }
    val to = if (pos != null && target != null && distance(pos,target) >= 1.0)
        bearing(pos, target).toFloat() else null
    Panel {
        Cap(if (pos != null) "Utara geografis • perkiraan" else "Utara magnetik")
        val c = accent
        val line = muted
        if (signal.weak) Sub("Kompas kurang andal • jauhkan HP dari benda bermagnet.")
        if (degree == null) Item("Orientasi belum terbaca", "Arah tujuan tetap dapat dihitung dari koordinat.", I.Explore)
        else Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(206.dp)) {
                val r = size.minDimension * .47f
                val half = size.minDimension / 2
                drawCircle(c.copy(.07f), r)
                rotate(-degree) {
                        for (i in 0..71) rotate(i * 5f) {
                            drawLine(
                                if (i == 0) Clay else line,
                                Offset(half, half - r),
                                Offset(
                                    half,
                                    half - r + if (i % 9 == 0) 15.dp.toPx() else 6.dp.toPx(),
                                ),
                                if (i % 9 == 0) 3.dp.toPx() else 1.dp.toPx(),
                            )
                        }
                        drawCircle(Clay, 4.dp.toPx(), Offset(half, half - r + 23.dp.toPx()))
                    }
                if (to != null)
                    rotate(to - degree) {
                        val p =
                            Path().apply {
                                moveTo(half, half - r + 28.dp.toPx())
                                lineTo(half + 10.dp.toPx(), half - r + 49.dp.toPx())
                                lineTo(half, half - r + 44.dp.toPx())
                                lineTo(half - 10.dp.toPx(), half - r + 49.dp.toPx())
                                close()
                            }
                        drawPath(p, c)
                    }
            }
            Txt("${degree.roundToInt()%360}°", 30, ink, bold)
        }
        if (to != null)
            Txt(
                "Tujuan • ${to.roundToInt()%360}°  /  " + meters(distance(pos!!, target!!)),
                15,
                accent,
                bold,
            )
        Sub(
            if (degree == null) "Periksa ketersediaan sensor dan kalibrasi kompas."
            else
                "Pegang ponsel datar. Arah mengikuti bagian atas layar. Oranye menandai utara. Jauhkan dari benda magnetik."
        )
    }
}

@Composable
fun Diagnostics() {
    val v = hub
    val db = repo
    val ctx = LocalContext.current
    val manager = ctx.getSystemService(SensorManager::class.java)
    val power = ctx.getSystemService(PowerManager::class.java)
    var live by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var permission by remember { mutableStateOf(ctx.precise()) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                refresh++
                permission = ctx.precise()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val bgPermission = rememberLauncherForActivityResult(RequestPermission()) { refresh++ }
    val stepPermission = rememberLauncherForActivityResult(RequestPermission()) { refresh++ }
    val test = remember(live) { ReceiverCheck() }
    val signal = watchPosition(live,test)
    val gps = signal.current
    val size = remember {
        runCatching { ctx.assets.openFd("indonesia.map").use { it.length } }.getOrDefault(0L)
    }
    val count by produceState(0) { value = withContext(Dispatchers.IO) { db.terrain?.count ?: 0 } }
    key(refresh) {
        Page("Diagnostik") {
            Panel {
                Title(Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL)
                Sub("Android ${Build.VERSION.RELEASE} • API ${Build.VERSION.SDK_INT}")
                Item(
                    "Baterai",
                    if (power.isPowerSaveMode) "Mode hemat daya aktif" else "Mode biasa",
                    I.BatteryFull,
                    "${ctx.battery()}%",
                )
                Item("Izin lokasi", if (permission) "Presisi" else "Belum presisi", I.LocationOn) {
                    v.locate { permission = it }
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    val bg = ctx.backgroundLocation()
                    Item(
                        "Lokasi layar mati",
                        if (bg) "Sepanjang waktu" else "Saat digunakan • ketuk untuk sepanjang waktu",
                        I.MyLocation,
                    ) {
                        if (ctx.precise())
                            bgPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        else
                            v.locate { ok ->
                                permission = ok
                                if (ok)
                                    bgPermission.launch(
                                        Manifest.permission.ACCESS_BACKGROUND_LOCATION
                                    )
                            }
                    }
                }
                val unrestricted = ctx.batteryUnrestricted()
                Item(
                    "Baterai latar belakang",
                    if (unrestricted) "Tanpa batas • tetap uji saat layar mati"
                    else "Dibatasi sistem • ketuk untuk izinkan",
                    I.BatterySaver,
                ) {
                    ctx.requestUnrestrictedBattery()
                }
                if (
                    Build.VERSION.SDK_INT >= 29 &&
                        (manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null ||
                            manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null)
                ) {
                    val stepOk = ctx.stepAllowed()
                    Item(
                        "Izin sensor langkah",
                        if (stepOk) "Diizinkan • penahan drift & jeda otomatis aktif"
                        else "Belum diizinkan • ketuk untuk aktifkan",
                        I.DirectionsWalk,
                    ) {
                        stepPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                }
                Item("GPS", if (ctx.gpsOn()) "Aktif" else "Tidak aktif", I.GpsFixed) {
                    ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
                Link("Periksa ulang") {
                    refresh++
                    permission = ctx.precise()
                }
                Sub(
                    if (unrestricted) "Penghematan aplikasi dikecualikan."
                    else "Penghematan sistem dapat memengaruhi rekaman. Uji saat layar terkunci."
                )
                Action("Pengaturan aplikasi", I.Settings, alt = true) {
                    ctx.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            ("package:" + ctx.packageName).toUri(),
                        )
                    )
                }
            }
            Panel {
                Cap("Uji sinyal")
                SwitchRow("Baca posisi sekarang", live) { on ->
                    if (on)
                        v.locate { ok ->
                            permission = ok
                            live = ok
                        }
                    else live = false
                }
                if (!live) CalibrationHistory(lib.profile)
                if (live) {
                    val report = signal.sky
                    val ttff = signal.firstFixMs
                    if (report != null || ttff != null) {
                        Metrics(
                            "Terlihat" to (report?.total?.toString() ?: "—"),
                            "Dipakai" to (report?.used?.toString() ?: "—"),
                            "Posisi awal" to (ttff?.let { num(it / 1000.0, 1) + " dtk" } ?: "—"),
                        )
                        for (row in report?.groups.orEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = gap) {
                                Txt(row.system, 12, ink, bold, Modifier.width(76.dp))
                                Box(Modifier.weight(1f)) { Gauge(row.used, row.visible) }
                                Sub("${row.used}/${row.visible}")
                            }
                        }
                        Sub("Dipakai untuk posisi terakhir menurut Android. Waktu posisi awal muncul jika penerima melaporkannya.")
                    }
                    ReceiverPanel(test,signal)
                    if (gps == null) {
                        if (!signal.enabled || signal.preview != null || signal.satellites.isBlank()) Sub(signal.message)
                        Sub("Posisi baru belum tersedia. Cari tempat dengan pandangan langit lebih luas jika memungkinkan.")
                    }
                    else {
                        val at = gps.geo(ctx)
                        Item(
                            coords(at),
                            "Akurasi ± " +
                                meters(gps.accuracy.toDouble()) +
                                " • MDPL " +
                                meters(at.ele),
                            I.MyLocation,
                        )
                    }
                }
            }
            PerformancePanel()
            Panel {
                Cap("Sensor di perangkat")
                listOf(
                        "Kompas" to Sensor.TYPE_MAGNETIC_FIELD,
                        "Barometer" to Sensor.TYPE_PRESSURE,
                        "Akselerometer" to Sensor.TYPE_ACCELEROMETER,
                        "Giroskop" to Sensor.TYPE_GYROSCOPE,
                        "Vektor rotasi" to Sensor.TYPE_ROTATION_VECTOR,
                    )
                    .forEach { (name, type) ->
                        Item(
                            name,
                            manager.getDefaultSensor(type)?.name ?: "Tidak tersedia",
                            I.Sensors,
                        )
                    }
            }
            CompassPanel(gps?.geo(ctx), null)
            Panel {
                Cap("Data bawaan")
                Item(
                    "Peta Indonesia",
                    if (size > 0) num(size / 1e6, 1) + " MB" else "Tidak terbaca",
                    I.Map,
                )
                Item("Elevasi", "$count bagian medan", I.Landscape)
                Item("Ruang kosong", num(ctx.filesDir.usableSpace / 1e9, 1) + " GB", I.Storage)
            }
        }
    }
}
