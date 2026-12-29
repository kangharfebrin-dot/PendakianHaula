package id.haula.trail

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.net.Uri
import android.os.*
import android.provider.Settings
import kotlin.math.*
import kotlinx.coroutines.*

data class Live(
    val points: List<Geo> = emptyList(),
    val fix: Geo? = null,
    val accuracy: Double? = null,
    val speed: Double = 0.0,
    val status: String = "Menunggu GPS",
    val progress: Match? = null,
    val offRoute: Boolean = false,
    val autoStopped: Boolean = false,
    val battery: Int = -1,
    val interval: Int = 6,
    val barometric: Boolean = false,
    val powerSave: Boolean = false,
    // Monotonic timestamp of a usable sample. Never persist across sessions or reboots.
    val acceptedAt: Long? = null,
)

fun Context.battery() =
    getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

fun Context.precise() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

fun Context.backgroundLocation() =
    Build.VERSION.SDK_INT < 29 ||
        checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

fun Context.stepAllowed() =
    Build.VERSION.SDK_INT < 29 ||
        checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

fun Context.powerSaveOn() = runCatching {
    getSystemService(PowerManager::class.java).isPowerSaveMode
}.getOrDefault(false)

fun Context.openBatterySaverSettings() {
    val saver = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(saver) }.onFailure { runCatching { startActivity(fallback) } }
}

fun Context.batteryUnrestricted() = runCatching {
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
}.getOrDefault(true)

@SuppressLint("BatteryLife")
fun Context.requestUnrestrictedBattery() {
    val uri = Uri.parse("package:$packageName")
    val direct =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val details =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(direct) }.onFailure { runCatching { startActivity(details) } }
}

fun Context.gpsOn() = runCatching {
    getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)
}.getOrDefault(false)

fun Context.trackAction(action: String) {
    val intent = Intent(this, TrackService::class.java).setAction(action)
    try {
        if (action == "START") startForegroundService(intent) else startService(intent)
    } catch (e: Exception) {
        store.error.value = "Rekaman tidak dapat dimulai. Periksa izin lokasi. " + e.message
    }
}

fun Context.finishSession() {
    val current = store.data.current ?: return
    val power = battery()
    store.change { lib ->
        lib.copy(
            hikes =
                lib.hikes.map {
                    if (it.id == current.id)
                        it.copy(end = now(), paused = false, endBattery = power)
                    else it
                },
            plans = lib.plans.map { if (it.id == current.plan) it.copy(closed = true) else it },
        )
    }
    store.recording.value = false
    store.backtrack.value = emptyList()
    store.live.value = Live()
    syncTurnAlarm(null)
    runCatching { getSystemService(NotificationManager::class.java)?.cancel(86) }
}

class TrackService : Service(), LocationListener, SensorEventListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gps by lazy { getSystemService(LocationManager::class.java) }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val barometer = BarometerAltimeter()
    private val steps = StepMotionTracker()
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val wakeLock by lazy {
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "haula:tracking").apply {
            setReferenceCounted(false)
        }
    }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val voice by lazy { Voice(this) }
    private var schedule: Job? = null
    private var stops = emptyList<Milestone>()
    private var interval = 6
    private var running = false
    private var needSegment = true
    private var rejoining = false
    private var course: Course? = null
    private var previous: Double? = null
    private var headingBase: Geo? = null
    private var nearPin = ""
    private var resumeAt = 0L
    private var lastMove = 0L
    private var lastTick = 0L
    private var lastSignal = 0L
    private var lastCallback = 0L
    private var lastRebind = 0L
    private val acquisition = Acquisition()
    private var lastAlert = 0L
    private var lowWarned = false
    private var signalWarned = false
    private var offCount = 0
    private var stats = PathStats()
    private val live
        get() = store.live.value

    private val session
        get() = store.data.current

    private var sessionId = ""
    private var lastKnown = -1L

    private fun holdWakeLock() {
        runCatching { wakeLock.acquire(6 * 3600 * 1000L) }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock.isHeld) wakeLock.release() }
    }

    private fun startSensors() {
        stopSensors()
        barometer.reset()
        steps.reset()
        runCatching {
            sensors?.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            if (stepAllowed()) {
                val stepSensor =
                    sensors?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
                        ?: sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
                if (stepSensor != null) {
                    sensors.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
                }
            }
        }
    }

    private fun stopSensors() {
        runCatching { sensors?.unregisterListener(this) }
    }

    internal fun onPressureSample(hpa: Float, elapsedMs: Long = SystemClock.elapsedRealtime()) {
        barometer.onPressure(hpa.toDouble(), elapsedMs)
    }

    internal fun onStepSample(count: Int = 1, elapsedMs: Long = SystemClock.elapsedRealtime()) {
        steps.onStepDetected(count, elapsedMs)
        wakeFromSteps(elapsedMs)
    }

    internal fun onStepCountSample(total: Double, elapsedMs: Long = SystemClock.elapsedRealtime()) {
        steps.onStepCounter(total, elapsedMs)
        if (steps.isRecentlyStepping(elapsedMs)) wakeFromSteps(elapsedMs)
    }

    private fun wakeFromSteps(elapsedMs: Long) {
        val h = session ?: return
        if (h.paused || !running || h.id != sessionId) return
        if (steps.isRecentlyStepping(elapsedMs)) {
            lastMove = max(lastMove, elapsedMs)
            if (live.autoStopped) {
                lastTick = elapsedMs
                store.live.value =
                    live.copy(
                        autoStopped = false,
                        status = if (live.offRoute) "Di luar jalur" else "Merekam",
                    )
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val nowElapsed = SystemClock.elapsedRealtime()
        when (event.sensor.type) {
            Sensor.TYPE_PRESSURE -> if (event.values.isNotEmpty()) onPressureSample(event.values[0], nowElapsed)
            Sensor.TYPE_STEP_DETECTOR ->
                onStepSample(event.values.firstOrNull()?.roundToInt()?.coerceAtLeast(1) ?: 1, nowElapsed)
            Sensor.TYPE_STEP_COUNTER ->
                if (event.values.isNotEmpty()) onStepCountSample(event.values[0].toDouble(), nowElapsed)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun promoteForeground() {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(77, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(77, notice())
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel("tracking", "Rekaman jalur", NotificationManager.IMPORTANCE_LOW)
        )
        notifications.createNotificationChannel(
            NotificationChannel("warning", "Peringatan jalur", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun goHome() =
        PendingIntent.getActivity(
            this,
            0,
            packageManager
                .getLaunchIntentForPackage(packageName)!!
                .setAction("TRACK")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notice(): Notification {
        val h = session
        val paused = h?.paused == true
        val action = if (paused) "RESUME" else "PAUSE"
        val pi =
            PendingIntent.getService(
                this,
                1,
                Intent(this, TrackService::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val builder =
            Notification.Builder(this, "tracking")
                .setSmallIcon(R.drawable.track_icon)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(goHome())
                .setContentTitle(h?.name ?: "Haula")
                .setContentText(
                    if (paused) "Dijeda • ${km(h?.length ?: 0.0)}"
                    else "${live.status}  •  ${km(h?.length ?: 0.0)}  •  ${clock(h?.activeTime ?: 0)}"
                )
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(
                    Notification.Action.Builder(
                            null as android.graphics.drawable.Icon?,
                            if (paused) "Lanjutkan" else "Jeda",
                            pi,
                        )
                        .build()
                )
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    private fun warning(text: String, id: Int = 78) {
        if (store.data.profile.voice && id!=87) voice.play(id)
        notifications.notify(
            id,
            Notification.Builder(this, "warning")
                .setSmallIcon(R.drawable.track_icon)
                .setContentTitle("Haula • Periksa perjalanan")
                .setContentText(text)
                .setContentIntent(goHome())
                .setAutoCancel(true)
                .build(),
        )
        if (store.data.profile.vibration) {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
                .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 180, 220), -1))
        }
    }

    private fun configureRoute(h: Hike) {
        val back = returnPath(live.points, h.returnCount)
        store.backtrack.value = back
        course = if (back.isNotEmpty()) Course(back)
            else store.data.trail(h.trail)?.points?.let(::Course)
        stops = emptyList()
        schedule?.cancel()
        if (back.isEmpty()) store.data.trail(h.trail)?.let { trail ->
            schedule = scope.launch { stops = withContext(Dispatchers.Default) { itinerary(trail) } }
        }
        previous = null
        headingBase = null
        nearPin = ""
        offCount = 0
        lastAlert = 0L
        notifications.cancel(78)
        val match = live.fix?.let { course?.locate(it,h.progressHint) }
        previous = match?.covered
        store.live.value = live.copy(
            progress = match, offRoute = false,
            status = if (live.status == "Di luar jalur") "Merekam" else live.status
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == "FINISH") {
            tick()
            running = false
            gps.removeUpdates(this)
            stopSensors()
            releaseWakeLock()
            finishSession()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!precise()) {
            store.error.value = "GPS berhenti. Periksa izin lokasi presisi lalu lanjutkan rekaman."
            releaseWakeLock()
            stopSelf()
            return START_NOT_STICKY
        }
        if (store.ready.value && session == null) {
            if (action != null) {
                store.error.value =
                    "GPS berhenti. Periksa izin lokasi presisi lalu lanjutkan rekaman."
            }
            releaseWakeLock()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            try {
                promoteForeground()
            } catch (e: Exception) {
                store.error.value =
                    "Android menolak layanan lokasi. Buka kembali Haula lalu lanjutkan."
                releaseWakeLock()
                stopSelf()
                return START_NOT_STICKY
            }
            running = true
            scope.launch {
                try {
                    withTimeoutOrNull(10_000L) { while (!store.ready.value) delay(25) }
                    val h = session
                    if (!running || h == null || !precise()) {
                        running = false
                        store.recording.value = false
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                    val past = store.path(h.id)
                    if (!running || session?.id != h.id) return@launch
                    sessionId = h.id
                    stats = PathStats()
                    past.forEach(stats::add)
                    store.live.value =
                        Live(points = past, fix = past.lastOrNull(), battery = battery())
                    configureRoute(h)
                    if (h.paused && action != "START" && action != "RESUME") {
                        stopSensors()
                        releaseWakeLock()
                        syncTurnAlarm(h)
                        store.live.value =
                            live.copy(
                                status = "Dijeda",
                                acceptedAt = null,
                                speed = 0.0,
                                autoStopped = false,
                                powerSave = powerSaveOn(),
                            )
                        notifications.notify(77, notice())
                    } else {
                        // A short sticky restart still belongs to the current walk. A manual
                        // resume, missing timestamp, clock rollback or long outage starts anew.
                        // Compare service timestamps with service timestamps. Android GPS
                        // timestamps can differ from the wall clock of the process.
                        val gap = now() - h.last
                        rejoining = intent == null && past.isNotEmpty() && gap in 0..180000L
                        resumeSession(breakSegment = !rejoining)
                    }
                    store.recording.value = true
                    while (isActive && running) {
                        delay(10000)
                        tick()
                        if (session != null) notifications.notify(77, notice())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    store.error.value = "GPS terhenti. " + e.message
                    releaseWakeLock()
                    stopSelf()
                }
            }
        } else {
            val h = session ?: return START_NOT_STICKY
            if (action == "OTHER_PASS") {
                val at = live.fix
                val hint = live.progress?.alternative
                if (!h.paused && at!=null && hint!=null && live.fixRemainingMs(SystemClock.elapsedRealtime())>0) {
                    val match = course?.locate(at,hint)
                    if (match!=null && abs(match.covered-hint)<25) {
                        previous = match.covered
                        headingBase = at
                        store.live.value = live.copy(progress=match)
                        store.updateHike(h.id) { it.copy(progressHint=match.covered) }
                    }
                }
            } else if (action == "RETURN" || action == "OUTBOUND") {
                val count = if (action == "RETURN") live.points.size else 0
                if (action == "RETURN" && returnPath(live.points, count).isEmpty()) {
                    store.error.value = "Belum ada segmen jejak yang bisa diikuti."
                } else {
                    val next = h.copy(returnCount = count, targetPin = "", progressHint=null,pinRadius=0)
                    store.save(next)
                    configureRoute(next)
                }
            } else if (action == "PAUSE") {
                tick()
                store.updateHike(h.id) { it.copy(paused = true) }
                gps.removeUpdates(this)
                stopSensors()
                releaseWakeLock()
                syncTurnAlarm(session)
                store.live.value =
                    live.copy(
                        status = "Dijeda",
                        acceptedAt = null,
                        speed = 0.0,
                        autoStopped = false,
                        powerSave = powerSaveOn(),
                    )
                notifications.notify(77, notice())
                return START_NOT_STICKY
            } else if (action == "RESUME" || action == "START" && h.paused) {
                resumeSession(breakSegment = true)
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun resumeSession(breakSegment: Boolean = true) {
        val h = session ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        resumeAt = nowElapsed
        lastTick = nowElapsed
        lastMove = nowElapsed
        lastSignal = nowElapsed
        lastCallback = nowElapsed
        lastRebind = nowElapsed
        lastKnown = -1L
        needSegment = breakSegment || live.points.isEmpty()
        headingBase = null
        nearPin = ""
        offCount = 0
        holdWakeLock()
        startSensors()
        runCatching { notifications.cancel(86) }
        store.updateHike(h.id) {
            it.copy(
                paused = false,
                last = now(),
                segment = if (breakSegment || it.segment == 0) it.segment + 1 else it.segment,
            )
        }
        syncTurnAlarm(session)
        store.live.value =
            live.copy(
                status = if (gpsOn()) "Menunggu GPS" else "GPS nonaktif",
                autoStopped = false,
                offRoute = false,
                accuracy = null,
                acceptedAt = null,
                powerSave = powerSaveOn(),
            )
        acquisition.reset(nowElapsed)
        requestGps(1)
        notifications.notify(77, notice())
    }

    @SuppressLint("MissingPermission")
    private fun requestGps(seconds: Int) {
        interval = seconds
        lastRebind = SystemClock.elapsedRealtime()
        store.live.value = live.copy(interval = interval)
        try {
            // Update the existing provider/listener pair without tearing down a
            // satellite search when switching between acquisition and cruise.
            if (Build.VERSION.SDK_INT >= 31) {
                val req =
                    LocationRequest.Builder(interval * 1000L)
                        .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(min(interval * 1000L, 1000L))
                        .setMinUpdateDistanceMeters(0f)
                        .setMaxUpdateDelayMillis(0L)
                        .build()
                gps.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    req,
                    mainExecutor,
                    this,
                )
            } else {
                gps.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    interval * 1000L,
                    0f,
                    this,
                    Looper.getMainLooper(),
                )
            }
        } catch (e: Exception) {
            store.error.value = "GPS tidak tersedia. " + e.message
            releaseWakeLock()
            stopSelf()
        }
    }

    // Keep reports separate from urgent warnings and never play a sample
    // as a substitute for a spoken value. Persist the crossed boundary first.
    @SuppressLint("MissingPermission")
    private fun reportProgress(h: Hike, profile: Profile, battery: Int) {
        val report=nextReport(h,profile,battery,now()) ?: return
        store.updateHike(h.id) { it.copy(report=report) }
        if (!canShowReports()) return
        val text=report.label()
        try {
            notifications.notify(88,Notification.Builder(this,"tracking")
                .setSmallIcon(R.drawable.track_icon)
                .setContentTitle("Haula • Ringkasan perjalanan")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(goHome())
                .setAutoCancel(true).build())
            if (profile.reportVibration && profile.vibration) {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(90,VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: SecurityException) {
            // Permission may have been revoked between the check and notify().
        }
    }

    private fun tick() {
        val h = session ?: return
        if (lastTick == 0L || sessionId != h.id) return
        val settings = store.data.profile
        if (!settings.voice) voice.stop()
        val due = reminders(h, settings, now())
        if (due.isNotEmpty()) {
            due.forEach { warning(it.text, it.id) }
            store.updateHike(h.id) {
                it.copy(alerts = it.alerts + due.associate { r -> r.key to r.stamp })
            }
            if (due.any { it.key == "turn" }) syncTurnAlarm(null)
        }
        if (h.paused) {
            releaseWakeLock()
            return
        }
        holdWakeLock()
        val elapsed = SystemClock.elapsedRealtime()
        val stale = elapsed - lastCallback > max(90000L, interval * 4000L)
        val auto =
            h.autoPause &&
                !stale &&
                live.points.isNotEmpty() &&
                elapsed - lastMove > max(60000L, interval * 2500L)
        val b = battery()
        reportProgress(h,settings,b)
        val screenOff = !power.isInteractive
        val idle = !screenOff && !stale && elapsed - lastMove > 180000L
        val normal = gpsInterval(h, settings, idle, live.offRoute, b)
        val target = acquisition.seconds(elapsed, normal, b in 0..settings.lowBattery)
        if (target != interval && (!screenOff || target < interval || interval == 1)) {
            requestGps(target)
        } else if (stale && gpsOn() && elapsed - lastRebind > max(90000L, interval * 4000L)) {
            requestGps(interval)
        }
        if (!lowWarned && b in 0..store.data.profile.lowBattery) {
            warning("Baterai $b%. Periksa sisa daya perangkat.", 79)
            lowWarned = true
        }
        if (stale && !signalWarned) {
            signalWarned = true
            nearPin = ""
            warning("Sinyal GPS hilang. Periksa lokasi dan izin.", 80)
            offCount = 0
        }
        store.live.value =
            live.copy(
                autoStopped = auto,
                battery = b,
                powerSave = powerSaveOn(),
                status =
                    when {
                        !gpsOn() -> "GPS nonaktif"
                        stale -> "Sinyal hilang"
                        auto -> "Jeda otomatis"
                        else -> live.status
                    },
                speed = if (stale || auto) 0.0 else live.speed,
                accuracy = if (stale) null else live.accuracy,
            )
        val delta = if (auto) 0 else (elapsed - lastTick).coerceAtLeast(0)
        store.updateHike(h.id) { it.copy(last = now(), activeTime = it.activeTime + delta) }
        lastTick = elapsed
    }

    override fun onProviderDisabled(provider: String) {
        needSegment = true
        offCount = 0
        store.live.value = live.copy(status = "GPS nonaktif", accuracy = null, speed = 0.0, offRoute = false, acceptedAt = null)
    }

    override fun onProviderEnabled(provider: String) {
        if (running && session?.paused == false) {
            acquisition.reset(SystemClock.elapsedRealtime())
            if (interval != 1) requestGps(1)
        }
        store.live.value = live.copy(status = "Menunggu GPS", acceptedAt = null)
    }

    @Deprecated("Legacy Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    private fun guidance(fix: Geo, accuracy: Double, elapsed: Long): Match? {
        if (signalWarned) {
            notifications.cancel(80)
            signalWarned = false
        }
        val h = session
        if (fix.start) nearPin = ""
        if (h!=null && h.pinRadius in 25..500 && h.targetPin.isNotBlank()) {
            val target = store.data.pins.find { it.id==h.targetPin }
            val key = "target:"+h.targetPin
            if (target != null && key !in h.alerts && accuracy <= min(25.0,h.pinRadius*.5) &&
                distance(fix,target.at) + accuracy <= h.pinRadius) {
                if (nearPin == key) {
                    warning("Dekat ${target.name} • dalam radius ${h.pinRadius} m",87)
                    store.updateHike(h.id) { it.copy(alerts=it.alerts + (key to now())) }
                }
                nearPin = key
            } else nearPin=""
        } else nearPin=""
        val base = headingBase.takeIf { !fix.start && accuracy<=16.0 }
        val match = course?.locate(fix, previous,base) ?: return null
        if (base==null || distance(base,fix)>=max(12.0,accuracy)) headingBase=fix.takeIf { accuracy<=16.0 }
        previous = match.covered
        val off = match.offset > store.data.profile.offRoute + accuracy
        if (!off && offCount >= 2) notifications.cancel(78)
        offCount = if (off) offCount + 1 else 0
        if (offCount >= 2 && (lastAlert == 0L || elapsed - lastAlert > 180000)) {
            val route = if (store.backtrack.value.isEmpty()) "GPX" else "jejak pulang"
            warning("Sekitar ${meters(match.offset)} dari $route. Periksa peta.")
            lastAlert = elapsed
        }
        if (!off && h != null && stops.isNotEmpty()) {
            val post = nextStop(stops, course!!.points, match)
            if (post != null && post.along - match.covered <= 75 && distance(fix,post.pin.at) <= 130) {
                val key = "pos:" + post.pin.id + ":" + post.index
                if (key !in h.alerts) {
                    warning("Mendekati ${post.pin.name} • ${meters(post.along-match.covered)} sepanjang jalur", 85)
                    store.updateHike(h.id) { it.copy(alerts = it.alerts + (key to now())) }
                }
            }
        }
        return match
    }

    override fun onLocationChanged(location: Location) {
        val h = session ?: return
        if (h.paused || !running || h.id != sessionId) return
        holdWakeLock()
        val elapsed = SystemClock.elapsedRealtime()
        val ts =
            if (location.elapsedRealtimeNanos > 0L) location.elapsedRealtimeNanos / 1_000_000L
            else elapsed
        if (ts > elapsed || ts < resumeAt - 10_000L || elapsed - ts > 900_000L || ts <= lastKnown) return
        lastKnown = ts
        lastCallback = max(lastCallback, ts)
        if (signalWarned) {
            notifications.cancel(80)
            signalWarned = false
        }
        val last = live.points.lastOrNull()
        val accuracy = location.accuracy.toDouble()
        val rawGeo = Geo(location.latitude, location.longitude)
        if (!rawGeo.valid() || !accuracy.isFinite()) return
        // Keep segments continuous across auto-pause, pocket screen-off delays, and brief canopy drops;
        // only cut a new segment after explicit pause/restart/GPS-off or a >3 min blackout over >500 m.
        val longBlackout =
            last != null &&
                ts - lastSignal > max(180_000L, interval * 6000L) &&
                accuracy in 0.01..48.0 &&
                distance(last, rawGeo) > 500.0
        val startSegment = last == null || needSegment || longBlackout ||
            rejoining && (last.time<=0L || location.time-last.time !in 1..180000L)
        val mslRaw = MslAltitude.resolve(this, location, scope)
        val verticalAcc = if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters else 25f
        val baseline = last?.ele
        val altitude = mslRaw?.takeUnless {
            (location.hasVerticalAccuracy() && verticalAcc > 40f) ||
                (!startSegment && baseline != null && !last.estimated &&
                    abs(it - baseline) >
                        max(35.0, max(1.0, (location.time - last.time) / 1000.0) * 3))
        }
        val speed = location.speed.toDouble().takeIf { location.hasSpeed() && it.isFinite() }
        val stepState = steps.consumeState(ts, speed)
        val p = Geo(location.latitude, location.longitude, altitude, location.time, startSegment)
        val reason = filterFix(last, p, accuracy, interval, stepState)
        if (!p.valid()) return
        acquisition.sample(elapsed, reason == null || reason == "Diam", accuracy)
        val sample =
            Sample(
                hike = h.id,
                lat = p.lat,
                lon = p.lon,
                altitude = altitude,
                time = p.time,
                accuracy = accuracy,
                reason = reason.orEmpty(),
                start = p.start,
                rawAltitude = mslRaw,
                speed = speed,
            )
        if (reason != null) {
            if (reason == "Diam") {
                lastSignal = max(lastSignal, ts)
                val auto =
                    h.autoPause &&
                        live.points.isNotEmpty() &&
                        !steps.isRecentlyStepping(ts) &&
                        elapsed - lastMove > max(60000L, interval * 2500L)
                val match = if (elapsed-ts<=12_000L) guidance(p, accuracy, elapsed) else null
                val highConf =
                    altitude != null &&
                        accuracy <= 15.0 &&
                        (!location.hasVerticalAccuracy() || verticalAcc <= 16f)
                val (baroEle, usingBaro) =
                    barometer.fuse(altitude ?: store.terrain?.elevation(p), highConf, ts)
                val stationaryFix =
                    when {
                        usingBaro && baroEle != null -> p.copy(ele = baroEle, estimated = false)
                        p.ele == null ->
                            p.copy(ele = last?.ele, estimated = last?.estimated == true)
                        else -> p
                    }
                store.live.value =
                    live.copy(
                        fix = stationaryFix,
                        acceptedAt = ts,
                        progress = match,
                        offRoute = offCount >= 2,
                        autoStopped = auto,
                        accuracy = accuracy,
                        speed = 0.0,
                        barometric = usingBaro,
                        powerSave = powerSaveOn(),
                        status =
                            when {
                                offCount >= 2 -> "Di luar jalur"
                                auto -> "Jeda otomatis"
                                else -> "Diam"
                            },
                    )
            } else
                store.live.value =
                    live.copy(status = reason, accuracy = accuracy, powerSave = powerSaveOn(), acceptedAt = null)
            store.change(sample) { it }
            return
        }
        val wasAuto = live.autoStopped
        val demModel = store.terrain?.elevation(p)
        val highConf =
            altitude != null &&
                accuracy <= 15.0 &&
                (!location.hasVerticalAccuracy() || verticalAcc <= 16f)
        val (baroEle, usingBaro) = barometer.fuse(altitude ?: demModel, highConf, ts)
        val resolvedEle: Double?
        val isEstimated: Boolean
        if (usingBaro && baroEle != null) {
            resolvedEle = baroEle
            isEstimated = false
        } else {
            val smooth =
                if (altitude != null && !p.start && last?.ele != null && !last.estimated)
                    last.ele * .65 + altitude * .35
                else altitude
            val fallback = if (smooth == null) demModel else null
            resolvedEle = smooth ?: fallback
            isEstimated = fallback != null
        }
        val fix = p.copy(ele = resolvedEle, estimated = isEstimated)
        lastSignal = max(lastSignal, ts)
        lastMove = max(lastMove, ts)
        needSegment = false
        rejoining = false
        stats.add(fix)
        val result = stats.result
        val match = if (elapsed-ts<=12_000L) guidance(fix, accuracy, elapsed) else null
        store.live.value =
            Live(
                live.points + fix,
                fix,
                accuracy,
                speed ?: 0.0,
                if (offCount >= 2) "Di luar jalur" else "Merekam",
                match,
                offCount >= 2,
                false,
                battery(),
                interval,
                usingBaro,
                powerSaveOn(),
                acceptedAt = ts,
            )
        val delta = if (wasAuto) 0L else (elapsed - lastTick).coerceAtLeast(0L)
        lastTick = elapsed
        store.updateHike(
            h.id,
            sample.copy(altitude = fix.ele, start = fix.start, estimated = fix.estimated),
        ) {
            it.copy(
                last = now(),
                activeTime = it.activeTime + delta,
                length = result.distance,
                progressHint = match?.covered ?: it.progressHint,
                up = result.up,
                down = result.down,
                top = result.high,
                bottom = result.low,
                moving = result.moving,
            )
        }
    }

    override fun onDestroy() {
        running = false
        store.recording.value = false
        scope.cancel()
        gps.removeUpdates(this)
        stopSensors()
        releaseWakeLock()
        voice.stop()
        for (id in 78..85) notifications.cancel(id)
        notifications.cancel(87)
        notifications.cancel(88)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
